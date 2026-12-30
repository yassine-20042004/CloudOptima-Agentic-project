import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, of, timer } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

interface AnalyticsSummary {
  totalAnomalies: number;
  anomaliesBySeverity: Record<string, number>;
  totalRecommendations: number;
  totalOrphanResources: number;
  orphansByCategory: Record<string, number>;
  estimatedMonthlySavings: number;
  totalForecasts: number;
  averageForecastMapePercent: number;
  averageTeamWasteScore: number;
  teamsTracked: number;
}

interface AnomalyItem {
  id: number;
  resourceId: string;
  provider: string;
  team: string;
  environment: string;
  anomalyType: string;
  algorithm: string;
  anomalyScore: number;
  isolationForestScore?: number;
  vaeScore?: number;
  expectedCost: number;
  actualCost: number;
  severity: string;
  detectionLatencyMs?: number;
  detectionEngine?: string;
  detectedAt: string;
}

interface RecommendationItem {
  id: number;
  resourceId: string;
  provider: string;
  resourceType: string;
  team: string;
  environment: string;
  currentSpec: string;
  recommendedSpec: string;
  recommendedAction: string;
  estimatedMonthlySavings: number;
  riskLevel: string;
  wasteScore: number;
  confidenceScore?: number;
  orphanResource: boolean;
  orphanCategory?: string;
  orphanReason?: string;
}

interface TeamWasteScore {
  team: string;
  resourceCount: number;
  orphanCount: number;
  averageWasteScore: number;
  maxWasteScore: number;
  totalBillingAmount: number;
  totalEstimatedMonthlyWaste: number;
  wastePercentage: number;
  wasteLevel: string;
}

interface HourlyPoint {
  hour: number;
  predicted: number;
  lower: number;
  upper: number;
}

interface CostForecastItem {
  id: number;
  team: string;
  horizonHours: number;
  modelName: string;
  predictedCost: number;
  gbmComponent?: number;
  lstmComponent?: number;
  lowerBound: number;
  upperBound: number;
  mapePercent: number;
  evaluationMethod?: string;
  forecastEngine?: string;
  hourlyBreakdownJson?: string;
  generatedAt: string;
}

interface ModelEvaluationReport {
  anomalyDetection: {
    modelName: string;
    totalSamples: number;
    truePositives: number;
    falsePositives: number;
    trueNegatives: number;
    falseNegatives: number;
    precisionPercent: number;
    recallPercent: number;
    f1ScorePercent: number;
    accuracyPercent: number;
    avgDecisionLatencyMs: number;
    meetsCa03PrecisionThreshold: boolean;
    meetsCa03LatencyThreshold: boolean;
  };
  forecasting24h: {
    modelName: string;
    teamsEvaluated: number;
    averageMapePercent: number;
    maxMapePercent: number;
    meetsCa04Threshold: boolean;
    perTeamBacktest: Array<{
      team: string;
      backtestMapePercent: number;
      predictedNext24h: number;
      gbmComponent: number;
      lstmComponent: number;
    }>;
  };
  executionEngine: string;
  sidecarEnabled: boolean;
  evaluatedAt: string;
}

@Component({
  selector: 'app-analytics-panel',
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-heading">
      <div>
        <div class="eyebrow"><span class="eyebrow-star">✦</span> EF-ANA · SALAHEDINNE MANAA · DATA & ML</div>
        <h1>ML Analytics & <span>Forecasting.</span></h1>
        <p class="page-subtitle">Real-time anomaly detection (Isolation Forest + VAE), 24h GBM-LSTM forecasting, orphan detection & team waste scores.</p>
      </div>
      <div class="heading-actions">
        <label class="period-select">
          <select [ngModel]="forecastTeam()" (ngModelChange)="forecastTeam.set($event)">
            @for (t of teamOptions; track t) {
              <option [value]="t">{{ t }}</option>
            }
          </select>
        </label>
        <button class="refresh-button" [class.btn-active]="autoRefresh()" (click)="autoRefresh.set(!autoRefresh())">
          {{ autoRefresh() ? '● Live 5s' : '○ Live off' }}
        </button>
        <button class="refresh-button" (click)="loadAll()" [disabled]="loading()">
          <svg viewBox="0 0 20 20" fill="none"><path d="M16.5 8A6.7 6.7 0 0 0 4.7 5.5L3 7m0 0V3.5M3 7h3.5M3.5 12a6.7 6.7 0 0 0 11.8 2.5L17 13m0 0v3.5M17 13h-3.5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/></svg>
          Refresh
        </button>
        <button class="export-button" (click)="runForecast()" [disabled]="runningForecast()">
          {{ runningForecast() ? 'Forecasting…' : 'Run 24h Forecast' }}
        </button>
      </div>
    </div>

    @if (error()) {
      <div class="error-banner">
        <span>Unable to reach analytics-service.</span>
        <span>{{ error() }}</span>
        <button (click)="loadAll()">Try again</button>
      </div>
    }
    @if (toast()) {
      <div class="toast-banner">
        <span>{{ toast() }}</span>
        <button (click)="toast.set('')">Dismiss</button>
      </div>
    }

    <!-- KPI Cards -->
    <section class="kpi-grid kpi-grid-4" aria-label="Analytics overview">
      <article class="kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">ANOMALIES DETECTED</span>
          <span class="kpi-icon ana-icon-red">!</span>
        </div>
        <div class="kpi-number">{{ summary()?.totalAnomalies ?? 0 }}</div>
        <div class="kpi-foot">
          <span class="severity-chip chip-critical">{{ summary()?.anomaliesBySeverity?.['CRITICAL'] ?? 0 }} critical</span>
          <span class="kpi-note">{{ summary()?.anomaliesBySeverity?.['HIGH'] ?? 0 }} high · {{ summary()?.anomaliesBySeverity?.['MEDIUM'] ?? 0 }} med</span>
        </div>
      </article>

      <article class="kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">POTENTIAL MONTHLY SAVINGS</span>
          <span class="kpi-icon spend-icon">$</span>
        </div>
        <div class="kpi-number">{{ money(summary()?.estimatedMonthlySavings ?? 0) }}</div>
        <div class="kpi-foot">
          <span class="trend-chip">{{ summary()?.totalRecommendations ?? 0 }} <span>actions</span></span>
          <span class="kpi-note">rightsizing & cleanup</span>
        </div>
      </article>

      <article class="kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">ORPHAN RESOURCES</span>
          <span class="kpi-icon compliance-icon">◎</span>
        </div>
        <div class="kpi-number">{{ summary()?.totalOrphanResources ?? 0 }}</div>
        <div class="kpi-foot">
          <span class="status-text">4 categories tracked</span>
          <span class="kpi-note">avg waste {{ summary()?.averageTeamWasteScore ?? 0 | number:'1.0-1' }}</span>
        </div>
      </article>

      <article class="kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">24H FORECAST MAPE</span>
          <span class="kpi-icon budget-icon">≈</span>
        </div>
        <div class="kpi-number">{{ summary()?.averageForecastMapePercent ?? 0 | number:'1.1-2' }}<span class="kpi-suffix">%</span></div>
        <div class="kpi-foot">
          <span class="ca-badge" [class.ca-pass]="(summary()?.averageForecastMapePercent ?? 0) <= 15">
            CA-04 {{ (summary()?.averageForecastMapePercent ?? 0) <= 15 ? 'PASS' : 'CHECK' }} (≤ 15%)
          </span>
          <span class="kpi-note">{{ summary()?.totalForecasts ?? 0 }} forecasts</span>
        </div>
      </article>
    </section>

    <!-- Model Quality Benchmarks (CA-03 & CA-04) -->
    @if (evaluation(); as evalData) {
      <section class="panel model-eval-panel">
        <div class="panel-header">
          <div>
            <div class="section-kicker">MODEL VALIDATION · CA-03 & CA-04</div>
            <h2>Live ML model quality</h2>
          </div>
          <span class="engine-pill">{{ evalData.executionEngine }} · Sidecar {{ evalData.sidecarEnabled ? 'ON' : 'Fallback ready' }}</span>
        </div>
        <div class="eval-grid">
          <div class="eval-box">
            <div class="eval-title">
              <strong>{{ evalData.anomalyDetection.modelName }}</strong>
              <span class="ca-badge" [class.ca-pass]="evalData.anomalyDetection.meetsCa03PrecisionThreshold">
                {{ evalData.anomalyDetection.meetsCa03PrecisionThreshold ? 'CA-03 PASS (>90%)' : 'CA-03 CHECK' }}
              </span>
            </div>
            <div class="eval-stats">
              <div><small>Precision</small><b>{{ evalData.anomalyDetection.precisionPercent | number:'1.1-1' }}%</b></div>
              <div><small>Recall</small><b>{{ evalData.anomalyDetection.recallPercent | number:'1.1-1' }}%</b></div>
              <div><small>F1 Score</small><b>{{ evalData.anomalyDetection.f1ScorePercent | number:'1.1-1' }}%</b></div>
              <div><small>Avg Latency</small><b>{{ evalData.anomalyDetection.avgDecisionLatencyMs | number:'1.0-1' }} ms</b></div>
            </div>
            <div class="eval-meter"><span [style.width.%]="evalData.anomalyDetection.precisionPercent"></span></div>
          </div>
          <div class="eval-box">
            <div class="eval-title">
              <strong>{{ evalData.forecasting24h.modelName }}</strong>
              <span class="ca-badge" [class.ca-pass]="evalData.forecasting24h.meetsCa04Threshold">
                {{ evalData.forecasting24h.meetsCa04Threshold ? 'CA-04 PASS (≤15%)' : 'CA-04 CHECK' }}
              </span>
            </div>
            <div class="eval-stats">
              <div><small>Avg MAPE</small><b>{{ evalData.forecasting24h.averageMapePercent | number:'1.1-2' }}%</b></div>
              <div><small>Max MAPE</small><b>{{ evalData.forecasting24h.maxMapePercent | number:'1.1-2' }}%</b></div>
              <div><small>Teams Tested</small><b>{{ evalData.forecasting24h.teamsEvaluated }}</b></div>
              <div><small>Samples</small><b>{{ evalData.anomalyDetection.totalSamples }}</b></div>
            </div>
            <div class="eval-meter eval-meter-indigo"><span [style.width.%]="evalData.forecasting24h.averageMapePercent <= 15 ? (100 - evalData.forecasting24h.averageMapePercent * 4) : 10"></span></div>
          </div>
        </div>
      </section>
    }

    <!-- Forecast 24h Curve & Team Waste Scores -->
    <section class="charts-grid">
      <article class="panel trend-panel">
        <div class="panel-header">
          <div>
            <div class="section-kicker">EF-ANA-02 · HYBRID GBM-LSTM</div>
            <h2>24-hour cost forecast</h2>
          </div>
          @if (forecasts().length) {
            <label class="group-select">
              <select [ngModel]="selectedForecastIndex()" (ngModelChange)="selectedForecastIndex.set(+$event)">
                @for (fc of forecasts(); track fc.id; let i = $index) {
                  <option [value]="i">{{ fc.team }} ({{ fc.mapePercent | number:'1.1-2' }}% MAPE)</option>
                }
              </select>
            </label>
          }
        </div>
        @if (activeForecast(); as fc) {
          <div class="trend-total">
            {{ money(fc.predictedCost) }}
            <span>GBM {{ money(fc.gbmComponent ?? 0) }} · LSTM {{ money(fc.lstmComponent ?? 0) }} · MAPE {{ fc.mapePercent | number:'1.1-2' }}%</span>
          </div>
          <div class="chart-wrap">
            <div class="y-axis">
              <span>{{ money(hourlyMax()) }}</span>
              <span>{{ money(hourlyMax() * 0.5) }}</span>
              <span>$0</span>
            </div>
            <div class="chart-area">
              <div class="grid-lines"><i></i><i></i><i></i><i></i></div>
              <svg class="trend-svg" viewBox="0 0 680 150" preserveAspectRatio="none" role="img" aria-label="24-hour forecast">
                @if (hourlyPoints().length > 1) {
                  <path [attr.d]="hourlyBandPath()" fill="#14b88a" opacity="0.14"/>
                  <path [attr.d]="hourlyLinePath()" fill="none" stroke="#12a77c" stroke-width="2.5" vector-effect="non-scaling-stroke"/>
                }
              </svg>
              <div class="x-axis"><span>00:00</span><span>06:00</span><span>12:00</span><span>18:00</span><span>23:00</span></div>
            </div>
          </div>
          <div class="chart-footer">
            <span><span class="chart-dot"></span>Predicted hourly cost with confidence band ({{ money(fc.lowerBound) }} – {{ money(fc.upperBound) }})</span>
            <span>{{ fc.evaluationMethod || 'WALK_FORWARD_BACKTEST' }}</span>
          </div>
        } @else {
          <div class="empty-chart">No forecasts yet. Click "Run 24h Forecast" above.</div>
        }
      </article>

      <article class="panel breakdown-panel">
        <div class="panel-header">
          <div>
            <div class="section-kicker">EF-ANA-10 · CA-05</div>
            <h2>Team waste scores</h2>
          </div>
        </div>
        <div class="breakdown-list">
          @for (team of teamWaste(); track team.team) {
            <div class="breakdown-item">
              <div class="breakdown-top">
                <div class="breakdown-name">
                  <span class="waste-dot" [class]="'waste-dot waste-' + team.wasteLevel.toLowerCase()"></span>
                  <strong>{{ team.team }}</strong>
                  <small class="muted-inline">({{ team.orphanCount }} orphan{{ team.orphanCount === 1 ? '' : 's' }})</small>
                </div>
                <div class="breakdown-amount">{{ money(team.totalEstimatedMonthlyWaste) }}/mo</div>
              </div>
              <div class="breakdown-bar-row">
                <div class="breakdown-bar">
                  <span class="bar-fill" [class]="'bar-fill waste-bar-' + team.wasteLevel.toLowerCase()" [style.width.%]="team.averageWasteScore"></span>
                </div>
                <span class="breakdown-percent">{{ team.averageWasteScore | number:'1.0-0' }}</span>
              </div>
            </div>
          } @empty {
            <div class="empty-chart">No team waste scores yet.</div>
          }
        </div>
      </article>
    </section>

    <!-- Anomalies Table -->
    <section class="panel ana-table-panel">
      <div class="table-header">
        <div>
          <div class="section-kicker">EF-ANA-01 · ISOLATION FOREST & VAE</div>
          <h2>Detected anomalies</h2>
        </div>
        <div class="table-actions">
          <label class="group-select">
            <select [ngModel]="anomalyPageSize()" (ngModelChange)="setAnomalyPageSize(+$event)" aria-label="Anomalies per page">
              @for (size of pageSizeOptions; track size) {
                <option [value]="size">{{ size }} / page</option>
              }
            </select>
          </label>
          <label class="group-select">
            <select [ngModel]="severityFilter()" (ngModelChange)="setSeverityFilter($event)">
              <option value="">All severities</option>
              <option value="CRITICAL">Critical</option>
              <option value="HIGH">High</option>
              <option value="MEDIUM">Medium</option>
            </select>
          </label>
        </div>
      </div>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th>RESOURCE</th>
              <th>TYPE / ALGO</th>
              <th>IF SCORE</th>
              <th>VAE SCORE</th>
              <th>COMBINED</th>
              <th>ACTUAL / EXPECTED</th>
              <th>SEVERITY</th>
            </tr>
          </thead>
          <tbody>
            @for (a of paginatedAnomalies(); track a.id) {
              <tr>
                <td>
                  <span class="resource-mark" [class.azure-mark]="a.provider === 'AZURE'">{{ a.provider === 'AZURE' ? 'A' : '⌘' }}</span>
                  <span class="resource-name">{{ a.resourceId }}<small>{{ a.team }} · {{ a.environment }}</small></span>
                </td>
                <td>
                  <span class="team-label">{{ a.anomalyType }}</span>
                  <small class="product-label">{{ a.algorithm }}</small>
                </td>
                <td>
                  <div class="score-cell">
                    <div class="score-bar"><span [style.width.%]="(a.isolationForestScore ?? 0) * 100"></span></div>
                    <span class="score-num">{{ (a.isolationForestScore ?? 0) | number:'1.2-2' }}</span>
                  </div>
                </td>
                <td>
                  <div class="score-cell">
                    <div class="score-bar vae-bar"><span [style.width.%]="(a.vaeScore ?? 0) * 100"></span></div>
                    <span class="score-num">{{ (a.vaeScore ?? 0) | number:'1.2-2' }}</span>
                  </div>
                </td>
                <td><strong>{{ a.anomalyScore | number:'1.3-3' }}</strong></td>
                <td>
                  <span class="table-amount">{{ money(a.actualCost) }}</span>
                  <small class="allocation-source">exp {{ money(a.expectedCost) }}</small>
                </td>
                <td>
                  <span class="severity-chip" [class]="'severity-chip chip-' + a.severity.toLowerCase()">{{ a.severity }}</span>
                </td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="empty-table">No anomalies match this filter.</td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (filteredAnomalies().length > 0) {
        <div class="pagination-bar">
          <span class="pagination-info">
            Showing <strong>{{ anomalyStartIndex() }}–{{ anomalyEndIndex() }}</strong> of <strong>{{ filteredAnomalies().length }}</strong> anomalies
          </span>
          <div class="pagination-controls">
            <button type="button" class="page-btn" (click)="goToAnomalyPage(anomalyPage() - 1)" [disabled]="anomalyPage() <= 1">
              ‹ Prev
            </button>
            @for (item of anomalyPageNumbers(); track $index) {
              @if (item === -1) {
                <span class="page-ellipsis">…</span>
              } @else {
                <button type="button" class="page-btn" [class.active]="item === anomalyPage()" (click)="goToAnomalyPage(item)">
                  {{ item }}
                </button>
              }
            }
            <button type="button" class="page-btn" (click)="goToAnomalyPage(anomalyPage() + 1)" [disabled]="anomalyPage() >= anomalyTotalPages()">
              Next ›
            </button>
          </div>
        </div>
      }
    </section>

    <!-- Orphans & Rightsizing Table -->
    <section class="panel ana-table-panel">
      <div class="table-header">
        <div>
          <div class="section-kicker">EF-ANA-03 & EF-ANA-05</div>
          <h2>Orphan resources & rightsizing recommendations</h2>
        </div>
        <div class="table-actions">
          <label class="group-select">
            <select [ngModel]="recPageSize()" (ngModelChange)="setRecPageSize(+$event)" aria-label="Recommendations per page">
              @for (size of pageSizeOptions; track size) {
                <option [value]="size">{{ size }} / page</option>
              }
            </select>
          </label>
          <button class="filter-button" [class.btn-active]="orphansOnly()" (click)="toggleOrphansOnly()">
            {{ orphansOnly() ? 'Showing orphans only' : 'Show orphans only' }}
          </button>
        </div>
      </div>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th>RESOURCE</th>
              <th>CATEGORY</th>
              <th>RECOMMENDED ACTION</th>
              <th>WASTE SCORE</th>
              <th>MONTHLY SAVINGS</th>
              <th>RISK</th>
            </tr>
          </thead>
          <tbody>
            @for (r of paginatedRecommendations(); track r.id) {
              <tr>
                <td>
                  <span class="resource-name">{{ r.resourceId }}<small>{{ r.provider }} · {{ r.resourceType }} · {{ r.team }}</small></span>
                </td>
                <td>
                  @if (r.orphanResource && r.orphanCategory) {
                    <span class="orphan-pill">{{ r.orphanCategory }}</span>
                  } @else {
                    <span class="kpi-note">Rightsize</span>
                  }
                </td>
                <td>
                  <span class="team-label">{{ r.recommendedAction }}</span>
                  <small class="product-label wrap-cell">{{ r.recommendedSpec }}</small>
                </td>
                <td><strong>{{ r.wasteScore | number:'1.0-0' }}/100</strong></td>
                <td><span class="savings-text">+{{ money(r.estimatedMonthlySavings) }}/mo</span></td>
                <td><span class="severity-chip" [class]="'severity-chip risk-' + r.riskLevel.toLowerCase()">{{ r.riskLevel }}</span></td>
              </tr>
            } @empty {
              <tr><td colspan="6" class="empty-table">No recommendations found.</td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (filteredRecommendations().length > 0) {
        <div class="pagination-bar">
          <span class="pagination-info">
            Showing <strong>{{ recStartIndex() }}–{{ recEndIndex() }}</strong> of <strong>{{ filteredRecommendations().length }}</strong> recommendations
          </span>
          <div class="pagination-controls">
            <button type="button" class="page-btn" (click)="goToRecPage(recPage() - 1)" [disabled]="recPage() <= 1">
              ‹ Prev
            </button>
            @for (item of recPageNumbers(); track $index) {
              @if (item === -1) {
                <span class="page-ellipsis">…</span>
              } @else {
                <button type="button" class="page-btn" [class.active]="item === recPage()" (click)="goToRecPage(item)">
                  {{ item }}
                </button>
              }
            }
            <button type="button" class="page-btn" (click)="goToRecPage(recPage() + 1)" [disabled]="recPage() >= recTotalPages()">
              Next ›
            </button>
          </div>
        </div>
      }
    </section>

    <!-- Interactive Resource Analyzer (Demo tool) -->
    <section class="panel analyzer-panel">
      <div class="panel-header">
        <div>
          <div class="section-kicker">LIVE INFERENCE · POST /API/ANALYTICS/ANALYZE</div>
          <h2>Test a cloud resource</h2>
        </div>
      </div>
      <div class="preset-row">
        <span>Quick presets:</span>
        <button class="preset-btn" type="button" (click)="applyPreset('gpu')">Idle GPU</button>
        <button class="preset-btn" type="button" (click)="applyPreset('spike')">Cost Spike DB</button>
        <button class="preset-btn" type="button" (click)="applyPreset('disk')">Orphan Disk</button>
        <button class="preset-btn" type="button" (click)="applyPreset('snap')">Obsolete Snapshot</button>
        <button class="preset-btn" type="button" (click)="applyPreset('healthy')">Healthy VM</button>
      </div>
      <div class="analyzer-form">
        <label>Resource ID <input [(ngModel)]="sample.externalResourceId" placeholder="i-demo-gpu-01"></label>
        <label>Provider
          <select [(ngModel)]="sample.provider">
            <option value="AWS">AWS</option>
            <option value="AZURE">AZURE</option>
          </select>
        </label>
        <label>Type
          <select [(ngModel)]="sample.resourceType">
            <option value="GPU_INSTANCE">GPU_INSTANCE</option>
            <option value="COMPUTE_VM">COMPUTE_VM</option>
            <option value="DATABASE">DATABASE</option>
            <option value="KUBERNETES_NODE">KUBERNETES_NODE</option>
            <option value="STORAGE_DISK">STORAGE_DISK</option>
            <option value="SNAPSHOT">SNAPSHOT</option>
            <option value="ELASTIC_IP">ELASTIC_IP</option>
          </select>
        </label>
        <label>Cost ($) <input type="number" [(ngModel)]="sample.billingAmount"></label>
        <label>CPU (%) <input type="number" [(ngModel)]="sample.cpuUtilization"></label>
        <label>State
          <select [(ngModel)]="sample.resourceState">
            <option value="running">running</option>
            <option value="unattached">unattached</option>
            <option value="obsolete">obsolete</option>
            <option value="deallocated">deallocated</option>
            <option value="unassociated">unassociated</option>
          </select>
        </label>
        <label>Team <input [(ngModel)]="sample.teamTag" placeholder="ai-labs"></label>
        <button class="export-button" (click)="analyzeSample()" [disabled]="analyzing()">
          {{ analyzing() ? 'Analyzing…' : 'Analyze resource' }}
        </button>
      </div>
    </section>

    <footer class="page-footer">
      <span>analytics-service (:8083) · Connected via API Gateway (:8090)</span>
      <span><span class="footer-live"></span>Last updated {{ lastUpdated() | date:'shortTime' }}</span>
      <a href="http://localhost:8083/api/analytics/swagger-ui.html" target="_blank" rel="noreferrer">OpenAPI / Swagger <span>↗</span></a>
    </footer>
  `
})
export class AnalyticsPanelComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  readonly apiBase = '/api/analytics';
  readonly teamOptions = ['ai-labs', 'platform-ops', 'finops-core', 'data-engineering'];

  readonly summary = signal<AnalyticsSummary | null>(null);
  readonly anomalies = signal<AnomalyItem[]>([]);
  readonly recommendations = signal<RecommendationItem[]>([]);
  readonly teamWaste = signal<TeamWasteScore[]>([]);
  readonly forecasts = signal<CostForecastItem[]>([]);
  readonly evaluation = signal<ModelEvaluationReport | null>(null);

  readonly loading = signal(false);
  readonly autoRefresh = signal(true);
  readonly runningForecast = signal(false);
  readonly analyzing = signal(false);
  readonly error = signal('');
  readonly toast = signal('');
  readonly lastUpdated = signal(new Date());

  readonly severityFilter = signal('');
  readonly anomalyPage = signal(1);
  readonly anomalyPageSize = signal(10);
  readonly pageSizeOptions = [5, 10, 20, 50, 100];
  readonly orphansOnly = signal(false);
  readonly recPage = signal(1);
  readonly recPageSize = signal(10);
  readonly forecastTeam = signal('ai-labs');
  readonly selectedForecastIndex = signal(0);

  sample = {
    externalResourceId: 'i-demo-gpu-01',
    provider: 'AWS',
    resourceType: 'GPU_INSTANCE',
    billingAmount: 3450,
    cpuUtilization: 3.2,
    memoryUtilization: 8.0,
    resourceState: 'running',
    teamTag: 'ai-labs',
    environmentTag: 'prod'
  };

  ngOnInit(): void {
    this.loadAll();
    timer(5000, 5000).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (this.autoRefresh() && !this.loading() && !this.analyzing() && !this.runningForecast()) {
        this.loadAll();
      }
    });
  }

  loadAll(): void {
    this.loading.set(true);
    this.error.set('');
    forkJoin({
      summary: this.http.get<AnalyticsSummary>(`${this.apiBase}/summary`),
      anomalies: this.http.get<AnomalyItem[]>(`${this.apiBase}/anomalies`),
      recommendations: this.http.get<RecommendationItem[]>(`${this.apiBase}/recommendations`),
      teamWaste: this.http.get<TeamWasteScore[]>(`${this.apiBase}/waste-scores/teams`),
      forecasts: this.http.get<CostForecastItem[]>(`${this.apiBase}/forecasts`),
      evaluation: this.http.get<ModelEvaluationReport>(`${this.apiBase}/metrics/models`).pipe(catchError(() => of(null)))
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: data => {
        this.summary.set(data.summary);
        this.anomalies.set(data.anomalies);
        this.recommendations.set(data.recommendations);
        this.teamWaste.set(data.teamWaste);
        this.forecasts.set(data.forecasts);
        if (this.selectedForecastIndex() >= data.forecasts.length) {
          this.selectedForecastIndex.set(0);
        }
        this.evaluation.set(data.evaluation);
        this.lastUpdated.set(new Date());
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.error.set(this.describeError(err));
        this.loading.set(false);
      }
    });
  }

  runForecast(): void {
    const team = this.forecastTeam();
    this.runningForecast.set(true);
    this.toast.set('');
    this.http.post<CostForecastItem>(`${this.apiBase}/forecast/${encodeURIComponent(team)}`, {})
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: fc => {
          this.toast.set(`24h GBM-LSTM forecast generated for ${fc.team}: ${this.money(fc.predictedCost)} (MAPE ${fc.mapePercent}%).`);
          this.runningForecast.set(false);
          this.loadAll();
        },
        error: (err: unknown) => {
          this.error.set(this.describeError(err));
          this.runningForecast.set(false);
        }
      });
  }

  applyPreset(kind: 'gpu' | 'spike' | 'disk' | 'snap' | 'healthy'): void {
    const presets = {
      gpu: { externalResourceId: 'demo-idle-gpu', provider: 'AWS', resourceType: 'GPU_INSTANCE', billingAmount: 3850, cpuUtilization: 2.5, memoryUtilization: 6.0, resourceState: 'running', teamTag: 'ai-labs', environmentTag: 'prod' },
      spike: { externalResourceId: 'demo-spike-db', provider: 'AZURE', resourceType: 'DATABASE', billingAmount: 1290, cpuUtilization: 68.0, memoryUtilization: 72.0, resourceState: 'running', teamTag: 'finops-core', environmentTag: 'prod' },
      disk: { externalResourceId: 'demo-orphan-vol', provider: 'AWS', resourceType: 'STORAGE_DISK', billingAmount: 240, cpuUtilization: 0, memoryUtilization: 0, resourceState: 'unattached', teamTag: 'data-engineering', environmentTag: 'dev' },
      snap: { externalResourceId: 'demo-old-snap', provider: 'AWS', resourceType: 'SNAPSHOT', billingAmount: 115, cpuUtilization: 0, memoryUtilization: 0, resourceState: 'obsolete', teamTag: 'data-engineering', environmentTag: 'dev' },
      healthy: { externalResourceId: 'demo-healthy-vm', provider: 'AWS', resourceType: 'COMPUTE_VM', billingAmount: 175, cpuUtilization: 61.0, memoryUtilization: 64.0, resourceState: 'running', teamTag: 'platform-ops', environmentTag: 'prod' }
    };
    this.sample = { ...presets[kind] };
  }

  analyzeSample(): void {
    this.analyzing.set(true);
    this.toast.set('');
    const attached = this.sample.resourceState !== 'unattached'
      && this.sample.resourceState !== 'obsolete'
      && this.sample.resourceState !== 'unassociated';
    const payload = { ...this.sample, attached };
    this.http.post<{ anomalyDetected: boolean; anomaly?: AnomalyItem; wasteScore?: { overallWasteScore: number } }>(
      `${this.apiBase}/analyze`,
      payload
    ).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: res => {
        const msg = res.anomalyDetected && res.anomaly
          ? `Anomaly detected on ${payload.externalResourceId}: ${res.anomaly.anomalyType} (${res.anomaly.severity}, score ${res.anomaly.anomalyScore}).`
          : `${payload.externalResourceId} looks healthy (waste score ${res.wasteScore?.overallWasteScore ?? 0}/100).`;
        this.toast.set(msg);
        this.analyzing.set(false);
        this.loadAll();
      },
      error: (err: unknown) => {
        this.error.set(this.describeError(err));
        this.analyzing.set(false);
      }
    });
  }

  setSeverityFilter(value: string): void {
    this.severityFilter.set(value);
    this.anomalyPage.set(1);
  }

  setAnomalyPageSize(size: number): void {
    this.anomalyPageSize.set(size);
    this.anomalyPage.set(1);
  }

  filteredAnomalies(): AnomalyItem[] {
    const sev = this.severityFilter();
    return sev ? this.anomalies().filter(a => a.severity.toUpperCase() === sev) : this.anomalies();
  }

  anomalyTotalPages(): number {
    const total = this.filteredAnomalies().length;
    return Math.max(1, Math.ceil(total / this.anomalyPageSize()));
  }

  paginatedAnomalies(): AnomalyItem[] {
    const all = this.filteredAnomalies();
    const totalPages = Math.max(1, Math.ceil(all.length / this.anomalyPageSize()));
    const page = Math.min(Math.max(1, this.anomalyPage()), totalPages);
    const start = (page - 1) * this.anomalyPageSize();
    return all.slice(start, start + this.anomalyPageSize());
  }

  anomalyStartIndex(): number {
    const all = this.filteredAnomalies().length;
    if (all === 0) return 0;
    const page = Math.min(this.anomalyPage(), this.anomalyTotalPages());
    return (page - 1) * this.anomalyPageSize() + 1;
  }

  anomalyEndIndex(): number {
    const all = this.filteredAnomalies().length;
    if (all === 0) return 0;
    const page = Math.min(this.anomalyPage(), this.anomalyTotalPages());
    return Math.min(all, page * this.anomalyPageSize());
  }

  goToAnomalyPage(page: number): void {
    const clamped = Math.min(Math.max(1, page), this.anomalyTotalPages());
    this.anomalyPage.set(clamped);
  }

  anomalyPageNumbers(): number[] {
    const total = this.anomalyTotalPages();
    const current = Math.min(this.anomalyPage(), total);
    if (total <= 7) {
      return Array.from({ length: total }, (_, i) => i + 1);
    }
    const pages: number[] = [1];
    const start = Math.max(2, current - 1);
    const end = Math.min(total - 1, current + 1);
    if (start > 2) pages.push(-1);
    for (let p = start; p <= end; p++) pages.push(p);
    if (end < total - 1) pages.push(-1);
    pages.push(total);
    return pages;
  }

  toggleOrphansOnly(): void {
    this.orphansOnly.set(!this.orphansOnly());
    this.recPage.set(1);
  }

  setRecPageSize(size: number): void {
    this.recPageSize.set(size);
    this.recPage.set(1);
  }

  filteredRecommendations(): RecommendationItem[] {
    return this.orphansOnly()
      ? this.recommendations().filter(r => r.orphanResource)
      : this.recommendations();
  }

  recTotalPages(): number {
    const total = this.filteredRecommendations().length;
    return Math.max(1, Math.ceil(total / this.recPageSize()));
  }

  paginatedRecommendations(): RecommendationItem[] {
    const all = this.filteredRecommendations();
    const totalPages = Math.max(1, Math.ceil(all.length / this.recPageSize()));
    const page = Math.min(Math.max(1, this.recPage()), totalPages);
    const start = (page - 1) * this.recPageSize();
    return all.slice(start, start + this.recPageSize());
  }

  recStartIndex(): number {
    const all = this.filteredRecommendations().length;
    if (all === 0) return 0;
    const page = Math.min(this.recPage(), this.recTotalPages());
    return (page - 1) * this.recPageSize() + 1;
  }

  recEndIndex(): number {
    const all = this.filteredRecommendations().length;
    if (all === 0) return 0;
    const page = Math.min(this.recPage(), this.recTotalPages());
    return Math.min(all, page * this.recPageSize());
  }

  goToRecPage(page: number): void {
    const clamped = Math.min(Math.max(1, page), this.recTotalPages());
    this.recPage.set(clamped);
  }

  recPageNumbers(): number[] {
    const total = this.recTotalPages();
    const current = Math.min(this.recPage(), total);
    if (total <= 7) {
      return Array.from({ length: total }, (_, i) => i + 1);
    }
    const pages: number[] = [1];
    const start = Math.max(2, current - 1);
    const end = Math.min(total - 1, current + 1);
    if (start > 2) pages.push(-1);
    for (let p = start; p <= end; p++) pages.push(p);
    if (end < total - 1) pages.push(-1);
    pages.push(total);
    return pages;
  }

  activeForecast(): CostForecastItem | null {
    const list = this.forecasts();
    if (!list.length) return null;
    return list[this.selectedForecastIndex()] ?? list[0];
  }

  hourlyPoints(): HourlyPoint[] {
    const fc = this.activeForecast();
    if (!fc?.hourlyBreakdownJson) return [];
    try {
      return JSON.parse(fc.hourlyBreakdownJson) as HourlyPoint[];
    } catch {
      return [];
    }
  }

  hourlyMax(): number {
    const pts = this.hourlyPoints();
    const max = Math.max(10, ...pts.map(p => p.upper));
    return Math.ceil(max / 10) * 10;
  }

  hourlyLinePath(): string {
    const pts = this.hourlyPoints();
    if (pts.length < 2) return '';
    const max = this.hourlyMax();
    return pts.map((p, i) => {
      const x = (i / (pts.length - 1)) * 680;
      const y = 140 - (p.predicted / max) * 124;
      return `${i === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)}`;
    }).join(' ');
  }

  hourlyBandPath(): string {
    const pts = this.hourlyPoints();
    if (pts.length < 2) return '';
    const max = this.hourlyMax();
    const top = pts.map((p, i) => {
      const x = (i / (pts.length - 1)) * 680;
      const y = 140 - (p.upper / max) * 124;
      return `${i === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)}`;
    });
    const bottom = [...pts].reverse().map((p, revIdx) => {
      const i = pts.length - 1 - revIdx;
      const x = (i / (pts.length - 1)) * 680;
      const y = 140 - (p.lower / max) * 124;
      return `L ${x.toFixed(1)} ${y.toFixed(1)}`;
    });
    return `${top.join(' ')} ${bottom.join(' ')} Z`;
  }

  money(value: number | null | undefined): string {
    return new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD', maximumFractionDigits: 0 }).format(value ?? 0);
  }

  private describeError(err: unknown): string {
    if (err instanceof HttpErrorResponse) {
      if (err.status === 0) return 'Cannot reach API Gateway (:8090). Start Eureka, analytics-service (:8083), and api-gateway (:8090).';
      return `HTTP ${err.status}: ${err.message}`;
    }
    return err instanceof Error ? err.message : 'Analytics service unavailable.';
  }
}
