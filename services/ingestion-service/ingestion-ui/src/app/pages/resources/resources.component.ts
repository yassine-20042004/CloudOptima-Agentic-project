import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { IngestionApiService } from '../../services/ingestion-api.service';
import {
  buildResourcesCsv,
  CloudProvider,
  formatCurrencyFr,
  formatDateTimeFr,
  getCurrentUtcMonthLabel,
  isCpuTrackedType,
  isLowCpuResource,
  isUnattachedResource,
  NormalizedResourceRecord,
  shortResourceId,
  translateEnv,
  translateOwner,
  translateState,
  translateType,
  translateUnit
} from '../../models/ingestion.models';

type SortOption = 'cost-desc' | 'cost-asc' | 'cpu-asc' | 'name-asc';
type AlertFilter = 'ALL' | 'LOW_CPU' | 'UNATTACHED';

@Component({
  selector: 'app-resources',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './resources.component.html',
  styleUrl: './resources.component.css'
})
export class ResourcesComponent implements OnInit {
  private readonly api = inject(IngestionApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(true);
  readonly collecting = signal(false);
  readonly error = signal('');
  readonly successMessage = signal('');

  readonly records = signal<NormalizedResourceRecord[]>([]);
  readonly currentMonth = getCurrentUtcMonthLabel();

  // Formulaire de collecte
  readonly collectProvider = signal<CloudProvider>('AWS');
  readonly accountId = signal('aws-prod-101');

  // Recherche, filtres, tri et pagination
  readonly search = signal('');
  readonly cloudFilter = signal('');
  readonly teamFilter = signal('');
  readonly alertFilter = signal<AlertFilter>('ALL');
  readonly sortBy = signal<SortOption>('cost-desc');
  readonly pageSize = signal(10);
  readonly pageIndex = signal(0);

  // Panneau détail d'une ressource
  readonly detailOpen = signal(false);
  readonly detailLoading = signal(false);
  readonly detailError = signal('');
  readonly selectedRecord = signal<NormalizedResourceRecord | null>(null);

  readonly teams = computed(() =>
    Array.from(new Set(this.records().map(r => r.teamTag || 'non-assigné'))).sort()
  );

  readonly filteredRecords = computed(() => {
    const query = this.search().trim().toLowerCase();
    const cloud = this.cloudFilter();
    const team = this.teamFilter();
    const alert = this.alertFilter();
    const sort = this.sortBy();

    const filtered = this.records().filter(r => {
      if (cloud && r.provider !== cloud) return false;
      if (team && (r.teamTag || 'non-assigné') !== team) return false;
      if (alert === 'LOW_CPU' && !isLowCpuResource(r)) return false;
      if (alert === 'UNATTACHED' && !isUnattachedResource(r)) return false;
      if (query) {
        const haystack = [
          r.externalResourceId,
          r.resourceType,
          translateType(r.resourceType),
          r.region,
          r.teamTag,
          r.productTag,
          r.owner,
          r.provider
        ].join(' ').toLowerCase();
        if (!haystack.includes(query)) return false;
      }
      return true;
    });

    return [...filtered].sort((a, b) => {
      switch (sort) {
        case 'cost-asc':
          return Number(a.billingAmount ?? 0) - Number(b.billingAmount ?? 0);
        case 'cpu-asc':
          return Number(a.cpuUtilization ?? 0) - Number(b.cpuUtilization ?? 0);
        case 'name-asc':
          return shortResourceId(a.externalResourceId).localeCompare(shortResourceId(b.externalResourceId), 'fr');
        default:
          return Number(b.billingAmount ?? 0) - Number(a.billingAmount ?? 0);
      }
    });
  });

  readonly totalPages = computed(() =>
    Math.max(1, Math.ceil(this.filteredRecords().length / this.pageSize()))
  );

  readonly safePageIndex = computed(() =>
    Math.min(this.pageIndex(), this.totalPages() - 1)
  );

  readonly pagedRecords = computed(() => {
    const start = this.safePageIndex() * this.pageSize();
    return this.filteredRecords().slice(start, start + this.pageSize());
  });

  readonly rangeLabel = computed(() => {
    const total = this.filteredRecords().length;
    if (total === 0) return '0 sur 0';
    const start = this.safePageIndex() * this.pageSize() + 1;
    const end = Math.min(total, start + this.pageSize() - 1);
    return `${start}–${end} sur ${total}`;
  });

  readonly isCpuTracked = isCpuTrackedType;
  readonly isLowCpu = isLowCpuResource;
  readonly isUnattached = isUnattachedResource;
  readonly translateType = translateType;
  readonly translateState = translateState;
  readonly translateEnv = translateEnv;
  readonly translateOwner = translateOwner;
  readonly translateUnit = translateUnit;
  readonly shortId = shortResourceId;
  readonly formatMoney = formatCurrencyFr;
  readonly formatDate = formatDateTimeFr;

  ngOnInit(): void {
    this.loadRecords();
  }

  loadRecords(silent = false): void {
    if (!silent) {
      this.loading.set(true);
    }
    this.error.set('');

    this.api.getCurrentMonthRecords()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: data => {
          this.records.set(Array.isArray(data) ? data : []);
          this.loading.set(false);
        },
        error: err => {
          if (!silent) {
            this.error.set(this.api.extractErrorMessage(err, 'Impossible de charger les ressources.'));
          }
          this.loading.set(false);
        }
      });
  }

  onProviderChange(provider: CloudProvider): void {
    this.collectProvider.set(provider);
    const currentAcc = this.accountId().trim();
    if (provider === 'AWS' && (currentAcc === 'az-sub-202' || !currentAcc)) {
      this.accountId.set('aws-prod-101');
    } else if (provider === 'AZURE' && (currentAcc === 'aws-prod-101' || !currentAcc)) {
      this.accountId.set('az-sub-202');
    }
  }

  triggerCollect(): void {
    if (this.collecting()) return;
    const acc = this.accountId().trim();
    if (!acc) {
      this.error.set('Veuillez saisir un N° de compte avant de lancer la collecte.');
      this.successMessage.set('');
      return;
    }

    const provider = this.collectProvider();
    this.collecting.set(true);
    this.error.set('');
    this.successMessage.set('');

    this.api.triggerCollect(provider, acc)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: res => {
          const cloudLabel = provider === 'AZURE' ? 'Azure' : 'AWS';
          this.successMessage.set(`Collecte ${cloudLabel} terminée (${res.count ?? 0} ressources traitées pour ${this.currentMonth}).`);
          this.collecting.set(false);
          this.loadRecords(true);
        },
        error: err => {
          this.error.set(this.api.extractErrorMessage(err, 'La collecte a échoué.'));
          this.collecting.set(false);
        }
      });
  }

  resetPage(): void {
    this.pageIndex.set(0);
  }

  onPageSizeChange(value: number | string): void {
    this.pageSize.set(Number(value) || 10);
    this.pageIndex.set(0);
  }

  previousPage(): void {
    this.pageIndex.update(p => Math.max(0, p - 1));
  }

  nextPage(): void {
    this.pageIndex.update(p => Math.min(this.totalPages() - 1, p + 1));
  }

  clearFilters(): void {
    this.search.set('');
    this.cloudFilter.set('');
    this.teamFilter.set('');
    this.alertFilter.set('ALL');
    this.sortBy.set('cost-desc');
    this.pageIndex.set(0);
  }

  openDetail(record: NormalizedResourceRecord): void {
    this.detailOpen.set(true);
    this.detailLoading.set(true);
    this.detailError.set('');
    this.selectedRecord.set(null);

    this.api.getRecordById(record.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: detail => {
          this.selectedRecord.set(detail);
          this.detailLoading.set(false);
        },
        error: err => {
          this.detailError.set(this.api.extractErrorMessage(err, 'Impossible de charger le détail de la ressource.'));
          this.detailLoading.set(false);
        }
      });
  }

  closeDetail(): void {
    this.detailOpen.set(false);
    this.selectedRecord.set(null);
    this.detailError.set('');
  }

  exportCsv(): void {
    const rows = this.filteredRecords();
    if (!rows.length) return;
    const csvContent = buildResourcesCsv(rows);
    const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `cloudoptima-ressources-${this.currentMonth}.csv`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
  }

  metricsSummary(record: NormalizedResourceRecord): string {
    if (!isCpuTrackedType(record.resourceType)) {
      return record.resourceType === 'ELASTIC_IP' ? 'Réseau public' : 'Stockage alloué';
    }
    return `CPU ${Number(record.cpuUtilization ?? 0).toFixed(1)} % • RAM ${Number(record.memoryUtilization ?? 0).toFixed(1)} %`;
  }

  metricsSub(record: NormalizedResourceRecord): string {
    const usage = `${Number(record.usageQuantity ?? 0).toFixed(0)} ${translateUnit(record.usageUnit)}`.trim();
    const storage = Number(record.storageGb ?? 0);
    return storage > 0 ? `${storage.toFixed(0)} Go • ${usage}` : usage;
  }
}
