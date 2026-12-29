import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { forkJoin, interval } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

type CloudProvider = 'AWS' | 'AZURE';
type SubView = 'dashboard' | 'resources' | 'history';
type SortOption = 'cost-desc' | 'cost-asc' | 'cpu-asc' | 'name-asc';
type AlertFilter = 'ALL' | 'LOW_CPU' | 'UNATTACHED';
type HistoryFilter = 'ALL' | 'SUCCESS' | 'FAILED';

interface NormalizedResourceRecord {
  id: number;
  externalResourceId: string;
  provider: CloudProvider;
  resourceType: string;
  region: string;
  owner: string;
  teamTag: string;
  productTag: string;
  environmentTag: string;
  resourceState: string;
  billingAmount: number;
  currency: string;
  usageQuantity: number;
  usageUnit: string;
  cpuUtilization: number;
  memoryUtilization: number;
  storageGb: number;
  networkMbps?: number | null;
  attached: boolean;
  idempotencyKey: string;
  checkpointToken: string;
  collectedAt: string;
}

interface IngestionCheckpoint {
  id: number;
  provider: CloudProvider;
  accountId: string;
  lastCheckpointToken: string;
  totalRecordsIngested: number;
  lastSuccessAt: string;
  status: string;
}

interface IngestionCollectionHistory {
  id: number;
  collectedAt: string;
  provider: string;
  accountId: string;
  resourceCount: number;
  status: 'SUCCESS' | 'FAILED' | string;
  errorMessage: string | null;
}

interface CollectResponse {
  status: string;
  count?: number;
}

interface AutoCollectConfig {
  enabled: boolean;
  intervalMinutes: number;
  lastAutoCollectAt?: string | null;
  nextScheduledAt?: string | null;
}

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

const LOW_CPU_ELIGIBLE_TYPES = new Set(['COMPUTE_VM', 'GPU_INSTANCE', 'DATABASE']);
const NON_CPU_TYPES = new Set(['STORAGE_DISK', 'SNAPSHOT', 'ELASTIC_IP']);
const TEAM_COLORS = ['#12a77c', '#6e68d8', '#df9a32', '#3484d8', '#dc5640', '#7c8c87'];
const DONUT_CIRCUMFERENCE = 2 * Math.PI * 52;

const TYPE_LABELS: Record<string, string> = {
  COMPUTE_VM: 'Serveur / VM',
  GPU_INSTANCE: 'Instance GPU',
  STORAGE_DISK: 'Disque de stockage',
  DATABASE: 'Base de données',
  KUBERNETES_NODE: 'Nœud Kubernetes',
  ELASTIC_IP: 'Adresse IP publique',
  SNAPSHOT: 'Instantané disque'
};

const STATE_LABELS: Record<string, string> = {
  running: 'En cours',
  available: 'Disponible',
  deallocated: 'Désallouée',
  stopped: 'Arrêtée',
  unattached: 'Détaché',
  unassociated: 'Non associée',
  online: 'En ligne',
  unknown: 'Inconnu'
};

const ENV_LABELS: Record<string, string> = {
  prod: 'Production',
  staging: 'Pré-prod',
  dev: 'Développement',
  unknown: 'Non défini'
};

const UNIT_LABELS: Record<string, string> = {
  Hours: 'heures',
  'GB-Mo': 'Go-mois',
  Units: 'unités'
};

@Component({
  selector: 'app-ingestion-panel',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .ing-subtabs {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      padding: 4px;
      border: 1px solid var(--border);
      border-radius: 10px;
      background: var(--surface);
      margin-bottom: 20px;
      flex-wrap: wrap;
    }
    .ing-subtab {
      border: 0;
      padding: 8px 16px;
      border-radius: 7px;
      background: transparent;
      color: var(--text-secondary);
      font-size: 13px;
      font-weight: 600;
      transition: all 0.15s ease;
    }
    .ing-subtab.active {
      background: var(--emerald-soft);
      color: var(--emerald-dark);
    }
    .ing-sim-pill {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      padding: 6px 12px;
      border-radius: 999px;
      background: var(--amber-soft);
      color: var(--amber-text);
      border: 1px solid #f5dfb2;
      font-size: 12px;
      font-weight: 700;
      white-space: nowrap;
    }
    .ing-sim-dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: var(--amber);
    }
    .ing-refresh-meta {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      padding: 6px 11px;
      border-radius: 999px;
      background: var(--emerald-soft);
      color: var(--emerald-dark);
      border: 1px solid var(--emerald-border);
      font-size: 12px;
      font-weight: 600;
      white-space: nowrap;
    }
    .ing-refresh-meta.is-paused {
      background: var(--surface-subtle);
      color: var(--text-muted);
      border-color: var(--border);
    }
    .ing-refresh-dot {
      width: 7px;
      height: 7px;
      border-radius: 50%;
      background: var(--emerald);
    }
    .ing-refresh-meta.is-paused .ing-refresh-dot {
      background: #a5b4ae;
    }
    .ing-bar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      padding: 14px 18px;
      margin-bottom: 18px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius-md);
      box-shadow: var(--shadow-card);
    }
    .ing-inline-group {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 10px;
    }
    .ing-inline-field {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      font-size: 12.5px;
      font-weight: 600;
      color: var(--text-secondary);
    }
    .ing-input, .ing-select {
      height: 36px;
      padding: 0 11px;
      border: 1px solid var(--border);
      border-radius: 8px;
      background: var(--surface);
      color: var(--text-primary);
      font-size: 13px;
      outline: none;
    }
    .ing-input:focus, .ing-select:focus {
      border-color: var(--emerald);
    }
    .ing-search {
      flex: 1 1 320px;
      min-width: 260px;
      height: 38px;
      display: flex;
      align-items: center;
      gap: 8px;
      padding: 0 12px;
      border: 1px solid var(--border);
      border-radius: 8px;
      background: var(--surface);
    }
    .ing-search svg {
      width: 15px;
      height: 15px;
      color: var(--text-muted);
      flex: none;
    }
    .ing-search input {
      width: 100%;
      border: 0;
      outline: 0;
      background: transparent;
      color: var(--text-primary);
      font-size: 13px;
    }
    .ing-controls {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      padding: 14px 20px;
      margin: -6px -26px 14px;
      background: var(--surface-subtle);
      border-top: 1px solid var(--border-soft);
      border-bottom: 1px solid var(--border-soft);
    }
    .ing-donut-layout {
      display: flex;
      align-items: center;
      justify-content: space-around;
      gap: 20px;
      flex-wrap: wrap;
      margin-top: 10px;
    }
    .ing-donut-wrap {
      position: relative;
      width: 158px;
      height: 158px;
      flex-shrink: 0;
    }
    .ing-donut-center {
      position: absolute;
      inset: 0;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      text-align: center;
      padding: 16px;
    }
    .ing-donut-center strong {
      font: 800 14px var(--font-display);
      color: var(--text-primary);
    }
    .ing-donut-center span {
      font-size: 11.5px;
      color: var(--text-muted);
    }
    .ing-legend {
      list-style: none;
      margin: 0;
      padding: 0;
      flex: 1 1 190px;
      display: grid;
      gap: 10px;
    }
    .ing-legend li {
      display: flex;
      align-items: center;
      gap: 10px;
      padding: 11px 14px;
      background: var(--surface-subtle);
      border: 1px solid var(--border-soft);
      border-radius: 11px;
    }
    .ing-legend-info {
      display: flex;
      flex-direction: column;
      flex: 1;
    }
    .ing-legend-vals {
      display: flex;
      flex-direction: column;
      align-items: flex-end;
      font-variant-numeric: tabular-nums;
      white-space: nowrap;
    }
    .ing-legend small {
      color: var(--text-muted);
      font-size: 11.5px;
    }
    .ing-badges {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 6px;
    }
    .ing-pill-danger {
      background: var(--coral-soft);
      color: var(--coral-text);
    }
    .ing-pill-danger > span {
      background: var(--coral);
    }
    .ing-pill-neutral {
      background: #edf2f0;
      color: var(--text-secondary);
    }
    .ing-pill-neutral > span {
      background: var(--text-muted);
    }
    .ing-auto-status {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      font-size: 12.5px;
      color: var(--text-muted);
      font-weight: 500;
    }
    .ing-auto-dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: #a5b4ae;
    }
    .ing-auto-dot.on {
      background: var(--emerald);
      box-shadow: 0 0 0 3px rgba(18, 167, 124, 0.2);
    }
    .ing-state {
      padding: 46px 20px;
      text-align: center;
      color: var(--text-muted);
    }
    .ing-state strong {
      display: block;
      margin-bottom: 6px;
      color: var(--text-primary);
      font: 700 16px var(--font-display);
    }
    .ing-state p {
      margin-bottom: 14px;
    }
    .ing-backdrop {
      position: fixed;
      inset: 0;
      z-index: 200;
      background: rgba(20, 42, 34, 0.4);
      display: flex;
      justify-content: flex-end;
    }
    .ing-drawer {
      width: min(460px, 100%);
      height: 100%;
      background: var(--surface);
      box-shadow: 0 12px 32px rgba(20, 42, 34, 0.18);
      display: flex;
      flex-direction: column;
    }
    .ing-drawer-head {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding: 18px 22px;
      border-bottom: 1px solid var(--border);
    }
    .ing-drawer-head h2 {
      margin-top: 2px;
      font: 700 18px var(--font-display);
    }
    .ing-drawer-body {
      padding: 20px 22px;
      overflow-y: auto;
      flex: 1;
    }
    .ing-hero {
      padding: 15px;
      background: var(--surface-subtle);
      border: 1px solid var(--border-soft);
      border-radius: 12px;
      margin-bottom: 18px;
    }
    .ing-hero-id {
      margin-top: 8px;
      font-weight: 700;
      font-size: 13px;
      word-break: break-all;
    }
    .ing-hero-cost {
      margin-top: 6px;
      font: 800 24px var(--font-display);
      color: var(--emerald-dark);
    }
    .ing-detail-grid {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: 14px 16px;
      margin: 0;
    }
    .ing-detail-grid .full {
      grid-column: 1 / -1;
    }
    .ing-detail-grid dt {
      font-size: 11px;
      text-transform: uppercase;
      color: var(--text-muted);
      font-weight: 700;
      letter-spacing: 0.5px;
    }
    .ing-detail-grid dd {
      margin: 3px 0 0;
      font-size: 13px;
      font-weight: 600;
      color: var(--text-primary);
      word-break: break-word;
    }
    .ing-mono {
      font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
      font-size: 11.5px !important;
      color: var(--text-secondary) !important;
      font-weight: 500 !important;
    }
    .ing-clickable {
      cursor: pointer;
    }
    .ing-err-cell {
      color: var(--coral-text);
      max-width: 340px;
      word-break: break-word;
    }
    .ing-num {
      text-align: right;
      white-space: nowrap;
    }
    .ing-pager {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 10px;
    }
    @media (max-width: 780px) {
      .ing-search { min-width: 100%; }
      .ing-controls { margin: -6px -18px 14px; padding: 12px 16px; }
    }
  `],
  template: `
    <div class="page-heading">
      <div>
        <div class="eyebrow"><span class="eyebrow-star">✳</span> INGESTION MULTI-CLOUD • EF-ING</div>
        <h1>Ingestion <span>multi-cloud.</span></h1>
        <p class="page-subtitle">Collecte mensuelle normalisée AWS &amp; Azure ({{ currentMonth }}) — 1 fiche la plus récente par ressource.</p>
      </div>
      <div class="heading-actions">
        <span class="ing-refresh-meta" [class.is-paused]="paused()">
          <span class="ing-refresh-dot"></span>
          Dernière mise à jour : {{ lastUpdated() || '—' }}
        </span>
        <button type="button" class="filter-button" style="height: 36px;" (click)="togglePause()">
          {{ paused() ? 'Reprendre' : 'Pause' }}
        </button>
        <span class="ing-sim-pill" title="Aucun compte cloud réel n'est interrogé">
          <span class="ing-sim-dot"></span>
          Données simulées
        </span>
        <button type="button" class="refresh-button" [disabled]="loading()" (click)="loadAll(false)">
          <svg viewBox="0 0 20 20" fill="none">
            <path d="M16.5 8A6.7 6.7 0 0 0 4.7 5.5L3 7m0 0V3.5M3 7h3.5M3.5 12a6.7 6.7 0 0 0 11.8 2.5L17 13m0 0v3.5M17 13h-3.5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
          Actualiser
        </button>
      </div>
    </div>

    <div class="ing-subtabs" role="tablist" aria-label="Vues ingestion">
      <button type="button" class="ing-subtab" [class.active]="subView() === 'dashboard'" (click)="subView.set('dashboard')">Tableau de bord</button>
      <button type="button" class="ing-subtab" [class.active]="subView() === 'resources'" (click)="subView.set('resources')">Ressources ({{ records().length }})</button>
      <button type="button" class="ing-subtab" [class.active]="subView() === 'history'" (click)="subView.set('history')">Historique ({{ history().length }})</button>
    </div>

    @if (error()) {
      <div class="error-banner" role="alert">
        <span>Erreur</span>
        <span>{{ error() }}</span>
        <button type="button" (click)="loadAll()">Réessayer</button>
      </div>
    }

    @if (successMessage()) {
      <div class="toast-banner" role="status">
        <span>{{ successMessage() }}</span>
        <button type="button" (click)="successMessage.set('')">Fermer</button>
      </div>
    }

    @if (subView() === 'dashboard') {
      @if (loading()) {
        <div class="panel ing-state">
          <strong>Chargement des indicateurs d'ingestion...</strong>
          <p>Récupération des données du mois {{ currentMonth }}.</p>
        </div>
      } @else if (records().length === 0 && !error()) {
        <div class="panel ing-state">
          <strong>Aucune ressource collectée pour le mois en cours</strong>
          <p>Lancez une collecte simulée AWS ou Azure depuis l'onglet Ressources.</p>
          <button type="button" class="export-button" (click)="subView.set('resources')">Aller à Ressources</button>
        </div>
      } @else if (records().length > 0) {
        <section class="kpi-grid kpi-grid-4" aria-label="Indicateurs ingestion">
          <article class="kpi-card">
            <div class="kpi-top">
              <span class="kpi-label">COÛT DU MOIS</span>
              <span class="kpi-icon spend-icon">
                <svg viewBox="0 0 24 24" fill="none"><path d="M12 3v18m4-13.5C15.2 6.4 13.8 6 12 6 9.8 6 8 7.1 8 8.8S9.8 11.5 12 12s4 1.7 4 3.4S14.2 18 12 18c-1.8 0-3.2-.6-4-1.5" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>
              </span>
            </div>
            <div class="kpi-number" style="font-size: 28px;">{{ formatMoney(totalCost()) }}</div>
            <div class="kpi-foot"><span class="kpi-note">Mois UTC {{ currentMonth }}</span></div>
          </article>

          <article class="kpi-card">
            <div class="kpi-top">
              <span class="kpi-label">NOMBRE DE RESSOURCES</span>
              <span class="kpi-icon budget-icon">
                <svg viewBox="0 0 24 24" fill="none"><path d="M7 18h10a4 4 0 0 0 .8-7.92A6 6 0 0 0 6.2 8.2 4.5 4.5 0 0 0 7 18Z" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg>
              </span>
            </div>
            <div class="kpi-number">{{ records().length }}</div>
            <div class="kpi-foot"><span class="kpi-note">{{ awsCount() }} AWS • {{ azureCount() }} Azure</span></div>
          </article>

          <article class="kpi-card">
            <div class="kpi-top">
              <span class="kpi-label">DERNIÈRE COLLECTE</span>
              <span class="kpi-icon spend-icon">
                <svg viewBox="0 0 24 24" fill="none"><circle cx="12" cy="12" r="9" stroke="currentColor" stroke-width="1.8"/><path d="M12 7v5l3 2" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>
              </span>
            </div>
            <div class="kpi-number" style="font-size: 19px; letter-spacing: -0.4px;">{{ formatDate(lastCollectionAt()) }}</div>
            <div class="kpi-foot"><span class="kpi-note">{{ history().length }} collecte{{ history().length > 1 ? 's' : '' }} enregistrée{{ history().length > 1 ? 's' : '' }}</span></div>
          </article>

          <article class="kpi-card">
            <div class="kpi-top">
              <span class="kpi-label">RESSOURCES PEU UTILISÉES</span>
              <span class="kpi-icon compliance-icon">
                <svg viewBox="0 0 24 24" fill="none"><path d="M12 3 2 20h20L12 3Z" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/><path d="M12 9v4m0 4h.01" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>
              </span>
            </div>
            <div class="kpi-number" style="color: var(--amber-text);">{{ lowCpuCount() }}</div>
            <div class="kpi-foot">
              <span class="kpi-note">
                Serveurs, GPU &amp; BDD (CPU &lt; 10 %)
                @if (unattachedCount() > 0) { • {{ unattachedCount() }} non attachée{{ unattachedCount() > 1 ? 's' : '' }} }
              </span>
            </div>
          </article>
        </section>

        <section class="charts-grid" style="grid-template-columns: minmax(300px, 1fr) minmax(360px, 1.35fr);">
          <article class="panel">
            <div class="panel-header">
              <div>
                <div class="section-kicker">MULTI-CLOUD</div>
                <h2>Coût par cloud</h2>
              </div>
              <span class="compliance-pill ing-pill-neutral">AWS vs Azure</span>
            </div>

            <div class="ing-donut-layout">
              <div class="ing-donut-wrap">
                <svg viewBox="0 0 130 130" width="100%" height="100%" role="img" aria-label="Coût par cloud">
                  <circle cx="65" cy="65" r="52" fill="none" stroke="#edf2f0" stroke-width="18"></circle>
                  @for (item of cloudBreakdown(); track item.provider) {
                    <circle cx="65" cy="65" r="52" fill="none"
                      [attr.stroke]="item.color" stroke-width="18"
                      [attr.stroke-dasharray]="item.dashArray"
                      [attr.stroke-dashoffset]="item.dashOffset"
                      transform="rotate(-90 65 65)"></circle>
                  }
                </svg>
                <div class="ing-donut-center">
                  <strong>{{ formatMoney(totalCost()) }}</strong>
                  <span>Total</span>
                </div>
              </div>

              <ul class="ing-legend">
                @for (item of cloudBreakdown(); track item.provider) {
                  <li>
                    <span class="provider-dot" [class.azure-dot]="item.provider === 'AZURE'"></span>
                    <div class="ing-legend-info">
                      <strong>{{ item.label }}</strong>
                      <small>{{ item.count }} ressource{{ item.count > 1 ? 's' : '' }}</small>
                    </div>
                    <div class="ing-legend-vals">
                      <strong>{{ formatMoney(item.cost) }}</strong>
                      <small>{{ formatPercent(item.percent) }}</small>
                    </div>
                  </li>
                }
              </ul>
            </div>
          </article>

          <article class="panel">
            <div class="panel-header">
              <div>
                <div class="section-kicker">RÉPARTITION</div>
                <h2>Coût par équipe</h2>
              </div>
              <span class="compliance-pill ing-pill-neutral">{{ teamBreakdown().length }} équipe{{ teamBreakdown().length > 1 ? 's' : '' }}</span>
            </div>

            <div class="breakdown-list">
              @for (team of teamBreakdown(); track team.team) {
                <div class="breakdown-item">
                  <div class="breakdown-top">
                    <div class="breakdown-name">
                      <span class="category-dot" [style.background]="team.color"></span>
                      {{ team.team }} <small style="color: var(--text-muted); font-weight: 500;">({{ team.count }})</small>
                    </div>
                    <div class="breakdown-amount">{{ formatMoney(team.cost) }}</div>
                  </div>
                  <div class="breakdown-bar-row">
                    <div class="breakdown-bar">
                      <span class="bar-fill" [style.width.%]="team.barWidth" [style.background]="team.color"></span>
                    </div>
                    <span class="breakdown-percent">{{ formatPercent(team.percent) }}</span>
                  </div>
                </div>
              }
            </div>
          </article>
        </section>
      }
    }

    @if (subView() === 'resources') {
      <div class="ing-bar">
        <div class="ing-inline-group">
          <label class="ing-inline-field">
            Cloud
            <select class="ing-select" [ngModel]="collectProvider()" (ngModelChange)="onProviderChange($event)">
              <option value="AWS">AWS</option>
              <option value="AZURE">Azure</option>
            </select>
          </label>
          <label class="ing-inline-field">
            N° de compte
            <input class="ing-input" style="width: 165px;" type="text" placeholder="Ex. aws-prod-101"
              [ngModel]="accountId()" (ngModelChange)="accountId.set($event)">
          </label>
          <button type="button" class="export-button" [disabled]="collecting()" (click)="triggerCollect()">
            {{ collecting() ? 'Collecte...' : 'Collecter' }}
          </button>
        </div>

        <div class="ing-inline-group">
          <label class="ing-inline-field" style="cursor: pointer;">
            <input type="checkbox" [ngModel]="autoEnabled()" (ngModelChange)="autoEnabled.set($event)">
            Collecte auto
          </label>
          <label class="ing-inline-field">
            Intervalle (min)
            <input class="ing-input" style="width: 72px;" type="number" min="1" step="1"
              [ngModel]="autoInterval()" (ngModelChange)="autoInterval.set($event)">
          </label>
          <button type="button" class="filter-button" style="height: 36px;" [disabled]="autoSaving()" (click)="saveAutoCollect()">
            Enregistrer
          </button>
          <span class="ing-auto-status">
            <span class="ing-auto-dot" [class.on]="autoConfig()?.enabled"></span>
            {{ autoConfig()?.enabled ? ('Active (' + autoConfig()?.intervalMinutes + ' min)') : 'Désactivée' }}
          </span>
        </div>
      </div>

      <section class="panel">
        <div class="table-header">
          <div>
            <div class="section-kicker">INVENTAIRE DU MOIS</div>
            <h2>Ressources actives ({{ filteredRecords().length }})</h2>
          </div>
          <button type="button" class="filter-button" [disabled]="filteredRecords().length === 0" (click)="exportCsv()">
            <svg viewBox="0 0 20 20" fill="none"><path d="M10 3v9m0-9L6.5 6.5M10 3l3.5 3.5M4 12v3.5A1.5 1.5 0 0 0 5.5 17h9a1.5 1.5 0 0 0 1.5-1.5V12" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>
            Export CSV
          </button>
        </div>

        <div class="ing-controls">
          <label class="ing-search">
            <svg viewBox="0 0 20 20" fill="none"><circle cx="8.5" cy="8.5" r="5.5" stroke="currentColor" stroke-width="1.6"/><path d="m13 13 4 4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>
            <input type="search" placeholder="Rechercher par ID, type, région ou équipe..."
              [ngModel]="search()" (ngModelChange)="search.set($event); resetPage()">
          </label>

          <div class="ing-inline-group">
            <select class="ing-select" [ngModel]="cloudFilter()" (ngModelChange)="cloudFilter.set($event); resetPage()">
              <option value="">Tous les clouds</option>
              <option value="AWS">AWS</option>
              <option value="AZURE">Azure</option>
            </select>
            <select class="ing-select" [ngModel]="teamFilter()" (ngModelChange)="teamFilter.set($event); resetPage()">
              <option value="">Toutes les équipes</option>
              @for (team of teams(); track team) {
                <option [value]="team">{{ team }}</option>
              }
            </select>
            <select class="ing-select" [ngModel]="alertFilter()" (ngModelChange)="alertFilter.set($event); resetPage()">
              <option value="ALL">Toutes les ressources</option>
              <option value="LOW_CPU">Peu utilisées (CPU &lt; 10 %)</option>
              <option value="UNATTACHED">Non attachées</option>
            </select>
            <select class="ing-select" [ngModel]="sortBy()" (ngModelChange)="sortBy.set($event); resetPage()">
              <option value="cost-desc">Coût décroissant</option>
              <option value="cost-asc">Coût croissant</option>
              <option value="cpu-asc">CPU croissant</option>
              <option value="name-asc">Nom (A → Z)</option>
            </select>
          </div>
        </div>

        @if (loading()) {
          <div class="ing-state"><strong>Chargement des ressources...</strong></div>
        } @else if (filteredRecords().length === 0) {
          <div class="ing-state">
            <strong>{{ records().length === 0 ? 'Aucune ressource pour le mois en cours' : 'Aucun résultat pour ces filtres' }}</strong>
            <p>{{ records().length === 0 ? 'Lancez une collecte AWS ou Azure.' : 'Essayez de modifier vos filtres.' }}</p>
            @if (records().length > 0) {
              <button type="button" class="filter-button" (click)="clearFilters()">Réinitialiser les filtres</button>
            }
          </div>
        } @else {
          <div class="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>RESSOURCE</th>
                  <th>CLOUD</th>
                  <th>ÉQUIPE / ENV</th>
                  <th>RÉGION</th>
                  <th>MÉTRIQUES</th>
                  <th class="ing-num">COÛT MENSUEL</th>
                  <th class="ing-num">ACTION</th>
                </tr>
              </thead>
              <tbody>
                @for (r of pagedRecords(); track r.id) {
                  <tr class="ing-clickable" (click)="openDetail(r)">
                    <td>
                      <span class="resource-mark" [class.azure-mark]="r.provider === 'AZURE'">{{ r.provider === 'AZURE' ? 'A' : '⌘' }}</span>
                      <span class="resource-name" style="max-width: 310px;">
                        <span class="ing-badges">
                          <span>{{ shortId(r.externalResourceId) }}</span>
                          @if (isLowCpu(r)) {
                            <span class="compliance-pill pill-warning" title="Serveur, GPU ou base de données avec CPU < 10 %"><span></span>Peu utilisé</span>
                          }
                          @if (isUnattached(r)) {
                            <span class="compliance-pill ing-pill-danger" title="Disque ou IP non attaché"><span></span>Non attaché</span>
                          }
                        </span>
                        <small>{{ translateType(r.resourceType) }} • {{ translateState(r.resourceState) }}</small>
                      </span>
                    </td>
                    <td>
                      <span class="provider-label">
                        <span class="provider-dot" [class.azure-dot]="r.provider === 'AZURE'"></span>
                        {{ r.provider === 'AZURE' ? 'Azure' : 'AWS' }}
                      </span>
                    </td>
                    <td>
                      <span class="team-label">{{ r.teamTag || 'non-assigné' }}</span>
                      <span class="compliance-pill ing-pill-neutral" style="margin-left: 6px; padding: 2px 8px; font-size: 10.5px;">{{ translateEnv(r.environmentTag) }}</span>
                      <small class="product-label">{{ r.productTag || '—' }} • {{ translateOwner(r.owner) }}</small>
                    </td>
                    <td>{{ r.region || '—' }}</td>
                    <td>
                      <span>{{ metricsSummary(r) }}</span>
                      <small class="product-label">{{ metricsSub(r) }}</small>
                    </td>
                    <td class="ing-num"><span class="table-amount">{{ formatMoney(r.billingAmount, r.currency) }}</span></td>
                    <td class="ing-num">
                      <button type="button" class="filter-button" style="height: 30px; padding: 0 10px; font-size: 12px;"
                        (click)="openDetail(r); $event.stopPropagation()">Détail</button>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }

        <div class="table-footer">
          <div class="ing-pager">
            <span>Affichage : <strong>{{ rangeLabel() }}</strong></span>
            <select class="ing-select" style="height: 30px; font-size: 12px;"
              [ngModel]="pageSize()" (ngModelChange)="onPageSizeChange($event)">
              <option [value]="5">5 / page</option>
              <option [value]="10">10 / page</option>
              <option [value]="25">25 / page</option>
            </select>
          </div>
          <div class="ing-pager">
            <button type="button" class="filter-button" style="height: 30px; padding: 0 10px; font-size: 12px;"
              [disabled]="safePageIndex() === 0" (click)="previousPage()">Précédent</button>
            <span>Page {{ safePageIndex() + 1 }} / {{ totalPages() }}</span>
            <button type="button" class="filter-button" style="height: 30px; padding: 0 10px; font-size: 12px;"
              [disabled]="safePageIndex() >= totalPages() - 1" (click)="nextPage()">Suivant</button>
          </div>
        </div>
      </section>
    }

    @if (subView() === 'history') {
      <section class="panel">
        <div class="table-header">
          <div>
            <div class="section-kicker">EXÉCUTIONS KAFKA &amp; BASE</div>
            <h2>Historique des collectes</h2>
          </div>
          <div class="ing-inline-group">
            <span class="compliance-pill ing-pill-neutral"><span></span>Total : {{ history().length }}</span>
            <span class="compliance-pill"><span></span>Réussies : {{ successCount() }}</span>
            <span class="compliance-pill ing-pill-danger"><span></span>Échecs : {{ failedCount() }}</span>
            <select class="ing-select" [ngModel]="historyFilter()" (ngModelChange)="historyFilter.set($event)">
              <option value="ALL">Toutes</option>
              <option value="SUCCESS">Réussies</option>
              <option value="FAILED">Échecs</option>
            </select>
          </div>
        </div>

        @if (loading()) {
          <div class="ing-state"><strong>Chargement de l'historique...</strong></div>
        } @else if (filteredHistory().length === 0) {
          <div class="ing-state">
            <strong>Aucune collecte enregistrée pour ce filtre</strong>
            <p>Chaque collecte réussie ou échouée est enregistrée ici.</p>
          </div>
        } @else {
          <div class="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>DATE</th>
                  <th>CLOUD</th>
                  <th>N° DE COMPTE</th>
                  <th class="ing-num">RESSOURCES</th>
                  <th>STATUT</th>
                  <th>ERREUR</th>
                </tr>
              </thead>
              <tbody>
                @for (item of filteredHistory(); track item.id) {
                  <tr>
                    <td>{{ formatDate(item.collectedAt) }}</td>
                    <td>
                      <span class="provider-label">
                        <span class="provider-dot" [class.azure-dot]="item.provider === 'AZURE'"></span>
                        {{ item.provider === 'AZURE' ? 'Azure' : item.provider }}
                      </span>
                    </td>
                    <td><span class="team-label">{{ item.accountId || '—' }}</span></td>
                    <td class="ing-num"><span class="table-amount">{{ item.resourceCount }}</span></td>
                    <td>
                      @if (item.status === 'SUCCESS') {
                        <span class="compliance-pill"><span></span>Réussie</span>
                      } @else {
                        <span class="compliance-pill ing-pill-danger"><span></span>Échec</span>
                      }
                    </td>
                    <td class="ing-err-cell">{{ item.errorMessage || '—' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
        <div class="table-footer">
          <span>{{ filteredHistory().length }} collecte{{ filteredHistory().length > 1 ? 's' : '' }} affichée{{ filteredHistory().length > 1 ? 's' : '' }}</span>
          <span>Topic Kafka : cloudoptima.ingestion.status</span>
        </div>
      </section>
    }

    @if (detailOpen()) {
      <div class="ing-backdrop" (click)="closeDetail()">
        <aside class="ing-drawer" role="dialog" aria-modal="true" (click)="$event.stopPropagation()">
          <div class="ing-drawer-head">
            <div>
              <div class="section-kicker">INSPECTION</div>
              <h2>Détail de la ressource</h2>
            </div>
            <button type="button" class="filter-button" style="height: 32px; padding: 0 12px;" (click)="closeDetail()">Fermer</button>
          </div>
          <div class="ing-drawer-body">
            @if (detailLoading()) {
              <div class="ing-state"><strong>Chargement du détail...</strong></div>
            } @else if (detailError()) {
              <div class="error-banner"><span>Erreur</span><span>{{ detailError() }}</span></div>
            } @else {
              @if (selectedRecord(); as rec) {
              <div class="ing-hero">
                <div class="ing-badges">
                  <span class="provider-label">
                    <span class="provider-dot" [class.azure-dot]="rec.provider === 'AZURE'"></span>
                    {{ rec.provider === 'AZURE' ? 'Azure' : 'AWS' }}
                  </span>
                  @if (isLowCpu(rec)) {
                    <span class="compliance-pill pill-warning"><span></span>Peu utilisé</span>
                  }
                  @if (isUnattached(rec)) {
                    <span class="compliance-pill ing-pill-danger"><span></span>Non attaché</span>
                  }
                </div>
                <div class="ing-hero-id">{{ rec.externalResourceId }}</div>
                <div class="ing-hero-cost">{{ formatMoney(rec.billingAmount, rec.currency) }} <small style="font-size: 13px; color: var(--text-muted); font-weight: 500;">/ mois</small></div>
              </div>

              <dl class="ing-detail-grid">
                <div><dt>Type</dt><dd>{{ translateType(rec.resourceType) }}</dd></div>
                <div><dt>État</dt><dd>{{ translateState(rec.resourceState) }}</dd></div>
                <div><dt>Région</dt><dd>{{ rec.region || '—' }}</dd></div>
                <div><dt>Attachée</dt><dd>{{ rec.attached ? 'Oui' : 'Non' }}</dd></div>
                <div><dt>Équipe</dt><dd>{{ rec.teamTag || 'non-assigné' }}</dd></div>
                <div><dt>Environnement</dt><dd>{{ translateEnv(rec.environmentTag) }}</dd></div>
                <div><dt>Produit</dt><dd>{{ rec.productTag || '—' }}</dd></div>
                <div><dt>Propriétaire</dt><dd>{{ translateOwner(rec.owner) }}</dd></div>
                <div><dt>CPU</dt><dd>{{ isCpuTracked(rec.resourceType) ? (rec.cpuUtilization.toFixed(1) + ' %') : 'N/A' }}</dd></div>
                <div><dt>Mémoire (RAM)</dt><dd>{{ isCpuTracked(rec.resourceType) ? (rec.memoryUtilization.toFixed(1) + ' %') : 'N/A' }}</dd></div>
                <div><dt>Stockage</dt><dd>{{ rec.storageGb.toFixed(0) }} Go</dd></div>
                <div><dt>Réseau</dt><dd>{{ formatNetwork(rec) }}</dd></div>
                <div><dt>Usage</dt><dd>{{ rec.usageQuantity.toFixed(0) }} {{ translateUnit(rec.usageUnit) }}</dd></div>
                <div class="full"><dt>Dernière collecte</dt><dd>{{ formatDate(rec.collectedAt) }}</dd></div>
                <div class="full"><dt>Token checkpoint</dt><dd class="ing-mono">{{ rec.checkpointToken || '—' }}</dd></div>
                <div class="full"><dt>Clé d'idempotence (SHA-256)</dt><dd class="ing-mono">{{ rec.idempotencyKey }}</dd></div>
              </dl>
              }
            }
          </div>
        </aside>
      </div>
    }
  `
})
export class IngestionPanelComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly baseUrl = '/api/ingestion';

  readonly subView = signal<SubView>('dashboard');
  readonly loading = signal(true);
  readonly collecting = signal(false);
  readonly paused = signal(false);
  readonly lastUpdated = signal<string | null>(null);
  readonly error = signal('');
  readonly successMessage = signal('');

  readonly records = signal<NormalizedResourceRecord[]>([]);
  readonly checkpoints = signal<IngestionCheckpoint[]>([]);
  readonly history = signal<IngestionCollectionHistory[]>([]);
  readonly autoConfig = signal<AutoCollectConfig | null>(null);
  readonly autoEnabled = signal(false);
  readonly autoInterval = signal(5);
  readonly autoSaving = signal(false);

  readonly collectProvider = signal<CloudProvider>('AWS');
  readonly accountId = signal('aws-prod-101');
  readonly search = signal('');
  readonly cloudFilter = signal('');
  readonly teamFilter = signal('');
  readonly alertFilter = signal<AlertFilter>('ALL');
  readonly historyFilter = signal<HistoryFilter>('ALL');
  readonly sortBy = signal<SortOption>('cost-desc');
  readonly pageSize = signal(10);
  readonly pageIndex = signal(0);

  readonly detailOpen = signal(false);
  readonly detailLoading = signal(false);
  readonly detailError = signal('');
  readonly selectedRecord = signal<NormalizedResourceRecord | null>(null);

  readonly currentMonth = (() => {
    const now = new Date();
    return `${now.getUTCFullYear()}-${String(now.getUTCMonth() + 1).padStart(2, '0')}`;
  })();

  readonly totalCost = computed(() =>
    this.records().reduce((sum, r) => sum + Number(r.billingAmount ?? 0), 0)
  );
  readonly awsCount = computed(() => this.records().filter(r => r.provider === 'AWS').length);
  readonly azureCount = computed(() => this.records().filter(r => r.provider === 'AZURE').length);
  readonly lowCpuCount = computed(() => this.records().filter(r => this.isLowCpu(r)).length);
  readonly unattachedCount = computed(() => this.records().filter(r => this.isUnattached(r)).length);
  readonly successCount = computed(() => this.history().filter(h => h.status === 'SUCCESS').length);
  readonly failedCount = computed(() => this.history().filter(h => h.status !== 'SUCCESS').length);

  readonly lastCollectionAt = computed(() => {
    const ts = [
      ...this.records().map(r => r.collectedAt),
      ...this.checkpoints().map(c => c.lastSuccessAt),
      ...this.history().map(h => h.collectedAt)
    ].filter(Boolean).sort();
    return ts.length ? ts[ts.length - 1] : null;
  });

  readonly teams = computed(() =>
    Array.from(new Set(this.records().map(r => r.teamTag || 'non-assigné'))).sort()
  );

  readonly cloudBreakdown = computed<CloudBreakdown[]>(() => {
    const list = this.records();
    const total = this.totalCost();
    const cfgs = [
      { provider: 'AWS', label: 'AWS', color: '#e89444' },
      { provider: 'AZURE', label: 'Azure', color: '#3484d8' }
    ];
    let offset = 0;
    return cfgs.map(cfg => {
      const subset = list.filter(r => r.provider === cfg.provider);
      const cost = subset.reduce((s, r) => s + Number(r.billingAmount ?? 0), 0);
      const percent = total > 0 ? (cost / total) * 100 : 0;
      const len = total > 0 ? (cost / total) * DONUT_CIRCUMFERENCE : 0;
      const entry: CloudBreakdown = {
        ...cfg,
        cost,
        count: subset.length,
        percent,
        dashArray: `${len.toFixed(2)} ${DONUT_CIRCUMFERENCE.toFixed(2)}`,
        dashOffset: -offset
      };
      offset += len;
      return entry;
    });
  });

  readonly teamBreakdown = computed<TeamBreakdown[]>(() => {
    const list = this.records();
    const total = this.totalCost();
    const map = new Map<string, { cost: number; count: number }>();
    for (const r of list) {
      const t = r.teamTag || 'non-assigné';
      const cur = map.get(t) ?? { cost: 0, count: 0 };
      cur.cost += Number(r.billingAmount ?? 0);
      cur.count += 1;
      map.set(t, cur);
    }
    const sorted = Array.from(map.entries())
      .map(([team, s]) => ({ team, ...s }))
      .sort((a, b) => b.cost - a.cost);
    const max = sorted.length ? sorted[0].cost : 0;
    return sorted.map((item, i) => ({
      ...item,
      percent: total > 0 ? (item.cost / total) * 100 : 0,
      barWidth: max > 0 ? Math.max(4, (item.cost / max) * 100) : 0,
      color: TEAM_COLORS[i % TEAM_COLORS.length]
    }));
  });

  readonly filteredRecords = computed(() => {
    const q = this.search().trim().toLowerCase();
    const cloud = this.cloudFilter();
    const team = this.teamFilter();
    const alert = this.alertFilter();
    const sort = this.sortBy();

    const filtered = this.records().filter(r => {
      if (cloud && r.provider !== cloud) return false;
      if (team && (r.teamTag || 'non-assigné') !== team) return false;
      if (alert === 'LOW_CPU' && !this.isLowCpu(r)) return false;
      if (alert === 'UNATTACHED' && !this.isUnattached(r)) return false;
      if (q) {
        const hay = [
          r.externalResourceId, r.resourceType, this.translateType(r.resourceType),
          r.region, r.teamTag, r.productTag, r.owner, r.provider
        ].join(' ').toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });

    return [...filtered].sort((a, b) => {
      if (sort === 'cost-asc') return Number(a.billingAmount ?? 0) - Number(b.billingAmount ?? 0);
      if (sort === 'cpu-asc') return Number(a.cpuUtilization ?? 0) - Number(b.cpuUtilization ?? 0);
      if (sort === 'name-asc') return this.shortId(a.externalResourceId).localeCompare(this.shortId(b.externalResourceId), 'fr');
      return Number(b.billingAmount ?? 0) - Number(a.billingAmount ?? 0);
    });
  });

  readonly filteredHistory = computed(() => {
    const f = this.historyFilter();
    if (f === 'SUCCESS') return this.history().filter(h => h.status === 'SUCCESS');
    if (f === 'FAILED') return this.history().filter(h => h.status !== 'SUCCESS');
    return this.history();
  });

  readonly totalPages = computed(() => Math.max(1, Math.ceil(this.filteredRecords().length / this.pageSize())));
  readonly safePageIndex = computed(() => Math.min(this.pageIndex(), this.totalPages() - 1));
  readonly pagedRecords = computed(() => {
    const start = this.safePageIndex() * this.pageSize();
    return this.filteredRecords().slice(start, start + this.pageSize());
  });
  readonly rangeLabel = computed(() => {
    const total = this.filteredRecords().length;
    if (!total) return '0 sur 0';
    const start = this.safePageIndex() * this.pageSize() + 1;
    return `${start}–${Math.min(total, start + this.pageSize() - 1)} sur ${total}`;
  });

  ngOnInit(): void {
    this.loadAll(false);
    this.loadAutoCollect();
    interval(5000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (!this.paused() && !this.collecting()) {
          this.loadAll(true);
        }
      });
  }

  togglePause(): void {
    this.paused.update(p => !p);
  }

  loadAll(silent = false): void {
    if (!silent) {
      this.loading.set(true);
      this.error.set('');
    }

    forkJoin({
      records: this.http.get<NormalizedResourceRecord[]>(`${this.baseUrl}/records/current-month`),
      checkpoints: this.http.get<IngestionCheckpoint[]>(`${this.baseUrl}/checkpoints`),
      history: this.http.get<IngestionCollectionHistory[]>(`${this.baseUrl}/history`)
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: data => {
          this.records.set(Array.isArray(data.records) ? data.records : []);
          this.checkpoints.set(Array.isArray(data.checkpoints) ? data.checkpoints : []);
          this.history.set(Array.isArray(data.history) ? data.history : []);
          this.lastUpdated.set(new Date().toLocaleTimeString('fr-FR'));
          this.loading.set(false);
        },
        error: err => {
          if (!silent) this.error.set(this.extractError(err, 'Impossible de charger les données d\'ingestion.'));
          this.loading.set(false);
        }
      });
  }

  loadAutoCollect(): void {
    this.http.get<AutoCollectConfig>(`${this.baseUrl}/auto-collect`)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: cfg => {
          this.autoConfig.set(cfg);
          this.autoEnabled.set(Boolean(cfg.enabled));
          this.autoInterval.set(Number(cfg.intervalMinutes || 5));
        },
        error: () => { /* silencieux */ }
      });
  }

  saveAutoCollect(): void {
    const interval = Number(this.autoInterval());
    if (!Number.isInteger(interval) || interval < 1) {
      this.error.set('L\'intervalle doit être un nombre entier d\'au moins 1 minute.');
      return;
    }
    this.autoSaving.set(true);
    this.error.set('');
    this.successMessage.set('');
    this.http.put<AutoCollectConfig>(`${this.baseUrl}/auto-collect`, {
      enabled: this.autoEnabled(),
      intervalMinutes: interval
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: cfg => {
          this.autoConfig.set(cfg);
          this.autoSaving.set(false);
          this.successMessage.set(cfg.enabled
            ? `Collecte automatique activée (${cfg.intervalMinutes} min).`
            : 'Collecte automatique désactivée.');
        },
        error: err => {
          this.autoSaving.set(false);
          this.error.set(this.extractError(err, 'Impossible de mettre à jour la collecte automatique.'));
        }
      });
  }

  onProviderChange(provider: CloudProvider): void {
    this.collectProvider.set(provider);
    const acc = this.accountId().trim();
    if (provider === 'AWS' && (acc === 'az-sub-202' || !acc)) this.accountId.set('aws-prod-101');
    if (provider === 'AZURE' && (acc === 'aws-prod-101' || !acc)) this.accountId.set('az-sub-202');
  }

  triggerCollect(): void {
    if (this.collecting()) return;
    const acc = this.accountId().trim();
    if (!acc) {
      this.error.set('Veuillez saisir un N° de compte avant de lancer la collecte.');
      return;
    }
    const provider = this.collectProvider();
    this.collecting.set(true);
    this.error.set('');
    this.successMessage.set('');

    this.http.post<CollectResponse>(`${this.baseUrl}/collect`, {
      provider,
      accountId: acc,
      asyncViaRabbitMq: false
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: res => {
          this.collecting.set(false);
          this.successMessage.set(`Collecte ${provider === 'AZURE' ? 'Azure' : 'AWS'} terminée (${res.count ?? 0} ressources traitées).`);
          this.loadAll(true);
        },
        error: err => {
          this.collecting.set(false);
          this.error.set(this.extractError(err, 'La collecte a échoué.'));
          this.loadAll(true);
        }
      });
  }

  openDetail(record: NormalizedResourceRecord): void {
    this.detailOpen.set(true);
    this.detailLoading.set(true);
    this.detailError.set('');
    this.selectedRecord.set(null);

    this.http.get<NormalizedResourceRecord>(`${this.baseUrl}/records/${record.id}`)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: detail => {
          this.selectedRecord.set(detail);
          this.detailLoading.set(false);
        },
        error: err => {
          this.detailError.set(this.extractError(err, 'Impossible de charger le détail de la ressource.'));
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
    const esc = (v: unknown) => {
      const s = String(v ?? '');
      return /[;"\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
    };
    const headers = ['ID Ressource', 'Cloud', 'Type', 'État', 'Équipe', 'Produit', 'Environnement', 'Propriétaire', 'Région', 'CPU (%)', 'RAM (%)', 'Stockage (Go)', 'Réseau (Mbps)', 'Usage', 'Unité', 'Attaché', 'Alerte', 'Coût mensuel', 'Devise', 'Date collecte'];
    const lines = rows.map(r => {
      const alerts: string[] = [];
      if (this.isLowCpu(r)) alerts.push('Peu utilisé');
      if (this.isUnattached(r)) alerts.push('Non attaché');
      return [
        r.externalResourceId, r.provider, this.translateType(r.resourceType), this.translateState(r.resourceState),
        r.teamTag || 'non-assigné', r.productTag || '', this.translateEnv(r.environmentTag), this.translateOwner(r.owner),
        r.region, Number(r.cpuUtilization ?? 0).toFixed(1), Number(r.memoryUtilization ?? 0).toFixed(1),
        Number(r.storageGb ?? 0).toFixed(0), Number(r.networkMbps ?? 0).toFixed(1), Number(r.usageQuantity ?? 0).toFixed(0), this.translateUnit(r.usageUnit),
        r.attached ? 'Oui' : 'Non', alerts.join(' / ') || 'OK', Number(r.billingAmount ?? 0).toFixed(2),
        r.currency || 'USD', r.collectedAt || ''
      ].map(esc).join(';');
    });
    const csv = '\uFEFF' + [headers.map(esc).join(';'), ...lines].join('\r\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `cloudoptima-ressources-${this.currentMonth}.csv`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
  }

  resetPage(): void { this.pageIndex.set(0); }
  onPageSizeChange(v: number | string): void { this.pageSize.set(Number(v) || 10); this.pageIndex.set(0); }
  previousPage(): void { this.pageIndex.update(p => Math.max(0, p - 1)); }
  nextPage(): void { this.pageIndex.update(p => Math.min(this.totalPages() - 1, p + 1)); }
  clearFilters(): void {
    this.search.set(''); this.cloudFilter.set(''); this.teamFilter.set('');
    this.alertFilter.set('ALL'); this.sortBy.set('cost-desc'); this.pageIndex.set(0);
  }

  isCpuTracked(t: string): boolean { return !NON_CPU_TYPES.has(t); }
  isLowCpu(r: NormalizedResourceRecord): boolean {
    return LOW_CPU_ELIGIBLE_TYPES.has(r.resourceType) && Number(r.cpuUtilization ?? 0) < 10;
  }
  isUnattached(r: NormalizedResourceRecord): boolean { return r.attached === false; }
  translateType(t: string): string { return TYPE_LABELS[t] ?? t ?? 'Ressource'; }
  translateState(s: string): string { return STATE_LABELS[String(s || 'unknown').toLowerCase()] ?? s ?? 'Inconnu'; }
  translateEnv(e: string): string { return ENV_LABELS[String(e || 'unknown').toLowerCase()] ?? e ?? 'Non défini'; }
  translateOwner(o: string): string { return !o || o === 'unassigned' ? 'non assigné' : o; }
  translateUnit(u: string): string { return UNIT_LABELS[u] ?? u ?? ''; }
  shortId(id: string): string {
    if (!id) return '—';
    if (id.length <= 42) return id;
    const parts = id.split('/');
    return parts[parts.length - 1] || id;
  }
  metricsSummary(r: NormalizedResourceRecord): string {
    if (!this.isCpuTracked(r.resourceType)) {
      return r.resourceType === 'ELASTIC_IP' ? 'Réseau public' : 'Stockage alloué';
    }
    return `CPU ${Number(r.cpuUtilization ?? 0).toFixed(1)} % • RAM ${Number(r.memoryUtilization ?? 0).toFixed(1)} %`;
  }
  metricsSub(r: NormalizedResourceRecord): string {
    const usage = `${Number(r.usageQuantity ?? 0).toFixed(0)} ${this.translateUnit(r.usageUnit)}`.trim();
    return Number(r.storageGb ?? 0) > 0 ? `${Number(r.storageGb).toFixed(0)} Go • ${usage}` : usage;
  }
  formatNetwork(r: NormalizedResourceRecord): string {
    if (r.networkMbps == null) return '—';
    return `${Number(r.networkMbps).toFixed(1)} Mbps`;
  }
  formatMoney(amount: number | null | undefined, currency = 'USD'): string {
    return new Intl.NumberFormat('fr-FR', {
      style: 'currency', currency: currency || 'USD', minimumFractionDigits: 2, maximumFractionDigits: 2
    }).format(Number(amount ?? 0));
  }
  formatDate(iso: string | null | undefined): string {
    if (!iso) return 'Aucune collecte';
    const d = new Date(iso);
    return Number.isNaN(d.getTime()) ? '—' : new Intl.DateTimeFormat('fr-FR', { dateStyle: 'short', timeStyle: 'medium' }).format(d);
  }
  formatPercent(v: number): string { return `${v.toFixed(1).replace('.', ',')} %`; }

  private extractError(err: unknown, fallback: string): string {
    if (err instanceof HttpErrorResponse) {
      if (err.status === 0) return 'Impossible de joindre le service d\'ingestion via la Gateway (:8090).';
      if (err.error && typeof err.error === 'object' && typeof err.error.message === 'string' && err.error.message.trim()) {
        return err.error.message;
      }
      return `${fallback} (HTTP ${err.status})`;
    }
    return err instanceof Error && err.message ? err.message : fallback;
  }
}
