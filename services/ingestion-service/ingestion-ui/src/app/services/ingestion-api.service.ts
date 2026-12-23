import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  AutoCollectConfig,
  CloudProvider,
  CollectResponse,
  IngestionCheckpoint,
  IngestionCollectionHistory,
  IngestionSummaryResponse,
  NormalizedResourceRecord
} from '../models/ingestion.models';

@Injectable({ providedIn: 'root' })
export class IngestionApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/ingestion';

  getCurrentMonthRecords(): Observable<NormalizedResourceRecord[]> {
    return this.http.get<NormalizedResourceRecord[]>(`${this.baseUrl}/records/current-month`);
  }

  getRecordById(id: number): Observable<NormalizedResourceRecord> {
    return this.http.get<NormalizedResourceRecord>(`${this.baseUrl}/records/${id}`);
  }

  getSummary(): Observable<IngestionSummaryResponse> {
    return this.http.get<IngestionSummaryResponse>(`${this.baseUrl}/summary`);
  }

  getCheckpoints(): Observable<IngestionCheckpoint[]> {
    return this.http.get<IngestionCheckpoint[]>(`${this.baseUrl}/checkpoints`);
  }

  getHistory(): Observable<IngestionCollectionHistory[]> {
    return this.http.get<IngestionCollectionHistory[]>(`${this.baseUrl}/history`);
  }

  triggerCollect(provider: CloudProvider, accountId: string): Observable<CollectResponse> {
    return this.http.post<CollectResponse>(`${this.baseUrl}/collect`, {
      provider,
      accountId,
      asyncViaRabbitMq: false
    });
  }

  getAutoCollectConfig(): Observable<AutoCollectConfig> {
    return this.http.get<AutoCollectConfig>(`${this.baseUrl}/auto-collect`);
  }

  updateAutoCollectConfig(config: Partial<AutoCollectConfig>): Observable<AutoCollectConfig> {
    return this.http.put<AutoCollectConfig>(`${this.baseUrl}/auto-collect`, config);
  }

  extractErrorMessage(err: unknown, fallback = 'Une erreur est survenue. Veuillez réessayer.'): string {
    if (err instanceof HttpErrorResponse) {
      if (err.status === 0) {
        return 'Impossible de joindre le service d\'ingestion (port 8081). Vérifiez qu\'il est bien démarré.';
      }
      const body = err.error;
      if (body && typeof body === 'object' && 'message' in body && typeof body.message === 'string' && body.message.trim()) {
        return body.message;
      }
      if (typeof body === 'string' && body.trim()) {
        return body;
      }
      return `${fallback} (HTTP ${err.status})`;
    }
    if (err instanceof Error && err.message) {
      return err.message;
    }
    return fallback;
  }
}
