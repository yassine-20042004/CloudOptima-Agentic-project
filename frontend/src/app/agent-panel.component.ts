import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  computed,
  CUSTOM_ELEMENTS_SCHEMA,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  OnInit,
  QueryList,
  signal,
  ViewChild,
  ViewChildren,
} from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, of } from 'rxjs';
import 'boopface';
import { loadSkins } from 'boopface';
import type BoopFace from 'boopface';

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

interface GeminiStatus {
  enabled: boolean;
  configured: boolean;
  active: boolean;
  model: string;
  maskedKey: string;
  availableModels: string[];
}

interface SpacePersona {
  round: number;
  name: string;
  role: string;
  skin: string;
  headShape: string;
  voiceLook: string;
  accent: string;
  glow: string;
  xPercent: number;
  yPercent: number;
  floatDelay: string;
  beamPath: string;
}

@Component({
  selector: 'app-agent-panel',
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe],
  schemas: [CUSTOM_ELEMENTS_SCHEMA],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    /* ===== Top Tabs & Gemini Pill ===== */
    .ag-subtabs {
      display: inline-flex;
      gap: 4px;
      padding: 4px;
      margin-bottom: 18px;
      border-radius: 12px;
      border: 1px solid var(--border);
      background: var(--surface);
    }
    .ag-subtab {
      border: 0;
      padding: 8px 16px;
      border-radius: 8px;
      background: transparent;
      color: var(--text-secondary);
      font-size: 13px;
      font-weight: 600;
      cursor: pointer;
      transition: all 0.2s ease;
    }
    .ag-subtab.active {
      background: var(--emerald);
      color: #ffffff;
      box-shadow: 0 2px 8px rgba(18, 167, 124, 0.24);
    }
    .gemini-pill {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 8px 14px;
      border-radius: 999px;
      border: 1px solid var(--border);
      background: var(--surface);
      color: var(--text-secondary);
      font-size: 12.5px;
      font-weight: 700;
      cursor: pointer;
    }
    .gemini-pill.gemini-active {
      border-color: var(--emerald-border);
      background: var(--emerald-soft);
      color: var(--emerald-dark);
    }
    .gemini-config-panel {
      margin-bottom: 18px;
      border: 1px solid var(--emerald-border);
      background: linear-gradient(160deg, #f5fbf8, #ffffff);
    }

    /* ===== OPEN-SPACE DARK CINEMA BOARD ===== */
    .space-board {
      position: relative;
      overflow: hidden;
      border-radius: 24px;
      margin-bottom: 20px;
      background:
        radial-gradient(ellipse 72% 54% at 50% 34%, rgba(20, 184, 138, 0.14) 0%, transparent 65%),
        radial-gradient(ellipse 50% 45% at 18% 72%, rgba(56, 189, 248, 0.11) 0%, transparent 65%),
        radial-gradient(ellipse 50% 45% at 82% 72%, rgba(167, 139, 250, 0.12) 0%, transparent 65%),
        linear-gradient(165deg, #0b1120 0%, #070b14 55%, #04070e 100%);
      border: 1px solid rgba(255, 255, 255, 0.08);
      box-shadow: 0 28px 64px rgba(4, 9, 20, 0.45);
      color: #f1f5f9;
    }

    /* Subtle starfield / space dot grid */
    .space-stars {
      position: absolute;
      inset: 0;
      pointer-events: none;
      opacity: 0.32;
      background-image:
        radial-gradient(rgba(255, 255, 255, 0.55) 1px, transparent 1px),
        radial-gradient(rgba(94, 234, 212, 0.4) 1px, transparent 1px);
      background-size: 64px 64px, 110px 110px;
      background-position: 0 0, 32px 24px;
    }

    /* Top HUD inside Dark Board */
    .board-hud {
      position: relative;
      z-index: 4;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      padding: 18px 24px;
      border-bottom: 1px solid rgba(255, 255, 255, 0.07);
      background: rgba(255, 255, 255, 0.02);
      backdrop-filter: blur(10px);
    }
    .hud-title {
      font-size: 16.5px;
      font-weight: 700;
      color: #ffffff;
      margin: 0;
      letter-spacing: -0.015em;
    }
    .hud-meta {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
      margin-top: 5px;
      font-size: 12px;
      color: #94a3b8;
    }
    .hud-tag {
      padding: 2px 10px;
      border-radius: 999px;
      font-size: 11.5px;
      font-weight: 600;
      background: rgba(255, 255, 255, 0.07);
      border: 1px solid rgba(255, 255, 255, 0.1);
      color: #e2e8f0;
    }
    .hud-tag.save {
      background: rgba(16, 185, 129, 0.16);
      border-color: rgba(52, 211, 153, 0.35);
      color: #6ee7b7;
    }
    .hud-controls {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
    }
    .dark-select {
      padding: 8px 12px;
      border-radius: 10px;
      border: 1px solid rgba(255, 255, 255, 0.14);
      background: rgba(15, 23, 42, 0.75);
      color: #f1f5f9;
      font-size: 12.5px;
      font-weight: 600;
      max-width: 230px;
    }
    .dark-btn {
      padding: 8px 13px;
      border-radius: 10px;
      border: 1px solid rgba(255, 255, 255, 0.14);
      background: rgba(255, 255, 255, 0.06);
      color: #e2e8f0;
      font-size: 12.5px;
      font-weight: 600;
      cursor: pointer;
      transition: all 0.2s ease;
    }
    .dark-btn:hover:not(:disabled) {
      background: rgba(255, 255, 255, 0.13);
      border-color: rgba(255, 255, 255, 0.28);
    }
    .dark-btn.glow-play {
      background: linear-gradient(135deg, #10b981, #0ea5e9);
      border-color: transparent;
      color: #ffffff;
      font-weight: 700;
      box-shadow: 0 6px 20px rgba(16, 185, 129, 0.35);
    }
    .dark-btn.glow-play:hover:not(:disabled) {
      transform: translateY(-1px);
      box-shadow: 0 10px 26px rgba(16, 185, 129, 0.45);
    }
    .dark-btn:disabled { opacity: 0.45; cursor: not-allowed; }

    /* ===== Open-Space Arena (Free-Floating BoopFaces, NO boxes!) ===== */
    .open-arena {
      position: relative;
      height: 410px;
      width: 100%;
      z-index: 2;
    }
    .arena-svg {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      pointer-events: none;
    }
    .beam-base {
      fill: none;
      stroke: rgba(255, 255, 255, 0.08);
      stroke-width: 1.6;
      stroke-dasharray: 4 7;
    }
    .beam-lit {
      fill: none;
      stroke-width: 2.8;
      stroke-linecap: round;
      stroke-dasharray: 12 10;
      animation: energyFlow 1.1s linear infinite;
    }
    @keyframes energyFlow {
      from { stroke-dashoffset: 44; }
      to { stroke-dashoffset: 0; }
    }

    /* Free-Floating Entity Base */
    .space-actor {
      position: absolute;
      transform: translate(-50%, -50%);
      display: flex;
      flex-direction: column;
      align-items: center;
      text-align: center;
      cursor: pointer;
      z-index: 3;
      transition: transform 0.55s cubic-bezier(0.22, 1, 0.36, 1),
                  opacity 0.45s ease,
                  filter 0.45s ease;
    }
    .space-actor:hover {
      z-index: 6;
    }
    .space-actor.dimmed {
      opacity: 0.55;
      transform: translate(-50%, -50%) scale(0.9);
      filter: saturate(0.75);
    }
    .space-actor.focused {
      opacity: 1;
      z-index: 8;
      transform: translate(-50%, -50%) scale(1.18) translateY(-10px);
    }

    .float-bob {
      position: relative;
      display: grid;
      place-items: center;
      animation: zeroGrav 5.2s ease-in-out infinite;
    }
    .space-actor.focused .float-bob {
      animation: zeroGravActive 2.6s ease-in-out infinite;
    }
    @keyframes zeroGrav {
      0%, 100% { transform: translateY(0px); }
      50% { transform: translateY(-9px); }
    }
    @keyframes zeroGravActive {
      0%, 100% { transform: translateY(-3px); }
      50% { transform: translateY(-13px); }
    }

    /* Soft Radial Aura behind each Floating Face */
    .actor-aura {
      position: absolute;
      width: 145px;
      height: 145px;
      border-radius: 50%;
      pointer-events: none;
      opacity: 0.22;
      filter: blur(22px);
      transition: opacity 0.45s ease, transform 0.45s ease;
    }
    .space-actor.focused .actor-aura {
      opacity: 0.65;
      transform: scale(1.25);
    }
    .gemini-actor .actor-aura {
      width: 210px;
      height: 210px;
      opacity: 0.35;
      background: radial-gradient(circle, #34d399 0%, #38bdf8 48%, transparent 72%);
      animation: auroraPulse 4s ease-in-out infinite;
    }
    .gemini-actor.thinking .actor-aura {
      opacity: 0.8;
      animation: auroraPulse 1.2s ease-in-out infinite;
    }
    @keyframes auroraPulse {
      0%, 100% { transform: scale(0.95); }
      50% { transform: scale(1.15); }
    }

    /* Subtle floor shadow ellipse underneath floating face */
    .hover-shadow {
      width: 68px;
      height: 12px;
      margin-top: 2px;
      border-radius: 50%;
      background: radial-gradient(ellipse, rgba(0, 0, 0, 0.7) 0%, transparent 72%);
      filter: blur(2px);
    }
    .gemini-actor .hover-shadow {
      width: 102px;
      height: 16px;
    }

    .actor-face {
      width: 102px;
      height: 102px;
      display: block;
      position: relative;
      z-index: 2;
    }
    .gemini-face {
      width: 144px;
      height: 144px;
      display: block;
      position: relative;
      z-index: 2;
    }

    /* Clean Floating Labels directly in Dark Space */
    .actor-label {
      margin-top: 4px;
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 3px;
    }
    .actor-name {
      font-size: 13.5px;
      font-weight: 800;
      color: #ffffff;
      letter-spacing: 0.01em;
      text-shadow: 0 2px 10px rgba(0, 0, 0, 0.8);
    }
    .actor-role {
      font-size: 11px;
      color: #94a3b8;
      font-weight: 500;
    }
    .actor-pill {
      margin-top: 2px;
      padding: 2px 9px;
      border-radius: 999px;
      font-size: 10.5px;
      font-weight: 700;
      backdrop-filter: blur(8px);
    }
    .pill-ok { background: rgba(16, 185, 129, 0.2); color: #6ee7b7; border: 1px solid rgba(52, 211, 153, 0.35); }
    .pill-warn { background: rgba(245, 158, 11, 0.2); color: #fde68a; border: 1px solid rgba(251, 191, 36, 0.35); }
    .pill-veto { background: rgba(239, 68, 68, 0.22); color: #fca5a5; border: 1px solid rgba(248, 113, 113, 0.4); }

    /* ===== Floating Frosted-Glass Dialogue Bar at Bottom of Dark Board ===== */
    .board-footer {
      position: relative;
      z-index: 4;
      padding: 0 22px 22px;
      display: flex;
      flex-direction: column;
      gap: 12px;
    }
    .glass-dialogue {
      padding: 18px 22px;
      border-radius: 16px;
      background: rgba(255, 255, 255, 0.055);
      border: 1px solid rgba(255, 255, 255, 0.11);
      backdrop-filter: blur(16px);
      animation: fadeSlide 0.38s cubic-bezier(0.22, 1, 0.36, 1);
    }
    @keyframes fadeSlide {
      from { opacity: 0; transform: translateY(10px); }
      to { opacity: 1; transform: translateY(0); }
    }
    .dialogue-top {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      margin-bottom: 8px;
    }
    .dialogue-speaker {
      display: flex;
      align-items: center;
      gap: 9px;
      font-size: 14px;
      font-weight: 800;
      color: #ffffff;
    }
    .speaker-dot {
      width: 9px;
      height: 9px;
      border-radius: 50%;
      box-shadow: 0 0 10px currentColor;
    }
    .dialogue-quote {
      font-size: 14.5px;
      line-height: 1.6;
      color: #e2e8f0;
      margin: 0;
    }
    .dialogue-sub {
      margin-top: 8px;
      font-size: 12px;
      color: #94a3b8;
      display: flex;
      flex-wrap: wrap;
      justify-content: space-between;
      gap: 8px;
    }

    /* Step Dots Navigation */
    .step-dots {
      display: flex;
      align-items: center;
      gap: 6px;
    }
    .step-dot-btn {
      padding: 4px 10px;
      border-radius: 999px;
      border: 1px solid rgba(255, 255, 255, 0.12);
      background: rgba(255, 255, 255, 0.04);
      color: #94a3b8;
      font-size: 11px;
      font-weight: 700;
      cursor: pointer;
      transition: all 0.2s ease;
    }
    .step-dot-btn:hover { color: #ffffff; border-color: rgba(255, 255, 255, 0.28); }
    .step-dot-btn.active {
      background: #10b981;
      border-color: #34d399;
      color: #031510;
    }

    /* Dark Glass Human Sign-Off Bar */
    .dark-hitl {
      padding: 14px 20px;
      border-radius: 14px;
      background: rgba(16, 185, 129, 0.09);
      border: 1px solid rgba(52, 211, 153, 0.28);
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
    }
    .dark-hitl.done {
      background: rgba(255, 255, 255, 0.04);
      border-color: rgba(255, 255, 255, 0.1);
    }
    .dark-hitl-text strong { display: block; font-size: 13.5px; color: #ffffff; }
    .dark-hitl-text span { font-size: 12px; color: #94a3b8; }
    .dark-hitl-actions {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
    }
    .dark-input {
      padding: 8px 12px;
      border-radius: 9px;
      border: 1px solid rgba(255, 255, 255, 0.15);
      background: rgba(15, 23, 42, 0.7);
      color: #ffffff;
      font-size: 13px;
    }
    .btn-approve {
      background: #10b981;
      color: #042117;
      border: none;
      border-radius: 9px;
      padding: 9px 16px;
      font-weight: 800;
      font-size: 13px;
      cursor: pointer;
      transition: transform 0.15s ease, filter 0.15s ease;
    }
    .btn-approve:hover:not(:disabled) { filter: brightness(1.1); transform: translateY(-1px); }
    .btn-reject {
      background: rgba(239, 68, 68, 0.16);
      color: #fca5a5;
      border: 1px solid rgba(248, 113, 113, 0.35);
      border-radius: 9px;
      padding: 9px 14px;
      font-weight: 700;
      font-size: 13px;
      cursor: pointer;
    }
    .btn-reject:hover:not(:disabled) { background: #ef4444; color: #ffffff; }

    /* Mobile Fallback */
    @media (max-width: 820px) {
      .open-arena { height: 500px; }
      .actor-face { width: 78px; height: 78px; }
      .gemini-face { width: 112px; height: 112px; }
    }

    /* ===== Secondary Tabs (Forms, Policies, Audit) ===== */
    .agent-form-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(185px, 1fr));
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
    .agent-field input, .agent-field select {
      padding: 8px 10px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--border);
      background: var(--surface-subtle);
      color: var(--text-primary);
      font-size: 13px;
    }
    .preset-strip {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
      margin-top: 10px;
      font-size: 12.5px;
      color: var(--text-muted);
    }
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
    .toast-ok button { background: transparent; border: none; color: inherit; font-weight: 700; cursor: pointer; }
  `],
  template: `
    <div class="page-heading">
      <div>
        <div class="eyebrow"><span class="eyebrow-star">✦</span> AGENTIC FINOPS COMMITTEE · GEMINI AI × BOOPFACE</div>
        <h1>AI FinOps <span>Committee.</span></h1>
        <p class="page-subtitle">Interactive open-space dark arena — watch your 4 BoopFace agents deliberate live with Gemini AI.</p>
      </div>
      <div class="heading-actions">
        <button class="gemini-pill" [class.gemini-active]="geminiStatus()?.active" (click)="showGeminiConfig.set(!showGeminiConfig())">
          ✦ {{ geminiStatus()?.active ? ('Gemini Active · ' + geminiStatus()?.model) : 'Connect Gemini Key' }}
        </button>
        <button class="export-button" (click)="conveneDemo()" [disabled]="submitting()">
          {{ submitting() ? 'Gemini is thinking…' : '✦ Ask Gemini to Review' }}
        </button>
      </div>
    </div>

    <!-- Clean 3-Tab Switcher -->
    <div class="ag-subtabs" role="tablist" aria-label="Committee views">
      <button type="button" class="ag-subtab" [class.active]="subView() === 'stage'" (click)="subView.set('stage')">
        ✦ Open Space Board
      </button>
      <button type="button" class="ag-subtab" [class.active]="subView() === 'propose'" (click)="subView.set('propose')">
        + New Case
      </button>
      <button type="button" class="ag-subtab" [class.active]="subView() === 'governance'" (click)="subView.set('governance')">
        Rules &amp; Audit ({{ policies().length }})
      </button>
    </div>

    @if (showGeminiConfig()) {
      <section class="panel gemini-config-panel">
        <div class="panel-header">
          <div>
            <div class="section-kicker">GEMINI AI SETTINGS</div>
            <h2>Configure Gemini Orchestrator</h2>
          </div>
          <button class="export-button" (click)="saveGeminiConfig()" [disabled]="savingGemini()">
            {{ savingGemini() ? 'Saving…' : 'Save' }}
          </button>
        </div>
        <div class="agent-form-grid">
          <label class="agent-field">Gemini API Key {{ geminiStatus()?.maskedKey ? '(' + geminiStatus()?.maskedKey + ')' : '' }}
            <input type="password" [(ngModel)]="geminiApiKey" placeholder="Paste Gemini API key (AIza...)" />
          </label>
          <label class="agent-field">Model
            <select [(ngModel)]="geminiModel">
              @for (m of geminiStatus()?.availableModels ?? ['gemini-flash-lite-latest', 'gemini-flash-latest', 'gemini-3-flash-preview', 'gemini-pro-latest']; track m) {
                <option [value]="m">{{ m }}</option>
              }
            </select>
          </label>
          <label class="agent-field">Mode
            <select [(ngModel)]="geminiEnabled">
              <option [ngValue]="true">Gemini AI Enabled</option>
              <option [ngValue]="false">Rule-Based Fallback</option>
            </select>
          </label>
        </div>
      </section>
    }

    @if (error()) {
      <div class="error-banner">
        <span>Unable to reach agent-orchestrator.</span>
        <span>{{ error() }}</span>
        <button (click)="loadAll()">Retry</button>
      </div>
    }
    @if (toast()) {
      <div class="toast-ok">
        <span>{{ toast() }}</span>
        <button (click)="toast.set('')">Dismiss</button>
      </div>
    }

    <!-- ===================== TAB 1: OPEN-SPACE DARK BOARD ===================== -->
    @if (subView() === 'stage') {
      <section class="space-board" aria-label="Open-Space Dark Agent Committee Board">
        <div class="space-stars"></div>

        <!-- Floating Minimal HUD -->
        <div class="board-hud">
          <div>
            @if (selectedSession(); as detail) {
              <h2 class="hud-title">{{ humanAction(detail.session.proposedAction) }} · {{ detail.session.resourceId }}</h2>
              <div class="hud-meta">
                <span>{{ detail.session.provider }} · {{ detail.session.team }} ({{ detail.session.environment }})</span>
                <span class="hud-tag save">+\${{ (detail.session.estimatedMonthlySavings ?? 0) | number:'1.0-0' }}/mo saved</span>
                <span class="hud-tag">{{ riskWord(detail.session.blastRadiusScore) }} risk ({{ (detail.session.blastRadiusScore ?? 0) | number:'1.0-0' }}%)</span>
                <span class="hud-tag">{{ humanStatus(detail.session.status) }}</span>
              </div>
            } @else {
              <h2 class="hud-title">FinOps Agent Committee</h2>
              <div class="hud-meta">Click "✦ Ask Gemini to Review" to begin live deliberation.</div>
            }
          </div>

          <div class="hud-controls">
            @if (sessions().length > 1) {
              <select class="dark-select"
                      [ngModel]="selectedSession()?.session?.correlationId || ''"
                      (ngModelChange)="selectSession($event)"
                      aria-label="Switch committee case">
                @for (s of sessions(); track s.correlationId) {
                  <option [value]="s.correlationId">
                    #{{ s.id }} · {{ humanAction(s.proposedAction) }} ({{ s.team }})
                  </option>
                }
              </select>
            }
            <button type="button" class="dark-btn" (click)="toggleFaceView()">
              {{ faceView() === '3d' ? '3D Mode' : '2D Mode' }}
            </button>
            <button type="button" class="dark-btn glow-play" (click)="toggleReplay()" [disabled]="!selectedSession()">
              {{ isReplaying() ? '⏸ Pause' : '▶ Watch Discussion' }}
            </button>
          </div>
        </div>

        <!-- Free-Floating Open Space Arena -->
        <div class="open-arena">
          <!-- Luminous Curved Energy Arcs Connecting Agents to Gemini -->
          <svg class="arena-svg" viewBox="0 0 1000 410" preserveAspectRatio="none" aria-hidden="true">
            <defs>
              <filter id="beamGlow" x="-20%" y="-20%" width="140%" height="140%">
                <feGaussianBlur stdDeviation="3.5" result="blur"/>
                <feMerge>
                  <feMergeNode in="blur"/>
                  <feMergeNode in="SourceGraphic"/>
                </feMerge>
              </filter>
            </defs>

            <!-- Subtle orbital horizon ring -->
            <ellipse cx="500" cy="245" rx="390" ry="128" fill="none" stroke="rgba(255,255,255,0.045)" stroke-width="1.2" stroke-dasharray="4 8"/>
            <ellipse cx="500" cy="142" rx="120" ry="42" fill="none" stroke="rgba(52,211,153,0.12)" stroke-width="1"/>

            @for (p of personas; track p.round) {
              <!-- Ambient resting path -->
              <path [attr.d]="p.beamPath" class="beam-base" />

              <!-- Lit active beam + traveling comet pulse -->
              @if (simStep() === p.round || simStep() === 5 || submitting()) {
                <path [attr.id]="'beam-' + p.round"
                      [attr.d]="p.beamPath"
                      class="beam-lit"
                      [attr.stroke]="beamColor(p)"
                      [attr.opacity]="simStep() === p.round ? 0.95 : 0.45"
                      filter="url(#beamGlow)" />
                @if (simStep() === p.round || submitting()) {
                  <circle r="4.5" [attr.fill]="beamColor(p)" filter="url(#beamGlow)">
                    <animateMotion dur="1.4s" repeatCount="indefinite" [attr.path]="p.beamPath" />
                  </circle>
                }
              }
            }
          </svg>

          <!-- Centerpiece: Floating 3D GEMINI AI CHAIR -->
          <div class="space-actor gemini-actor"
               [class.focused]="simStep() === 5"
               [class.thinking]="submitting()"
               style="left: 50%; top: 33%;"
               (click)="selectSimStep(5)">
            <div class="actor-aura"></div>
            <div class="float-bob" style="animation-delay: 0.4s;">
              <boop-face #geminiFace
                         class="gemini-face"
                         [attr.view]="faceView()"
                         skin="206"
                         head-shape="cloud"
                         voice-look="colorful"></boop-face>
              <div class="hover-shadow"></div>
            </div>
            <div class="actor-label">
              <span class="actor-name">✦ Gemini AI</span>
              <span class="actor-role">
                @if (submitting()) {
                  Orchestrating committee…
                } @else if (simStep() === 5) {
                  Final Consensus Ready
                } @else {
                  Listening to {{ activePersonaName() }}
                }
              </span>
            </div>
          </div>

          <!-- 4 Free-Floating Expressive BoopFace Agents in Open Space -->
          @for (p of personas; track p.round) {
            <div class="space-actor"
                 [class.focused]="simStep() === p.round"
                 [class.dimmed]="simStep() !== p.round && simStep() !== 5"
                 [style.left.%]="p.xPercent"
                 [style.top.%]="p.yPercent"
                 (click)="selectSimStep(p.round)">
              <div class="actor-aura" [style.background]="'radial-gradient(circle, ' + p.glow + ' 0%, transparent 70%)'"></div>
              <div class="float-bob" [style.animation-delay]="p.floatDelay">
                <boop-face #agentFace
                           class="actor-face"
                           [attr.data-round]="p.round"
                           [attr.view]="faceView()"
                           [attr.skin]="p.skin"
                           [attr.head-shape]="p.headShape"
                           [attr.voice-look]="p.voiceLook"></boop-face>
                <div class="hover-shadow"></div>
              </div>
              <div class="actor-label">
                <span class="actor-name">{{ p.name }}</span>
                <span class="actor-role">{{ p.role }}</span>
                <span class="actor-pill" [class]="darkPillClass(roundStance(p.round))">
                  {{ humanStance(roundStance(p.round)) }}
                </span>
              </div>
            </div>
          }
        </div>

        <!-- Floating Frosted-Glass Dialogue & Human Sign-Off Dock -->
        @if (selectedSession(); as detail) {
          <div class="board-footer">
            <div class="glass-dialogue">
              <div class="dialogue-top">
                @if (activeRoundMessage(); as msg) {
                  <div class="dialogue-speaker">
                    <span class="speaker-dot" [style.color]="personaForRound(msg.roundNumber).accent" [style.background]="personaForRound(msg.roundNumber).accent"></span>
                    <span>{{ personaForRound(msg.roundNumber).name }}</span>
                    <span style="font-weight: 500; color: #94a3b8; font-size: 12.5px;">· {{ personaForRound(msg.roundNumber).role }}</span>
                    <span class="actor-pill" [class]="darkPillClass(msg.stance)">{{ humanStance(msg.stance) }}</span>
                  </div>
                } @else {
                  <div class="dialogue-speaker">
                    <span class="speaker-dot" style="color: #34d399; background: #34d399;"></span>
                    <span>✦ Gemini AI Committee Summary</span>
                    <span class="actor-pill pill-ok">{{ detail.session.votesFor ?? 0 }}/{{ detail.discussion.length || 4 }} in favor</span>
                  </div>
                }

                <div class="step-dots">
                  @for (s of storySteps; track s.num) {
                    <button type="button" class="step-dot-btn" [class.active]="simStep() === s.num" (click)="selectSimStep(s.num)">
                      {{ s.short }}
                    </button>
                  }
                </div>
              </div>

              @if (activeRoundMessage(); as msg) {
                <p class="dialogue-quote">“{{ msg.argument }}”</p>
                <div class="dialogue-sub">
                  <span>Safeguard: {{ msg.proposedCondition || 'Standard governance check' }}</span>
                  @if (msg.confidenceScore != null) {
                    <span>Confidence: {{ (msg.confidenceScore * 100) | number:'1.0-0' }}%</span>
                  }
                </div>
              } @else {
                <p class="dialogue-quote">{{ detail.session.discussionSummary || detail.session.analysisReasoning }}</p>
                @if (detail.session.snapshotBackupId) {
                  <div class="dialogue-sub">
                    <span>Backup Snapshot: {{ detail.session.snapshotBackupId }}</span>
                    @if (detail.session.approvedBy) {
                      <span>Approved by {{ detail.session.approvedBy }}</span>
                    }
                  </div>
                }
              }
            </div>

            <!-- Human-in-the-Loop Sign-Off Dock -->
            @if (detail.session.status === 'AWAITING_HUMAN_APPROVAL') {
              <div class="dark-hitl">
                <div class="dark-hitl-text">
                  <strong>Human-in-the-Loop Sign-Off</strong>
                  <span>Approve to create an automatic safety snapshot and save \${{ (detail.session.estimatedMonthlySavings ?? 0) | number:'1.0-0' }}/month.</span>
                </div>
                <div class="dark-hitl-actions">
                  <input class="dark-input" [(ngModel)]="approverEmail" placeholder="Approver email" style="width: 195px;" />
                  <button class="btn-approve" [disabled]="submitting()" (click)="decideSession(detail.session.correlationId, 'approve')">
                    ✓ Approve &amp; Execute
                  </button>
                  <button class="btn-reject" [disabled]="submitting()" (click)="decideSession(detail.session.correlationId, 'reject')">
                    ✕ Decline
                  </button>
                </div>
              </div>
            } @else {
              <div class="dark-hitl done">
                <div class="dark-hitl-text">
                  <strong>Outcome: {{ humanStatus(detail.session.status) }}</strong>
                  <span>Move your cursor or click any floating BoopFace · {{ sessions().length }} cases · {{ auditLogs().length }} SHA-256 audit entries</span>
                </div>
                <button type="button" class="dark-btn" (click)="conveneDemo()" [disabled]="submitting()">
                  ✦ Run Another Case
                </button>
              </div>
            }
          </div>
        }
      </section>
    }

    <!-- ===================== TAB 2: NEW CASE ===================== -->
    @if (subView() === 'propose') {
      <section class="panel" style="margin-bottom: 18px;">
        <div class="panel-header">
          <div>
            <div class="section-kicker">NEW COST PROPOSAL</div>
            <h2>Submit a cloud resource for Gemini Committee review</h2>
          </div>
          <button class="export-button" (click)="conveneCustom()" [disabled]="submitting() || !form.resourceId || !form.recommendedAction">
            {{ submitting() ? 'Gemini Reviewing…' : '✦ Send to Committee' }}
          </button>
        </div>

        <div class="preset-strip">
          <span>Quick demo scenarios:</span>
          <button type="button" class="preset-btn" (click)="applyScenario('gpu')">Idle GPU (Needs Approval)</button>
          <button type="button" class="preset-btn" (click)="applyScenario('veto')">Prod Database Delete (Blocked)</button>
          <button type="button" class="preset-btn" (click)="applyScenario('auto')">Dev Orphan Disk (Auto-Fix)</button>
          <button type="button" class="preset-btn" (click)="applyScenario('sim')">Safe Dry-Run Preview</button>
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
              <option value="SUPERVISED">SUPERVISED (Ask Human)</option>
              <option value="AUTONOMOUS">AUTONOMOUS (Auto if low risk)</option>
              <option value="SIMULATION">SIMULATION (Dry-run)</option>
            </select>
          </label>
        </div>
      </section>
    }

    <!-- ===================== TAB 3: RULES & AUDIT ===================== -->
    @if (subView() === 'governance') {
      <section class="bottom-grid">
        <article class="panel">
          <div class="panel-header">
            <div>
              <div class="section-kicker">COMPANY GUARDRAILS</div>
              <h2>Active safety rules ({{ policies().length }})</h2>
            </div>
          </div>
          <div class="table-scroll">
            <table>
              <thead>
                <tr><th>RULE</th><th>SCOPE</th><th>MAX RISK</th><th>YAML GUARDRAIL</th><th></th></tr>
              </thead>
              <tbody>
                @for (p of policies(); track p.id) {
                  <tr>
                    <td><strong>{{ p.policyName }}</strong></td>
                    <td>{{ p.scopeTeam || 'All teams' }} / {{ p.scopeEnvironment || 'All envs' }}</td>
                    <td>{{ p.maxBlastRadius ?? 75 }}%</td>
                    <td><code class="hash-code">{{ p.yamlRule }}</code></td>
                    <td><button class="btn-reject" style="padding: 4px 9px; font-size: 11px;" (click)="deletePolicy(p.id)">Delete</button></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </article>

        <article class="panel">
          <div class="panel-header">
            <div>
              <div class="section-kicker">TAMPER-EVIDENT TRAIL</div>
              <h2>SHA-256 audit log ({{ auditLogs().length }})</h2>
            </div>
          </div>
          <div class="table-scroll">
            <table>
              <thead>
                <tr><th>ACTOR</th><th>EVENT</th><th>ACTION</th><th>PROOF HASH</th><th>TIME</th></tr>
              </thead>
              <tbody>
                @for (log of auditLogs().slice().reverse().slice(0, 12); track log.id) {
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
    }
  `,
})
export class AgentPanelComponent implements OnInit, AfterViewInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  readonly apiBase = '/api/agent';

  @ViewChildren('agentFace') agentFaces!: QueryList<ElementRef<BoopFace>>;
  @ViewChild('geminiFace') geminiFace?: ElementRef<BoopFace>;

  readonly subView = signal<'stage' | 'propose' | 'governance'>('stage');
  readonly faceView = signal<'3d' | '2d'>('3d');
  readonly sessions = signal<AgentDecisionSession[]>([]);
  readonly selectedSession = signal<CommitteeSessionResponse | null>(null);
  readonly policies = signal<FinOpsPolicy[]>([]);
  readonly auditLogs = signal<ImmutableAuditLog[]>([]);
  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly savingGemini = signal(false);
  readonly showGeminiConfig = signal(false);
  readonly geminiStatus = signal<GeminiStatus | null>(null);
  readonly error = signal('');
  readonly toast = signal('');

  readonly simStep = signal<number>(5);
  readonly isReplaying = signal(false);
  private replayTimer: ReturnType<typeof setInterval> | null = null;
  private viewReady = false;

  readonly storySteps = [
    { num: 1, short: '1 · Scout' },
    { num: 2, short: '2 · Atlas' },
    { num: 3, short: '3 · Claire' },
    { num: 4, short: '4 · Max' },
    { num: 5, short: '✦ Verdict' },
  ];

  // Open-space panoramic arc coordinates + smooth cubic curves to Gemini (500, 135)
  readonly personas: SpacePersona[] = [
    {
      round: 1, name: 'Scout', role: 'Cost Watcher',
      skin: '103', headShape: 'bot', voiceLook: 'ocean',
      accent: '#34d399', glow: 'rgba(52, 211, 153, 0.75)',
      xPercent: 14, yPercent: 56, floatDelay: '0s',
      beamPath: 'M 140 225 C 240 160, 355 130, 490 135',
    },
    {
      round: 2, name: 'Atlas', role: 'Risk Analyst',
      skin: '102', headShape: 'pillow', voiceLook: 'ice',
      accent: '#38bdf8', glow: 'rgba(56, 189, 248, 0.75)',
      xPercent: 34, yPercent: 74, floatDelay: '1.1s',
      beamPath: 'M 340 295 C 385 215, 430 165, 495 142',
    },
    {
      round: 3, name: 'Claire', role: 'Policy Guardian',
      skin: '106', headShape: 'helmet', voiceLook: 'sunset',
      accent: '#c084fc', glow: 'rgba(192, 132, 252, 0.75)',
      xPercent: 66, yPercent: 74, floatDelay: '2.2s',
      beamPath: 'M 660 295 C 615 215, 570 165, 505 142',
    },
    {
      round: 4, name: 'Max', role: 'Cloud Operator',
      skin: '202', headShape: 'retro-bot', voiceLook: 'forest',
      accent: '#2dd4bf', glow: 'rgba(45, 212, 191, 0.75)',
      xPercent: 86, yPercent: 56, floatDelay: '3.3s',
      beamPath: 'M 860 225 C 760 160, 645 130, 510 135',
    },
  ];

  geminiApiKey = '';
  geminiModel = 'gemini-flash-lite-latest';
  geminiEnabled = true;

  readonly activeRoundMessage = computed(() => {
    const step = this.simStep();
    const detail = this.selectedSession();
    if (!detail || step === 5) return null;
    return detail.discussion.find((m) => m.roundNumber === step) ?? null;
  });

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

  approverEmail = 'yassine.janane@cloudoptima.io';
  decisionComment = 'Approved after committee review';

  constructor() {
    effect(() => {
      const step = this.simStep();
      const busy = this.submitting();
      const detail = this.selectedSession();
      const tab = this.subView();
      if (this.viewReady && tab === 'stage') {
        setTimeout(() => this.syncBoopFaces(step, busy, detail), 50);
      }
    });
  }

  ngOnInit(): void {
    void loadSkins().catch(() => undefined);
    this.loadAll();
    this.destroyRef.onDestroy(() => this.stopReplay());
  }

  ngAfterViewInit(): void {
    this.viewReady = true;
    setTimeout(() => this.syncBoopFaces(this.simStep(), this.submitting(), this.selectedSession()), 150);
  }

  toggleFaceView(): void {
    const next = this.faceView() === '3d' ? '2d' : '3d';
    this.faceView.set(next);
    setTimeout(() => {
      this.geminiFace?.nativeElement?.setView?.(next);
      this.agentFaces?.forEach((ref) => ref.nativeElement?.setView?.(next));
    }, 30);
  }

  private syncBoopFaces(step: number, busy: boolean, detail: CommitteeSessionResponse | null): void {
    const gemini = this.geminiFace?.nativeElement;
    if (busy) {
      gemini?.startWaiting?.({ variant: 'bloom' });
      this.agentFaces?.forEach((ref) => ref.nativeElement?.play?.('think'));
      return;
    }

    if (gemini) {
      gemini.stopWaiting?.();
      if (step >= 1 && step <= 4) {
        gemini.startListening?.();
      } else {
        const status = detail?.session?.status || '';
        if (status === 'EXECUTED') {
          gemini.play?.('success');
        } else if (status.includes('REJECTED')) {
          gemini.play?.('wary');
        } else {
          gemini.play?.('affirm');
        }
      }
    }

    this.agentFaces?.forEach((ref) => {
      const el = ref.nativeElement;
      if (!el) return;
      const round = Number(el.getAttribute('data-round'));
      const stance = this.roundStance(round);
      el.stopWaiting?.();

      if (step === round) {
        el.startSpeaking?.();
      } else if (step === 5) {
        if (stance === 'REJECT') {
          el.play?.('refuse');
        } else if (stance === 'APPROVE_WITH_CONDITIONS' || stance === 'CONCERN') {
          el.play?.('wary');
        } else {
          el.play?.('affirm');
        }
      } else {
        el.play?.('observe');
      }
    });
  }

  loadAll(): void {
    this.loading.set(true);
    this.error.set('');
    forkJoin({
      sessions: this.http.get<AgentDecisionSession[]>(`${this.apiBase}/sessions`).pipe(catchError(() => of([]))),
      policies: this.http.get<FinOpsPolicy[]>(`${this.apiBase}/policies`).pipe(catchError(() => of([]))),
      auditLogs: this.http.get<ImmutableAuditLog[]>(`${this.apiBase}/audit-logs`).pipe(catchError(() => of([]))),
      gemini: this.http.get<GeminiStatus>(`${this.apiBase}/gemini/status`).pipe(catchError(() => of(null))),
    }).subscribe({
      next: (res) => {
        const sorted = [...res.sessions].sort((a, b) => (b.id ?? 0) - (a.id ?? 0));
        this.sessions.set(sorted);
        this.policies.set(res.policies);
        this.auditLogs.set(res.auditLogs);
        if (res.gemini) {
          this.geminiStatus.set(res.gemini);
          this.geminiModel = res.gemini.model || 'gemini-flash-lite-latest';
          this.geminiEnabled = res.gemini.enabled;
        }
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

  personaForRound(round: number): SpacePersona {
    return this.personas.find((p) => p.round === round) ?? this.personas[0];
  }

  activePersonaName(): string {
    return this.personaForRound(this.simStep()).name;
  }

  beamColor(p: SpacePersona): string {
    const s = this.roundStance(p.round);
    if (s === 'REJECT') return '#f87171';
    if (s === 'APPROVE_WITH_CONDITIONS' || s === 'CONCERN') return '#fbbf24';
    return p.accent;
  }

  darkPillClass(stance: string): string {
    if (stance === 'APPROVE') return 'pill-ok';
    if (stance === 'REJECT') return 'pill-veto';
    return 'pill-warn';
  }

  applyScenario(kind: 'gpu' | 'veto' | 'auto' | 'sim'): void {
    const scenarios = {
      gpu: { resourceId: 'i-0gpu9918aa3300112', provider: 'AWS', resourceType: 'GPU_INSTANCE', team: 'ai-labs', environment: 'staging', actualCost: 3890, estimatedMonthlySavings: 1945, recommendedAction: 'DOWNSIZE_GPU_INSTANCE', executionMode: 'SUPERVISED' },
      veto: { resourceId: 'db-prod-payments-01', provider: 'AWS', resourceType: 'DATABASE', team: 'payments', environment: 'prod', actualCost: 2400, estimatedMonthlySavings: 1800, recommendedAction: 'TERMINATE_DATABASE', executionMode: 'AUTONOMOUS' },
      auto: { resourceId: 'vol-dev-orphan-404', provider: 'AZURE', resourceType: 'STORAGE_DISK', team: 'data-platform', environment: 'dev', actualCost: 140, estimatedMonthlySavings: 140, recommendedAction: 'TERMINATE_ORPHAN', executionMode: 'AUTONOMOUS' },
      sim: { resourceId: 'vm-staging-batch-09', provider: 'AZURE', resourceType: 'COMPUTE_VM', team: 'finops-core', environment: 'staging', actualCost: 620, estimatedMonthlySavings: 310, recommendedAction: 'DOWNSIZE', executionMode: 'SIMULATION' },
    };
    this.form = { ...scenarios[kind] };
  }

  selectSimStep(step: number): void {
    this.stopReplay();
    this.simStep.set(step);
  }

  toggleReplay(): void {
    if (this.isReplaying()) {
      this.stopReplay();
    } else {
      this.startReplay();
    }
  }

  startReplay(): void {
    this.stopReplay();
    this.isReplaying.set(true);
    this.simStep.set(1);
    this.replayTimer = setInterval(() => {
      const next = this.simStep() + 1;
      if (next > 5) {
        this.stopReplay();
      } else {
        this.simStep.set(next);
      }
    }, 2500);
  }

  stopReplay(): void {
    if (this.replayTimer) {
      clearInterval(this.replayTimer);
      this.replayTimer = null;
    }
    this.isReplaying.set(false);
  }

  roundStance(round: number): string {
    return this.selectedSession()?.discussion.find((m) => m.roundNumber === round)?.stance ?? 'APPROVE';
  }

  humanStance(stance: string): string {
    if (stance === 'APPROVE') return 'Approved';
    if (stance === 'APPROVE_WITH_CONDITIONS') return 'Needs Approval';
    if (stance === 'CONCERN') return 'Caution';
    if (stance === 'REJECT') return 'Blocked';
    return stance;
  }

  humanStatus(status: string): string {
    if (status === 'AWAITING_HUMAN_APPROVAL') return 'Waiting for your approval';
    if (status === 'EXECUTED') return 'Approved & Executed';
    if (status === 'SIMULATED_DRY_RUN') return 'Dry-Run Preview';
    if (status?.includes('POLICY')) return 'Blocked by Policy';
    if (status?.includes('REJECTED')) return 'Declined';
    return status;
  }

  humanAction(action: string): string {
    return (action || '').replaceAll('_', ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase());
  }

  riskWord(blast?: number): string {
    const v = blast ?? 0;
    if (v >= 70) return 'High';
    if (v >= 40) return 'Moderate';
    return 'Low';
  }

  saveGeminiConfig(): void {
    this.savingGemini.set(true);
    this.error.set('');
    this.http.post<GeminiStatus>(`${this.apiBase}/gemini/config`, {
      apiKey: this.geminiApiKey.trim() || null,
      model: this.geminiModel,
      enabled: this.geminiEnabled,
    }).subscribe({
      next: (status) => {
        this.geminiStatus.set(status);
        this.geminiApiKey = '';
        this.savingGemini.set(false);
        this.showGeminiConfig.set(false);
        this.toast.set(status.active ? `Gemini AI ready (${status.model}).` : 'Switched to rule-based fallback.');
      },
      error: (err) => {
        this.error.set(this.formatError(err));
        this.savingGemini.set(false);
      },
    });
  }

  selectSession(correlationId: string): void {
    if (!correlationId) return;
    this.http.get<CommitteeSessionResponse>(`${this.apiBase}/committee/sessions/${correlationId}`).subscribe({
      next: (detail) => {
        this.selectedSession.set(detail);
        this.simStep.set(5);
      },
      error: (err) => this.error.set(this.formatError(err)),
    });
  }

  conveneDemo(): void {
    this.submitting.set(true);
    this.error.set('');
    this.subView.set('stage');
    this.http.post<CommitteeSessionResponse>(`${this.apiBase}/committee/demo`, {}).subscribe({
      next: (res) => {
        this.selectedSession.set(res);
        this.toast.set('Gemini AI committee finished reviewing the case.');
        this.submitting.set(false);
        this.startReplay();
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
        this.subView.set('stage');
        this.toast.set(`Committee reviewed ${res.session.resourceId}.`);
        this.submitting.set(false);
        this.startReplay();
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
          this.toast.set(
            action === 'approve'
              ? `Approved & executed${updated.snapshotBackupId ? ' with backup ' + updated.snapshotBackupId : ''}.`
              : 'Proposal declined.'
          );
          this.submitting.set(false);
          this.simStep.set(5);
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
        this.toast.set(`Rule #${id} removed.`);
        this.loadAll();
      },
      error: (err) => this.error.set(this.formatError(err)),
    });
  }

  private formatError(err: unknown): string {
    if (err instanceof HttpErrorResponse) {
      return err.error?.message || err.message || `HTTP ${err.status}`;
    }
    return err instanceof Error ? err.message : 'Request failed';
  }
}
