import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, of } from 'rxjs';

interface AgentDecisionSession {
  id: number;
  correlationId: string;
  resourceId: string;
  provider: string;
  team: string;
  environment: string;
  proposedAction: string;
  executionMode: 'SUPERVISED' | 'AUTONOMOUS' | 'SIMULATION';
  status: string;
  actualCost?: number;
  estimatedMonthlySavings?: number;
  blastRadiusScore?: number;
  dependencyCount?: number;
  costSituationSummary?: string;
  analysisReasoning?: string;
  committeeConsensus?: string;
  votesFor?: number;
  votesAgainst?: number;
  discussionSummary?: string;
  approvalToken?: string;
  approvedBy?: string;
  snapshotBackupId?: string;
  simulationImpactSummary?: string;
  createdAt?: string;
  updatedAt?: string;
}

interface CommitteeDiscussionMessage {
  id: number;
  correlationId: string;
  roundNumber: number;
  speakerAgent: string;
  speakerTitle: string;
  stance: 'APPROVE' | 'APPROVE_WITH_CONDITIONS' | 'CONCERN' | 'REJECT' | 'ABSTAIN';
  argument: string;
  proposedCondition?: string;
  confidenceScore?: number;
  timestamp: string;
}

interface ImmutableAuditLog {
  id: number;
  correlationId: string;
  actorAgent: string;
  eventType: string;
  action: string;
  previousHash: string;
  entryHash: string;
  payloadSummary: string;
  timestamp: string;
}

interface FinOpsPolicy {
  id: number;
  policyName: string;
  yamlRule: string;
  scopeTeam?: string;
  scopeEnvironment?: string;
  maxBlastRadius?: number;
  requireHumanApproval?: boolean;
  autoSnapshotEnabled?: boolean;
  active?: boolean;
}

interface CommitteeSessionResponse {
  session: AgentDecisionSession;
  discussion: CommitteeDiscussionMessage[];
  auditTrail: ImmutableAuditLog[];
}

@Component({
  selector: 'app-agent-panel',
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .agent-form-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(175px, 1fr));
      gap: 12px;
      margin-top: 14px;
    }
    .agent-field {
      display: flex;
      flex-direction: column;
      gap: 5px;
      font-size: 12px;
      font-weight: 600;
      color: var(--text-secondary);
    }
    .agent-field input, .agent-field select, .agent-field textarea {
      padding: 8px 10px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--border);
      background: var(--surface-subtle);
      color: var(--text-primary);
      font-size: 13px;
      font-weight: 500;
    }
    .agent-split {
      display: grid;
      grid-template-columns: minmax(300px, 1fr) minmax(380px, 1.45fr);
      gap: 18px;
      margin-bottom: 18px;
    }
    @media (max-width: 980px) {
      .agent-split { grid-template-columns: 1fr; }
    }
    .session-card {
      border: 1px solid var(--border);
      border-radius: var(--radius-md);
      padding: 12px 14px;
      background: var(--surface-subtle);
      cursor: pointer;
      transition: border-color 140ms ease, background 140ms ease;
    }
    .session-card:hover { border-color: var(--emerald-border); background: var(--surface); }
    .session-card.selected {
      border-color: var(--emerald);
      background: var(--emerald-soft);
    }
    .session-list {
      display: flex;
      flex-direction: column;
      gap: 10px;
      max-height: 520px;
      overflow-y: auto;
    }
    .session-top {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 8px;
      margin-bottom: 4px;
    }
    .session-meta {
      display: flex;
      flex-wrap: wrap;
      gap: 10px;
      font-size: 12px;
      color: var(--text-secondary);
      margin-top: 6px;
    }
    .status-chip {
      display: inline-flex;
      align-items: center;
      padding: 2px 9px;
      border-radius: 999px;
      font-size: 11px;
      font-weight: 700;
    }
    .status-awaiting { background: var(--amber-soft); color: var(--amber-text); }
    .status-executed { background: var(--emerald-soft); color: var(--emerald-dark); }
    .status-rejected { background: var(--coral-soft); color: var(--coral-text); }
    .status-sim { background: var(--indigo-soft); color: var(--indigo); }
    .debate-thread {
      display: flex;
      flex-direction: column;
      gap: 10px;
      margin: 14px 0;
    }
    .debate-card {
      border: 1px solid var(--border);
      border-left: 4px solid var(--emerald);
      border-radius: var(--radius-sm);
      padding: 12px 14px;
      background: var(--surface-subtle);
    }
    .debate-card.stance-cond { border-left-color: var(--amber); }
    .debate-card.stance-reject { border-left-color: var(--coral); }
    .debate-card.speaker-policy { border-left-color: var(--indigo); }
    .debate-head {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 8px;
      margin-bottom: 6px;
    }
    .debate-speaker { font-weight: 700; font-size: 13px; color: var(--text-primary); }
    .debate-role { font-size: 12px; color: var(--text-muted); margin-left: 6px; font-weight: 500; }
    .debate-arg { font-size: 13px; color: var(--text-secondary); line-height: 1.5; }
    .debate-cond { margin-top: 6px; font-size: 12px; color: var(--text-muted); }
    .hitl-bar {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      align-items: center;
      padding: 12px;
      border-radius: var(--radius-sm);
      background: var(--surface-subtle);
      border: 1px solid var(--border);
      margin-top: 10px;
    }
    .hitl-bar input, .hitl-bar select {
      padding: 7px 10px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--border);
      background: var(--surface);
      font-size: 13px;
    }
    .btn-approve {
      background: var(--emerald);
      color: #fff;
      border: none;
      border-radius: var(--radius-sm);
      padding: 8px 14px;
      font-weight: 600;
    }
    .btn-approve:hover { background: var(--emerald-dark); }
    .btn-reject {
      background: var(--coral-soft);
      color: var(--coral-text);
      border: 1px solid #f4b8ad;
      border-radius: var(--radius-sm);
      padding: 8px 14px;
      font-weight: 600;
    }
    .btn-reject:hover { background: var(--coral); color: #fff; }
    .hash-code {
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 11px;
      background: var(--surface-subtle);
      padding: 2px 6px;
      border-radius: 5px;
      border: 1px solid var(--border);
    }
    .toast-ok {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding: 10px 14px;
      margin-bottom: 14px;
      border-radius: var(--radius-sm);
      background: var(--emerald-soft);
      border: 1px solid var(--emerald-border);
      color: var(--emerald-dark);
      font-weight: 500;
    }
    .toast-ok button { background: transparent; border: none; color: inherit; font-weight: 700; }
  `],
  template: `
    <div class="page-heading">
      <div>
        <div class="eyebrow"><span class="eyebrow-star">✦</span> EF-AGC · YASSINE JANANE · AGENTIC FINOPS COMMITTEE</div>
        <h1>Agentic FinOps <span>Committee.</span></h1>
        <p class="page-subtitle">Multi-agent cost deliberation (Telemetry → Analysis → Policy → Execution), constitutional consensus &amp; SHA-256 audit log.</p>
      </div>
      <div class="heading-actions">
        <button class="refresh-button" (click)="loadAll()" [disabled]="loading()">
          <svg viewBox="0 0 20 20" fill="none"><path d="M16.5 8A6.7 6.7 0 0 0 4.7 5.5L3 7m0 0V3.5M3 7h3.5M3.5 12a6.7 6.7 0 0 0 11.8 2.5L17 13m0 0v3.5M17 13h-3.5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/></svg>
          Refresh
        </button>
        <button class="export-button" (click)="conveneDemo()" [disabled]="submitting()">
          {{ submitting() ? 'Deliberating…' : 'Run Demo Committee' }}
        </button>
      </div>
    </div>

    @if (error()) {
      <div class="error-banner">
        <span>Unable to reach agent-orchestrator.</span>
        <span>{{ error() }}</span>
        <button (click)="loadAll()">Try again</button>
      </div>
    }
    @if (toast()) {
      <div class="toast-ok">
        <span>{{ toast() }}</span>
        <button (click)="toast.set('')">Dismiss</button>
      </div>
    }

    <!-- KPI Cards -->
    <section class="kpi-grid kpi-grid-4" aria-label="Committee overview">
      <article class="kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">COMMITTEE SESSIONS</span>
          <span class="kpi-icon spend-icon">⚖</span>
        </div>
        <div class="kpi-number">{{ sessions().length }}</div>
        <div class="kpi-foot">
          <span class="status-chip status-awaiting">{{ awaitingCount() }} awaiting HITL</span>
          <span class="kpi-note">{{ executedCount() }} executed</span>
        </div>
      </article>

      <article class="kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">IDENTIFIED SAVINGS</span>
          <span class="kpi-icon budget-icon">$</span>
        </div>
        <div class="kpi-number">{{ totalPotentialSavings() | number:'1.0-0' }}<span class="kpi-suffix"> USD/mo</span></div>
        <div class="kpi-foot">
          <span class="trend-chip">4-round debate</span>
          <span class="kpi-note">across all proposals</span>
        </div>
      </article>

      <article class="kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">YAML GUARDRAILS</span>
          <span class="kpi-icon compliance-icon">✓</span>
        </div>
        <div class="kpi-number">{{ policies().length }}</div>
        <div class="kpi-foot">
          <span class="status-text">Constitutional policies</span>
          <span class="kpi-note">active rules</span>
        </div>
      </article>

      <article class="kpi-card">
        <div class="kpi-top">
          <span class="kpi-label">IMMUTABLE AUDIT LOGS</span>
          <span class="kpi-icon ana-icon-red">#</span>
        </div>
        <div class="kpi-number">{{ auditLogs().length }}</div>
        <div class="kpi-foot">
          <span class="status-chip status-executed">SHA-256 chained</span>
          <span class="kpi-note">tamper-evident</span>
        </div>
      </article>
    </section>

    <!-- Convene New Committee Session -->
    <section class="panel" style="margin-bottom: 18px;">
      <div class="panel-header">
        <div>
          <div class="section-kicker">EF-AGC-01..05 · CONVENE COMMITTEE</div>
          <h2>Submit a cost situation for agent deliberation</h2>
        </div>
        <button class="export-button" (click)="conveneCustom()" [disabled]="submitting() || !form.resourceId || !form.recommendedAction">
          {{ submitting() ? 'Deliberating…' : 'Convene Committee' }}
        </button>
      </div>
      <div class="agent-form-grid">
        <label class="agent-field">Resource ID
          <input [(ngModel)]="form.resourceId" placeholder="i-0gpu9918aa3300112" />
        </label>
        <label class="agent-field">Provider
          <select [(ngModel)]="form.provider">
            <option value="AWS">AWS</option>
            <option value="AZURE">AZURE</option>
          </select>
        </label>
        <label class="agent-field">Resource Type
          <select [(ngModel)]="form.resourceType">
            <option value="GPU_INSTANCE">GPU_INSTANCE</option>
            <option value="COMPUTE_VM">COMPUTE_VM</option>
            <option value="STORAGE_DISK">STORAGE_DISK</option>
            <option value="DATABASE">DATABASE</option>
          </select>
        </label>
        <label class="agent-field">Team
          <input [(ngModel)]="form.team" placeholder="ai-labs" />
        </label>
        <label class="agent-field">Environment
          <select [(ngModel)]="form.environment">
            <option value="staging">staging</option>
            <option value="dev">dev</option>
            <option value="prod">prod</option>
          </select>
        </label>
        <label class="agent-field">Monthly Cost ($)
          <input type="number" [(ngModel)]="form.actualCost" min="0" />
        </label>
        <label class="agent-field">Estimated Savings ($)
          <input type="number" [(ngModel)]="form.estimatedMonthlySavings" min="0" />
        </label>
        <label class="agent-field">Recommended Action
          <select [(ngModel)]="form.recommendedAction">
            <option value="DOWNSIZE_GPU_INSTANCE">DOWNSIZE_GPU_INSTANCE</option>
            <option value="DOWNSIZE">DOWNSIZE</option>
            <option value="STOP_IDLE_VM">STOP_IDLE_VM</option>
            <option value="TERMINATE_ORPHAN">TERMINATE_ORPHAN</option>
            <option value="TERMINATE_DATABASE">TERMINATE_DATABASE</option>
          </select>
        </label>
        <label class="agent-field">Execution Mode
          <select [(ngModel)]="form.executionMode">
            <option value="SUPERVISED">SUPERVISED (HITL)</option>
            <option value="AUTONOMOUS">AUTONOMOUS (Low risk)</option>
            <option value="SIMULATION">SIMULATION (Dry-run)</option>
          </select>
        </label>
      </div>
    </section>

    <!-- Sessions + Live Discussion Transcript -->
    <section class="agent-split">
      <article class="panel">
        <div class="panel-header">
          <div>
            <div class="section-kicker">DECISION SESSIONS</div>
            <h2>Committee docket ({{ sessions().length }})</h2>
          </div>
        </div>
        @if (sessions().length === 0) {
          <div class="empty-chart">No committee sessions yet. Click "Run Demo Committee" or convene a session above.</div>
        } @else {
          <div class="session-list">
            @for (s of sessions(); track s.correlationId) {
              <div class="session-card" [class.selected]="selectedSession()?.session?.correlationId === s.correlationId" (click)="selectSession(s.correlationId)">
                <div class="session-top">
                  <strong>{{ s.proposedAction }}</strong>
                  <span class="status-chip" [class]="statusChipClass(s.status)">{{ s.status }}</span>
                </div>
                <div style="font-size: 13px; color: var(--text-secondary);">
                  <code>{{ s.resourceId }}</code> · {{ s.provider }} · {{ s.team }} ({{ s.environment }})
                </div>
                <div class="session-meta">
                  <span>Savings: <strong>\${{ s.estimatedMonthlySavings ?? 0 | number:'1.0-0' }}/mo</strong></span>
                  <span>Blast: <strong>{{ s.blastRadiusScore ?? 0 | number:'1.0-1' }}/100</strong></span>
                  <span>Votes: <strong>{{ s.votesFor ?? 0 }}✓ / {{ s.votesAgainst ?? 0 }}✕</strong></span>
                </div>
              </div>
            }
          </div>
        }
      </article>

      <article class="panel">
        <div class="panel-header">
          <div>
            <div class="section-kicker">DELIBERATION TRANSCRIPT · EF-AGC-04</div>
            <h2>{{ selectedSession() ? selectedSession()!.session.proposedAction : 'Select a session' }}</h2>
          </div>
          @if (selectedSession(); as detail) {
            <span class="status-chip" [class]="statusChipClass(detail.session.status)">
              {{ detail.session.committeeConsensus || detail.session.status }}
            </span>
          }
        </div>

        @if (selectedSession(); as detail) {
          <p style="font-size: 13px; color: var(--text-secondary); margin-bottom: 10px;">
            {{ detail.session.discussionSummary || detail.session.analysisReasoning }}
          </p>
          @if (detail.session.snapshotBackupId) {
            <div style="font-size: 12px; margin-bottom: 8px;">
              Backup snapshot: <span class="hash-code">{{ detail.session.snapshotBackupId }}</span>
              @if (detail.session.approvedBy) {
                · Approved by <strong>{{ detail.session.approvedBy }}</strong>
              }
            </div>
          }
          @if (detail.session.simulationImpactSummary) {
            <div style="font-size: 12px; margin-bottom: 8px; color: var(--indigo);">
              {{ detail.session.simulationImpactSummary }}
            </div>
          }

          <div class="debate-thread">
            @for (msg of detail.discussion; track msg.id) {
              <div class="debate-card"
                [class.stance-cond]="msg.stance === 'APPROVE_WITH_CONDITIONS' || msg.stance === 'CONCERN'"
                [class.stance-reject]="msg.stance === 'REJECT'"
                [class.speaker-policy]="msg.speakerAgent === 'POLICY_GOVERNANCE_AGENT'">
                <div class="debate-head">
                  <div>
                    <span class="debate-speaker">Round {{ msg.roundNumber }} · {{ msg.speakerAgent }}</span>
                    <span class="debate-role">{{ msg.speakerTitle }}</span>
                  </div>
                  <span class="status-chip" [class]="voteChipClass(msg.stance)">{{ msg.stance }}</span>
                </div>
                <div class="debate-arg">{{ msg.argument }}</div>
                @if (msg.proposedCondition) {
                  <div class="debate-cond">Condition: {{ msg.proposedCondition }}</div>
                }
              </div>
            }
          </div>

          <!-- Add Discussion Comment -->
          <div class="hitl-bar">
            <input style="width: 135px;" [(ngModel)]="commentAuthor" placeholder="Author" />
            <select [(ngModel)]="commentStance">
              <option value="APPROVE">APPROVE</option>
              <option value="APPROVE_WITH_CONDITIONS">APPROVE_WITH_CONDITIONS</option>
              <option value="CONCERN">CONCERN</option>
              <option value="REJECT">REJECT</option>
            </select>
            <input style="flex: 1; min-width: 180px;" [(ngModel)]="commentText" placeholder="Add comment to committee discussion..." />
            <button class="refresh-button" (click)="postComment(detail.session.correlationId)" [disabled]="submitting() || !commentText.trim()">
              Post Comment
            </button>
          </div>

          <!-- HITL Approval / Rejection -->
          @if (detail.session.status === 'AWAITING_HUMAN_APPROVAL') {
            <div class="hitl-bar">
              <input style="width: 185px;" [(ngModel)]="approverEmail" placeholder="approver@cloudoptima.io" />
              <input style="flex: 1; min-width: 160px;" [(ngModel)]="decisionComment" placeholder="Approval / rejection note" />
              <button class="btn-approve" (click)="decideSession(detail.session.correlationId, 'approve')" [disabled]="submitting()">
                Approve &amp; Execute
              </button>
              <button class="btn-reject" (click)="decideSession(detail.session.correlationId, 'reject')" [disabled]="submitting()">
                Reject
              </button>
            </div>
          }
        } @else {
          <div class="empty-chart">Select a committee session on the left (or click "Run Demo Committee") to view the multi-agent discussion.</div>
        }
      </article>
    </section>

    <!-- Policies & Immutable Audit Trail -->
    <section class="bottom-grid">
      <article class="panel">
        <div class="panel-header">
          <div>
            <div class="section-kicker">EF-AGC-06 · YAML GUARDRAILS</div>
            <h2>Constitutional policies ({{ policies().length }})</h2>
          </div>
        </div>
        <div class="table-scroll">
          <table>
            <thead>
              <tr><th>POLICY</th><th>SCOPE</th><th>MAX BLAST</th><th>YAML RULE</th><th>ACTION</th></tr>
            </thead>
            <tbody>
              @for (p of policies(); track p.id) {
                <tr>
                  <td><strong>{{ p.policyName }}</strong></td>
                  <td>{{ p.scopeTeam || '*' }} / {{ p.scopeEnvironment || '*' }}</td>
                  <td>{{ p.maxBlastRadius ?? 75 }}%</td>
                  <td><code class="hash-code">{{ p.yamlRule }}</code></td>
                  <td><button class="btn-reject" style="padding: 4px 8px; font-size: 11px;" (click)="deletePolicy(p.id)">Delete</button></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </article>

      <article class="panel">
        <div class="panel-header">
          <div>
            <div class="section-kicker">EF-AGC-08 · APPEND-ONLY</div>
            <h2>Immutable SHA-256 audit log ({{ auditLogs().length }})</h2>
          </div>
        </div>
        <div class="table-scroll">
          <table>
            <thead>
              <tr><th>ACTOR</th><th>EVENT</th><th>ACTION</th><th>HASH CHAIN</th><th>TIME</th></tr>
            </thead>
            <tbody>
              @for (log of auditLogs().slice().reverse().slice(0, 8); track log.id) {
                <tr>
                  <td><strong>{{ log.actorAgent }}</strong></td>
                  <td>{{ log.eventType }}</td>
                  <td>{{ log.action }}</td>
                  <td><span class="hash-code" [title]="log.entryHash">{{ log.entryHash.slice(0, 12) }}…</span></td>
                  <td>{{ log.timestamp | date:'shortTime' }}</td>
                </tr>
              }
              @if (auditLogs().length === 0) {
                <tr><td colspan="5" class="empty-table">No audit entries yet.</td></tr>
              }
            </tbody>
          </table>
        </div>
      </article>
    </section>
  `,
})
export class AgentPanelComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly apiBase = '/api/agent';

  readonly sessions = signal<AgentDecisionSession[]>([]);
  readonly selectedSession = signal<CommitteeSessionResponse | null>(null);
  readonly policies = signal<FinOpsPolicy[]>([]);
  readonly auditLogs = signal<ImmutableAuditLog[]>([]);
  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly error = signal('');
  readonly toast = signal('');

  readonly awaitingCount = computed(
    () => this.sessions().filter((s) => s.status === 'AWAITING_HUMAN_APPROVAL').length
  );
  readonly executedCount = computed(
    () => this.sessions().filter((s) => s.status === 'EXECUTED').length
  );
  readonly totalPotentialSavings = computed(
    () => this.sessions().reduce((sum, s) => sum + (s.estimatedMonthlySavings ?? 0), 0)
  );

  form = {
    resourceId: 'i-0gpu9918aa3300112',
    provider: 'AWS',
    resourceType: 'GPU_INSTANCE',
    team: 'ai-labs',
    environment: 'staging',
    actualCost: 3890,
    estimatedMonthlySavings: 1945,
    recommendedAction: 'DOWNSIZE_GPU_INSTANCE',
    executionMode: 'SUPERVISED',
  };

  commentAuthor = 'sre.lead';
  commentStance: 'APPROVE' | 'APPROVE_WITH_CONDITIONS' | 'CONCERN' | 'REJECT' = 'APPROVE';
  commentText = '';
  approverEmail = 'yassine.janane@cloudoptima.io';
  decisionComment = 'Approved after committee review';

  ngOnInit(): void {
    this.loadAll();
  }

  loadAll(): void {
    this.loading.set(true);
    this.error.set('');
    forkJoin({
      sessions: this.http.get<AgentDecisionSession[]>(`${this.apiBase}/sessions`).pipe(catchError(() => of([]))),
      policies: this.http.get<FinOpsPolicy[]>(`${this.apiBase}/policies`).pipe(catchError(() => of([]))),
      auditLogs: this.http.get<ImmutableAuditLog[]>(`${this.apiBase}/audit-logs`).pipe(catchError(() => of([]))),
    }).subscribe({
      next: (res) => {
        const sorted = [...res.sessions].sort((a, b) => (b.id ?? 0) - (a.id ?? 0));
        this.sessions.set(sorted);
        this.policies.set(res.policies);
        this.auditLogs.set(res.auditLogs);
        this.loading.set(false);
        const currentId = this.selectedSession()?.session.correlationId;
        if (currentId) {
          this.selectSession(currentId);
        } else if (sorted.length > 0) {
          this.selectSession(sorted[0].correlationId);
        }
      },
      error: (err) => {
        this.error.set(this.formatError(err));
        this.loading.set(false);
      },
    });
  }

  selectSession(correlationId: string): void {
    this.http.get<CommitteeSessionResponse>(`${this.apiBase}/committee/sessions/${correlationId}`).subscribe({
      next: (detail) => this.selectedSession.set(detail),
      error: (err) => this.error.set(this.formatError(err)),
    });
  }

  conveneDemo(): void {
    this.submitting.set(true);
    this.error.set('');
    this.http.post<CommitteeSessionResponse>(`${this.apiBase}/committee/demo`, {}).subscribe({
      next: (res) => {
        this.selectedSession.set(res);
        this.toast.set(`Committee convened (${res.discussion.length} rounds): ${res.session.committeeConsensus}`);
        this.submitting.set(false);
        this.loadAll();
      },
      error: (err) => {
        this.error.set(this.formatError(err));
        this.submitting.set(false);
      },
    });
  }

  conveneCustom(): void {
    this.submitting.set(true);
    this.error.set('');
    this.http.post<CommitteeSessionResponse>(`${this.apiBase}/committee/convene`, this.form).subscribe({
      next: (res) => {
        this.selectedSession.set(res);
        this.toast.set(`Committee reached verdict [${res.session.committeeConsensus}] for ${res.session.resourceId}`);
        this.submitting.set(false);
        this.loadAll();
      },
      error: (err) => {
        this.error.set(this.formatError(err));
        this.submitting.set(false);
      },
    });
  }

  postComment(correlationId: string): void {
    this.submitting.set(true);
    this.error.set('');
    this.http
      .post(`${this.apiBase}/committee/sessions/${correlationId}/comment`, {
        author: this.commentAuthor || 'finops.operator',
        roleTitle: 'FinOps Committee Participant',
        stance: this.commentStance,
        argument: this.commentText,
      })
      .subscribe({
        next: () => {
          this.commentText = '';
          this.toast.set('Comment added to committee deliberation.');
          this.submitting.set(false);
          this.selectSession(correlationId);
          this.loadAll();
        },
        error: (err) => {
          this.error.set(this.formatError(err));
          this.submitting.set(false);
        },
      });
  }

  decideSession(correlationId: string, action: 'approve' | 'reject'): void {
    this.submitting.set(true);
    this.error.set('');
    this.http
      .post<AgentDecisionSession>(`${this.apiBase}/sessions/${correlationId}/${action}`, {
        approver: this.approverEmail || 'finops.lead@cloudoptima.io',
        comment: this.decisionComment,
      })
      .subscribe({
        next: (updated) => {
          this.toast.set(`Session ${updated.status}${updated.snapshotBackupId ? ' · Snapshot ' + updated.snapshotBackupId : ''}`);
          this.submitting.set(false);
          this.selectSession(correlationId);
          this.loadAll();
        },
        error: (err) => {
          this.error.set(this.formatError(err));
          this.submitting.set(false);
        },
      });
  }

  deletePolicy(id: number): void {
    this.http.delete(`${this.apiBase}/policies/${id}`).subscribe({
      next: () => {
        this.toast.set(`Policy #${id} deleted.`);
        this.loadAll();
      },
      error: (err) => this.error.set(this.formatError(err)),
    });
  }

  statusChipClass(status: string): string {
    if (status === 'EXECUTED') return 'status-executed';
    if (status === 'SIMULATED_DRY_RUN') return 'status-sim';
    if (status?.includes('REJECTED')) return 'status-rejected';
    return 'status-awaiting';
  }

  voteChipClass(stance: string): string {
    if (stance === 'APPROVE') return 'status-executed';
    if (stance === 'REJECT') return 'status-rejected';
    return 'status-awaiting';
  }

  private formatError(err: unknown): string {
    if (err instanceof HttpErrorResponse) {
      return err.error?.message || err.message || `HTTP ${err.status}`;
    }
    return err instanceof Error ? err.message : 'Request failed';
  }
}
