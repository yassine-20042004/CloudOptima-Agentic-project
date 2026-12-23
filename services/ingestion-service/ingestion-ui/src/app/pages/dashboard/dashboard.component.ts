import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { IngestionApiService } from '../../services/ingestion-api.service';
import {
  formatCurrencyFr,
  formatDateTimeFr,
  getCurrentUtcMonthLabel,
  IngestionCheckpoint,
  IngestionCollectionHistory,
  isLowCpuResource,
  isUnattachedResource,
  NormalizedResourceRecord
} from '../../models/ingestion.models';

interface CloudBreakdown {
  provider: string;
  label: string;
  cost: number;
  count: number;
  percent: number;
  color: string;
  dashArray: string;
  dashOffset: number;
}

interface TeamBreakdown {
  team: string;
  cost: number;
  count: number;
  percent: number;
  barWidth: number;
  color: string;
}

const TEAM_COLORS = ['#12a77c', '#6e68d8', '#df9a32', '#3484d8', '#dc5640', '#7c8c87'];
const DONUT_CIRCUMFERENCE = 2 * Math.PI * 52;

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css'
})
export class DashboardComponent implements OnInit {
  private readonly api = inject(IngestionApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(true);
  readonly error = signal('');
  readonly records = signal<NormalizedResourceRecord[]>([]);
  readonly checkpoints = signal<IngestionCheckpoint[]>([]);
  readonly history = signal<IngestionCollectionHistory[]>([]);
  readonly currentMonth = getCurrentUtcMonthLabel();

  readonly totalCost = computed(() =>
    this.records().reduce((sum, r) => sum + Number(r.billingAmount ?? 0), 0)
  );

  readonly awsCount = computed(() =>
    this.records().filter(r => r.provider === 'AWS').length
  );

  readonly azureCount = computed(() =>
    this.records().filter(r => r.provider === 'AZURE').length
  );

  readonly lowCpuCount = computed(() =>
    this.records().filter(r => isLowCpuResource(r)).length
  );

  readonly unattachedCount = computed(() =>
    this.records().filter(r => isUnattachedResource(r)).length
  );

  readonly lastCollectionAt = computed(() => {
    const timestamps = [
      ...this.records().map(r => r.collectedAt),
      ...this.checkpoints().map(c => c.lastSuccessAt),
      ...this.history().map(h => h.collectedAt)
    ].filter(Boolean).sort();
    return timestamps.length ? timestamps[timestamps.length - 1] : null;
  });

  readonly cloudBreakdown = computed<CloudBreakdown[]>(() => {
    const list = this.records();
    const total = this.totalCost();
    const configs = [
      { provider: 'AWS', label: 'AWS', color: '#e89444' },
      { provider: 'AZURE', label: 'Azure', color: '#3484d8' }
    ];

    let accumulatedOffset = 0;
    return configs.map(cfg => {
      const subset = list.filter(r => r.provider === cfg.provider);
      const cost = subset.reduce((sum, r) => sum + Number(r.billingAmount ?? 0), 0);
      const percent = total > 0 ? (cost / total) * 100 : 0;
      const segmentLength = total > 0 ? (cost / total) * DONUT_CIRCUMFERENCE : 0;
      const entry: CloudBreakdown = {
        provider: cfg.provider,
        label: cfg.label,
        cost,
        count: subset.length,
        percent,
        color: cfg.color,
        dashArray: `${segmentLength.toFixed(2)} ${DONUT_CIRCUMFERENCE.toFixed(2)}`,
        dashOffset: -accumulatedOffset
      };
      accumulatedOffset += segmentLength;
      return entry;
    });
  });

  readonly teamBreakdown = computed<TeamBreakdown[]>(() => {
    const list = this.records();
    const total = this.totalCost();
    const map = new Map<string, { cost: number; count: number }>();

    for (const r of list) {
      const team = r.teamTag || 'non-assigné';
      const cur = map.get(team) ?? { cost: 0, count: 0 };
      cur.cost += Number(r.billingAmount ?? 0);
      cur.count += 1;
      map.set(team, cur);
    }

    const sorted = Array.from(map.entries())
      .map(([team, stats]) => ({ team, ...stats }))
      .sort((a, b) => b.cost - a.cost);

    const maxCost = sorted.length ? sorted[0].cost : 0;
    return sorted.map((item, idx) => ({
      team: item.team,
      cost: item.cost,
      count: item.count,
      percent: total > 0 ? (item.cost / total) * 100 : 0,
      barWidth: maxCost > 0 ? Math.max(4, (item.cost / maxCost) * 100) : 0,
      color: TEAM_COLORS[idx % TEAM_COLORS.length]
    }));
  });

  readonly formatMoney = formatCurrencyFr;
  readonly formatDate = formatDateTimeFr;

  ngOnInit(): void {
    this.loadData();
  }

  loadData(): void {
    this.loading.set(true);
    this.error.set('');

    forkJoin({
      records: this.api.getCurrentMonthRecords(),
      checkpoints: this.api.getCheckpoints(),
      history: this.api.getHistory()
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: data => {
          this.records.set(Array.isArray(data.records) ? data.records : []);
          this.checkpoints.set(Array.isArray(data.checkpoints) ? data.checkpoints : []);
          this.history.set(Array.isArray(data.history) ? data.history : []);
          this.loading.set(false);
        },
        error: err => {
          this.error.set(this.api.extractErrorMessage(err, 'Impossible de charger le tableau de bord.'));
          this.loading.set(false);
        }
      });
  }

  formatPercent(value: number): string {
    return `${value.toFixed(1).replace('.', ',')} %`;
  }
}
