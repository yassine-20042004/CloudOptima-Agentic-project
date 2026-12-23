import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { IngestionApiService } from '../../services/ingestion-api.service';
import { formatDateTimeFr, IngestionCollectionHistory } from '../../models/ingestion.models';

type StatusFilter = 'ALL' | 'SUCCESS' | 'FAILED';

@Component({
  selector: 'app-history',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './history.component.html',
  styleUrl: './history.component.css'
})
export class HistoryComponent implements OnInit {
  private readonly api = inject(IngestionApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(true);
  readonly error = signal('');
  readonly entries = signal<IngestionCollectionHistory[]>([]);
  readonly statusFilter = signal<StatusFilter>('ALL');

  readonly successCount = computed(() =>
    this.entries().filter(e => e.status === 'SUCCESS').length
  );

  readonly failedCount = computed(() =>
    this.entries().filter(e => e.status !== 'SUCCESS').length
  );

  readonly filteredEntries = computed(() => {
    const filter = this.statusFilter();
    const list = this.entries();
    if (filter === 'SUCCESS') return list.filter(e => e.status === 'SUCCESS');
    if (filter === 'FAILED') return list.filter(e => e.status !== 'SUCCESS');
    return list;
  });

  readonly formatDate = formatDateTimeFr;

  ngOnInit(): void {
    this.loadHistory();
  }

  loadHistory(): void {
    this.loading.set(true);
    this.error.set('');

    this.api.getHistory()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: data => {
          this.entries.set(Array.isArray(data) ? data : []);
          this.loading.set(false);
        },
        error: err => {
          this.error.set(this.api.extractErrorMessage(err, 'Impossible de charger l\'historique des collectes.'));
          this.loading.set(false);
        }
      });
  }
}
