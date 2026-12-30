import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, of, timer } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AnalyticsPanelComponent } from './analytics-panel.component';
import { IngestionPanelComponent } from './ingestion-panel.component';
import { AgentPanelComponent } from './agent-panel.component';

interface SummaryBucket {
  key: string;
  totalAllocatedAmount: number;
  percentageOfTotal: number;
  allocationCount: number;
  monthlyBudget: number | null;
  budgetUtilizationPercent: number | null;
}
interface Summary { groupBy: string; grandTotal: number; currency: string; breakdown: SummaryBucket[] }
interface TrendPoint { bucket: string; totalAllocatedAmount: number; allocationCount: number }
interface Trends { granularity: string; grandTotal: number; currency: string; points: TrendPoint[] }
interface Compliance {
  totalRecords: number; compliantRecords: number; partiallyTaggedRecords: number; untaggedRecords: number;
  complianceRatePercent: number; totalSpend: number; compliantSpend: number; nonCompliantSpend: number;
  nonCompliantItems: Array<{ externalResourceId: string; provider: string; amount: number; currency: string; complianceStatus: string; missingRequiredTags: string[] }>;
}
interface Center { code: string; name: string; department: string; owner: string; monthlyBudget: number; currency: string }
interface Allocation { allocationId: number; periodStart: string; externalResourceId: string; provider: string; resourceType: string; team: string; product: string; environment: string; costCenterCode: string; allocatedAmount: number; currency: string; complianceStatus: string; allocationSource: string }
interface ApiAllocation {
  id?: number; allocationId?: number;
  resourceId?: string; externalResourceId?: string;
  provider: string; resourceType: string; team: string; product: string; environment: string;
  costCenter?: string; costCenterCode?: string;
  allocatedCost?: number; allocatedAmount?: number;
  currency: string;
  allocationRule?: string; allocationSource?: string;
  untaggedFallback?: boolean; complianceStatus?: string;
  allocatedAt?: string; periodStart?: string;
}
interface ApiBudget { team: string; monthlyBudget: number; currentSpend: number; currency: string }
type Period = '30' | '90' | '365';

@Component({
  selector: 'app-root', standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe, AnalyticsPanelComponent, IngestionPanelComponent, AgentPanelComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <aside class="sidebar" [class.sidebar-open]="menuOpen()">
        <a class="brand" href="#overview" (click)="menuOpen.set(false)">
          <span class="brand-icon"><svg viewBox="0 0 32 32" fill="none"><path d="M16 3 4 9.5v13L16 29l12-6.5v-13L16 3Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/><path d="M11 20V12l5 8 5-8v8" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg></span>
          <span class="brand-wordmark">cloud<span>optima</span></span>
        </a>
        <div class="workspace-label">WORKSPACE</div>
        <button class="workspace-switch"><span class="workspace-symbol">A</span><span class="workspace-name">Acme Corporation<small>Enterprise plan</small></span><svg class="switch-icon" viewBox="0 0 20 20" fill="none"><path d="m6 8 4 4 4-4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg></button>
        <div class="nav-section-label">PLATFORM</div>
        <nav class="nav-list">
          <a class="nav-link" [class.active]="activeTab() === 'overview'" href="#overview" (click)="switchTab('overview', $event)"><svg viewBox="0 0 24 24" fill="none"><rect x="3" y="3" width="8" height="8" rx="2" stroke="currentColor" stroke-width="1.7"/><rect x="14" y="3" width="7" height="5" rx="2" stroke="currentColor" stroke-width="1.7"/><rect x="14" y="11" width="7" height="10" rx="2" stroke="currentColor" stroke-width="1.7"/><rect x="3" y="14" width="8" height="7" rx="2" stroke="currentColor" stroke-width="1.7"/></svg><span>Overview</span></a>
          <a class="nav-link" [class.active]="activeTab() === 'ingestion'" href="#ingestion" (click)="switchTab('ingestion', $event)"><svg viewBox="0 0 24 24" fill="none"><path d="M7 18h10a4 4 0 0 0 .8-7.92A6 6 0 0 0 6.2 8.2 4.5 4.5 0 0 0 7 18Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/></svg><span>Ingestion</span><span class="nav-badge">EF-ING</span></a>
          <a class="nav-link" [class.active]="activeTab() === 'analytics'" href="#analytics" (click)="switchTab('analytics', $event)"><svg viewBox="0 0 24 24" fill="none"><path d="M12 3l2.2 4.5L19 9.7l-3.5 3.4.8 4.9L12 15.6 7.7 18l.8-4.9L5 9.7l4.8-2.2L12 3Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/></svg><span>Analytics & ML</span><span class="nav-badge">EF-ANA</span></a>
          <a class="nav-link" [class.active]="activeTab() === 'agent'" href="#agent" (click)="switchTab('agent', $event)"><svg viewBox="0 0 24 24" fill="none"><path d="M12 2 4 6v6c0 5.5 3.4 9.6 8 11 4.6-1.4 8-5.5 8-11V6l-8-4Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/><path d="M9 12h6M12 9v6" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg><span>Agent Committee</span><span class="nav-badge">EF-AGC</span></a>
          <a class="nav-link" href="#spend" (click)="switchTab('overview')"><svg viewBox="0 0 24 24" fill="none"><path d="M4 19V5M4 19h16M8 15l4-4 3 2 5-6" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg><span>Cost analysis</span><span class="nav-badge">LIVE</span></a>
          <a class="nav-link" href="#allocation" (click)="switchTab('overview')"><svg viewBox="0 0 24 24" fill="none"><path d="M12 3v5m0 0a3 3 0 1 0 0 6m0-6a3 3 0 1 1 0 6m0 0v7M4.5 8h15m-15 8h15" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg><span>Allocations</span></a>
          <a class="nav-link" href="#compliance" (click)="switchTab('overview')"><svg viewBox="0 0 24 24" fill="none"><path d="M12 22s8-4 8-11V5l-8-3-8 3v6c0 7 8 11 8 11Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/><path d="m9 12 2 2 4-4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg><span>Tag compliance</span></a>
        </nav>
        <div class="nav-section-label management-label">MANAGEMENT</div>
        <nav class="nav-list"><a class="nav-link" href="#centers" (click)="switchTab('overview')"><svg viewBox="0 0 24 24" fill="none"><path d="M3 21h18M5 21V7l7-4 7 4v14M9 10h1m4 0h1m-6 4h1m4 0h1m-6 7v-4h4v4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg><span>Cost centers</span></a><a class="nav-link" href="#allocation" (click)="switchTab('overview')"><svg viewBox="0 0 24 24" fill="none"><circle cx="12" cy="12" r="9" stroke="currentColor" stroke-width="1.7"/><path d="M12 7v10m3-7.5c-.7-1-1.7-1.5-3-1.5-1.7 0-3 .8-3 2s1.3 2 3 2 3 1 3 2-1.3 2-3 2c-1.3 0-2.3-.5-3-1.5" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg><span>Budgets</span></a></nav>
        <div class="sidebar-bottom"><div class="sidebar-help"><div class="help-icon">?<span class="help-sparkle">✦</span></div><strong>Need a hand?</strong><span>Visit our help center for tips and guides.</span><a href="https://docs.spring.io/spring-boot/index.html" target="_blank" rel="noreferrer">Explore help center <span>↗</span></a></div><button class="user-profile"><span class="avatar">SM</span><span class="profile-name">Salahedinne Manaa<small>Data / ML · FinOps</small></span><span class="profile-more">···</span></button></div>
      </aside>
      <div class="main-column"><header class="topbar"><button class="mobile-menu" aria-label="Open menu" (click)="toggleMenu()"><span></span><span></span><span></span></button><div class="breadcrumb"><span>CloudOptima</span><span class="crumb-divider">/</span><strong>{{ activeTab() === 'analytics' ? 'Analytics & ML' : (activeTab() === 'ingestion' ? 'Ingestion' : (activeTab() === 'agent' ? 'Agent Committee' : 'Overview')) }}</strong></div><div class="topbar-tabs" role="tablist"><button class="topbar-tab" [class.active]="activeTab() === 'overview'" (click)="switchTab('overview')">Overview</button><button class="topbar-tab" [class.active]="activeTab() === 'ingestion'" (click)="switchTab('ingestion')">Ingestion</button><button class="topbar-tab" [class.active]="activeTab() === 'analytics'" (click)="switchTab('analytics')">Analytics & ML</button><button class="topbar-tab" [class.active]="activeTab() === 'agent'" (click)="switchTab('agent')">Agent Committee</button></div><div class="topbar-actions"><span class="live-indicator"><span class="live-dot"></span>All systems operational</span><button class="icon-button notification-button" aria-label="Notifications"><svg viewBox="0 0 24 24" fill="none"><path d="M18 9a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9m-8 12h4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg><i></i></button><span class="top-avatar">SM</span></div></header>
        <main class="page-content" id="overview">
        @if (activeTab() === 'analytics') {
          <app-analytics-panel />
        } @else if (activeTab() === 'ingestion') {
          <app-ingestion-panel />
        } @else if (activeTab() === 'agent') {
          <app-agent-panel />
        } @else {
        <div class="page-heading"><div><div class="eyebrow"><span class="eyebrow-star">✳</span> CLOUD FINANCIAL OPERATIONS</div><h1>Your cloud spend, <span>in focus.</span></h1><p class="page-subtitle">A clear view of where every cloud dollar goes.</p></div><div class="heading-actions"><label class="period-select"><svg viewBox="0 0 20 20" fill="none"><rect x="3" y="4.5" width="14" height="12.5" rx="2" stroke="currentColor" stroke-width="1.5"/><path d="M7 3v3m6-3v3M3 8.5h14" stroke="currentColor" stroke-width="1.5" stroke-linecap="round"/></svg><select [ngModel]="period()" (ngModelChange)="period.set($event); loadDashboard()"><option value="30">Last 30 days</option><option value="90">Last 90 days</option><option value="365">Last 12 months</option></select><svg class="select-chevron" viewBox="0 0 20 20" fill="none"><path d="m6 8 4 4 4-4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg></label><button class="refresh-button" (click)="loadDashboard()" [disabled]="loading()"><svg viewBox="0 0 20 20" fill="none"><path d="M16.5 8A6.7 6.7 0 0 0 4.7 5.5L3 7m0 0V3.5M3 7h3.5M3.5 12a6.7 6.7 0 0 0 11.8 2.5L17 13m0 0v3.5M17 13h-3.5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/></svg>Refresh</button><button class="export-button" (click)="exportReport()" [disabled]="loading()"><svg viewBox="0 0 20 20" fill="none"><path d="M10 3v9m0-9L6.5 6.5M10 3l3.5 3.5M4 12v3.5A1.5 1.5 0 0 0 5.5 17h9a1.5 1.5 0 0 0 1.5-1.5V12" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>Export report</button></div></div>
        @if (error()) { <div class="error-banner"><span>Unable to load your cost data.</span><span>{{ error() }}</span><button (click)="loadDashboard()">Try again</button></div> }
        <section class="kpi-grid" aria-label="Cost overview"><article class="kpi-card spend-card"><div class="kpi-top"><span class="kpi-label">TOTAL CLOUD SPEND</span><span class="kpi-icon spend-icon"><svg viewBox="0 0 24 24" fill="none"><path d="M12 3v18m4-13.5C15.2 6.4 13.8 6 12 6 9.8 6 8 7.1 8 8.8S9.8 11.5 12 12s4 1.7 4 3.4S14.2 18 12 18c-1.8 0-3.2-.6-4-1.5" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg></span></div><div class="kpi-number">{{ money(totalSpend()) }}</div><div class="kpi-foot"><span class="trend-chip"><svg viewBox="0 0 16 16" fill="none"><path d="M3 11l4-4 3 2 4-5m0 0h-4m4 0v4" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/></svg>{{ allocationCount() }} <span>allocations</span></span><span class="kpi-note">in selected period</span></div><div class="sparkline spark-spend"><svg viewBox="0 0 136 44" preserveAspectRatio="none"><path d="M0 35C12 32 12 25 24 27s12 10 24 3 12-17 24-12 12 12 24 3 12-13 24-8 12 11 16 7" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"/><path d="M0 35C12 32 12 25 24 27s12 10 24 3 12-17 24-12 12 12 24 3 12-13 24-8 12 11 16 7v24H0Z" fill="currentColor" opacity=".08"/></svg></div></article>
        <article class="kpi-card budget-card"><div class="kpi-top"><span class="kpi-label">BUDGET UTILIZATION</span><span class="kpi-icon budget-icon"><svg viewBox="0 0 24 24" fill="none"><path d="M4 19V5m0 14h16M8 15l3.5-4 3 2 5.5-7" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg></span></div><div class="kpi-number">{{ budgetUtilization() }}<span class="kpi-suffix">%</span></div><div class="budget-track"><div class="budget-fill" [style.width.%]="budgetUtilization()" [class.budget-warning]="budgetUtilization() > 80"></div></div><div class="kpi-foot"><span class="budget-caption">{{ money(totalSpend()) }} <span>spent of</span> {{ money(totalBudget()) }}</span><span class="kpi-note">across {{ centers().length }} centers</span></div></article>
        <article class="kpi-card compliance-card"><div class="kpi-top"><span class="kpi-label">TAG COMPLIANCE</span><span class="kpi-icon compliance-icon"><svg viewBox="0 0 24 24" fill="none"><path d="m12 3 8 3v5.5c0 5.7-8 9.5-8 9.5s-8-3.8-8-9.5V6l8-3Z" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/><path d="m9 12 2 2 4-4" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg></span></div><div class="kpi-number">{{ complianceRate() }}<span class="kpi-suffix">%</span></div><div class="kpi-foot"><span class="status-text"><span class="status-dot"></span>{{ compliance()?.compliantRecords ?? 0 }} of {{ compliance()?.totalRecords ?? 0 }} resources compliant</span><a class="text-link" href="#compliance">View report <span>→</span></a></div><div class="compliance-track"><span [style.width.%]="complianceRate()"></span></div></article></section>
        <section class="charts-grid" id="spend"><article class="panel trend-panel"><div class="panel-header"><div><div class="section-kicker">SPEND OVER TIME</div><h2>Follow the flow</h2></div><div class="chart-controls"><button class="chart-type active">Allocated spend</button><span class="chart-legend"><span></span>Cloud spend</span></div></div><div class="trend-total">{{ money(totalSpend()) }} <span>{{ periodLabel() }}</span></div><div class="chart-wrap"><div class="y-axis"><span>{{ money(axisMax()) }}</span><span>{{ money(axisMax() * .75) }}</span><span>{{ money(axisMax() * .5) }}</span><span>{{ money(axisMax() * .25) }}</span><span>$0</span></div><div class="chart-area"><div class="grid-lines"><i></i><i></i><i></i><i></i><i></i></div><svg class="trend-svg" viewBox="0 0 680 176" preserveAspectRatio="none" role="img" aria-label="Spend over time"><defs><linearGradient id="areaGradient" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#14b88a" stop-opacity=".17"/><stop offset="100%" stop-color="#14b88a" stop-opacity="0"/></linearGradient></defs>@if (trendPoints().length > 0) { <path [attr.d]="chartAreaPath()" fill="url(#areaGradient)"/><path [attr.d]="chartLinePath()" fill="none" stroke="#12a77c" stroke-width="2.7" stroke-linecap="round" stroke-linejoin="round" vector-effect="non-scaling-stroke"/><circle [attr.cx]="latestX()" [attr.cy]="latestY()" r="4.5" fill="#fff" stroke="#12a77c" stroke-width="2.5" vector-effect="non-scaling-stroke"/> }</svg><div class="x-axis"><span>{{ firstBucket() }}</span><span>{{ middleBucket() }}</span><span>{{ lastBucket() }}</span></div></div></div><div class="chart-footer"><span><span class="chart-dot"></span>Historical spend</span><span>{{ trendPoints().length }} reporting periods</span></div></article>
        <article class="panel breakdown-panel"><div class="panel-header"><div><div class="section-kicker">WHERE IT GOES</div><h2>Cost breakdown</h2></div><label class="group-select"><select [ngModel]="groupBy()" (ngModelChange)="groupBy.set($event); loadSummary()"><option value="TEAM">By team</option><option value="PRODUCT">By product</option><option value="ENVIRONMENT">By environment</option><option value="COST_CENTER">By cost center</option><option value="PROVIDER">By provider</option></select><svg viewBox="0 0 20 20" fill="none"><path d="m6 8 4 4 4-4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg></label></div><div class="breakdown-list">@for (bucket of summary()?.breakdown?.slice(0, 5) ?? []; track bucket.key; let i = $index) { <div class="breakdown-item"><div class="breakdown-top"><div class="breakdown-name"><span class="category-dot" [class]="'category-dot cat-' + (i % 5)"></span>{{ bucket.key || 'Unassigned' }}</div><div class="breakdown-amount">{{ money(bucket.totalAllocatedAmount) }}</div></div><div class="breakdown-bar-row"><div class="breakdown-bar"><span [class]="'bar-fill bar-' + (i % 5)" [style.width.%]="barWidth(bucket.percentageOfTotal)"></span></div><span class="breakdown-percent">{{ bucket.percentageOfTotal | number:'1.0-1' }}%</span></div></div> } @if (!loading() && !summary()?.breakdown?.length) { <div class="empty-chart">No cost data for this period yet.</div> }</div><div class="breakdown-footer"><span>Spend by {{ groupLabel() }}</span><a href="#allocation">View allocations <span>→</span></a></div></article></section>
        <section class="bottom-grid"><article class="panel allocation-panel" id="allocation"><div class="table-header"><div><div class="section-kicker">RECENT ACTIVITY</div><h2>Latest allocations</h2></div><div class="table-actions"><label class="search-field"><svg viewBox="0 0 20 20" fill="none"><circle cx="8.5" cy="8.5" r="5.5" stroke="currentColor" stroke-width="1.6"/><path d="m13 13 4 4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg><input placeholder="Search resources…" [ngModel]="search()" (ngModelChange)="search.set($event)"></label><button class="filter-button" (click)="toggleFilters()"><svg viewBox="0 0 20 20" fill="none"><path d="M3 5h14M6 10h8m-5 5h2" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>Filter</button></div></div>@if (showFilters()) { <div class="filter-row"><label>Provider <select [ngModel]="providerFilter()" (ngModelChange)="providerFilter.set($event)"><option value="">All providers</option><option value="AWS">AWS</option><option value="AZURE">Azure</option></select></label><label>Team <input [ngModel]="teamFilter()" (ngModelChange)="teamFilter.set($event)" placeholder="Any team"></label><button (click)="clearFilters()">Clear filters</button></div> }<div class="table-scroll"><table><thead><tr><th>RESOURCE</th><th>PROVIDER</th><th>TEAM / PRODUCT</th><th>ALLOCATION</th><th>STATUS</th></tr></thead><tbody>@for (item of recentAllocations(); track item.allocationId) { <tr><td><span class="resource-mark" [class.azure-mark]="item.provider === 'AZURE'">{{ item.provider === 'AZURE' ? 'A' : '⌘' }}</span><span class="resource-name">{{ item.externalResourceId }}<small>{{ item.resourceType }}</small></span></td><td><span class="provider-label"><span class="provider-dot" [class.azure-dot]="item.provider === 'AZURE'"></span>{{ item.provider === 'AZURE' ? 'Azure' : 'AWS' }}</span></td><td><span class="team-label">{{ item.team || 'Unassigned' }}</span><small class="product-label">{{ item.product || '—' }}</small></td><td><span class="table-amount">{{ money(item.allocatedAmount, item.currency) }}</span><small class="allocation-source">{{ formatSource(item.allocationSource) }}</small></td><td><span class="compliance-pill" [class.pill-warning]="item.complianceStatus !== 'COMPLIANT'"><span></span>{{ formatStatus(item.complianceStatus) }}</span></td></tr> } @if (!loading() && !filteredAllocations().length) { <tr><td colspan="5" class="empty-table">{{ allocations().length ? 'No allocations match your filters.' : 'No allocations for this period yet.' }}</td></tr> }</tbody></table></div><div class="table-footer"><span>Showing <strong>{{ recentAllocations().length }}</strong> recent of {{ filteredAllocations().length }} allocations</span><a [href]="reportUrl" target="_blank" rel="noreferrer">View all allocations <span>→</span></a></div></article>
        <article class="panel centers-panel" id="centers"><div class="panel-header"><div><div class="section-kicker">BUDGET TRACKER</div><h2>Cost centers</h2></div><button class="icon-button more-button" aria-label="More options">···</button></div><div class="center-list">@for (center of centers().slice(0, 4); track center.code; let i = $index) { <div class="center-item"><div class="center-top"><span class="center-avatar" [class]="'center-avatar center-color-' + (i % 4)">{{ center.name.charAt(0) }}</span><span class="center-name">{{ center.name }}<small>{{ center.code }}</small></span><span class="center-percent" [class.over-budget]="centerUtilization(center) > 100">{{ centerUtilization(center) | number:'1.0-0' }}%</span></div><div class="center-progress"><span [class]="'center-fill center-fill-' + (i % 4)" [class.over-fill]="centerUtilization(center) > 100" [style.width.%]="progressWidth(centerUtilization(center))"></span></div><div class="center-budget"><span>{{ money(centerSpent(center), center.currency) }} <span>spent</span></span><span>{{ money(center.monthlyBudget, center.currency) }} <span>budget</span></span></div></div> } @if (!loading() && !centers().length) { <div class="empty-chart">No cost centers found.</div> }</div><div class="center-footer"><span>{{ centers().length }} cost centers</span><a href="#centers">Manage centers <span>→</span></a></div></article></section>
        <section class="panel compliance-panel" id="compliance"><div class="panel-header"><div><div class="section-kicker">GOVERNANCE</div><h2>Tag compliance overview</h2></div><div class="compliance-summary"><span><i class="summary-green"></i>Compliant {{ compliance()?.compliantRecords ?? 0 }}</span><span><i class="summary-amber"></i>Needs attention {{ (compliance()?.totalRecords ?? 0) - (compliance()?.compliantRecords ?? 0) }}</span></div></div><div class="compliance-content"><div class="compliance-donut" [style.background]="donutGradient()"><div class="donut-center"><strong>{{ complianceRate() }}%</strong><span>compliant</span></div></div><div class="compliance-details"><div class="compliance-detail"><span class="detail-dot compliant"></span><div><strong>Fully compliant</strong><small>Required tags are present on this resource.</small></div><b>{{ compliance()?.compliantRecords ?? 0 }}<small> resources</small></b></div><div class="compliance-detail"><span class="detail-dot partial"></span><div><strong>Missing tags</strong><small>Resources that need additional ownership tags.</small></div><b>{{ (compliance()?.partiallyTaggedRecords ?? 0) + (compliance()?.untaggedRecords ?? 0) }}<small> resources</small></b></div></div><div class="compliance-insight"><div class="insight-icon">✳</div><strong>{{ compliance()?.nonCompliantItems?.length ? 'A quick win for your team' : 'Looking good' }}</strong><p>{{ compliance()?.nonCompliantItems?.length ? 'A few resources are missing tags. Adding team and environment tags improves allocation accuracy.' : 'Your resources are meeting tagging requirements.' }}</p><a href="#allocation">Review allocations <span>→</span></a></div></div>@if (compliance()?.nonCompliantItems?.length) { <div class="noncompliant-list"><div class="noncompliant-title">Resources needing attention</div>@for (item of compliance()?.nonCompliantItems?.slice(0, 3) ?? []; track item.externalResourceId) { <div class="noncompliant-item"><span class="resource-name">{{ item.externalResourceId }}<small>{{ item.provider }} · {{ item.missingRequiredTags.join(', ') || 'Tags need review' }}</small></span><span class="table-amount">{{ money(item.amount, item.currency) }}</span><span class="compliance-pill pill-warning"><span></span>{{ formatStatus(item.complianceStatus) }}</span></div> }</div> }</section>
        <footer class="page-footer"><span>Cloud spend, made clearer.</span><span><span class="footer-live"></span>Last updated {{ lastUpdated() | date:'shortTime' }}</span><a href="https://docs.spring.io/spring-boot/index.html" target="_blank" rel="noreferrer">Help & support <span>↗</span></a></footer>
        }
        </main></div></div>
  `,
})
export class AppComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  readonly apiBase = (window as Window & { CLOUDOPTIMA_API_URL?: string }).CLOUDOPTIMA_API_URL ?? '/api/cost';
  readonly reportUrl = `${this.apiBase}/allocations`;
  readonly period = signal<Period>('30');
  readonly groupBy = signal('TEAM');
  readonly summary = signal<Summary | null>(null);
  readonly trends = signal<Trends | null>(null);
  readonly compliance = signal<Compliance | null>(null);
  readonly centers = signal<Center[]>([]);
  readonly allocations = signal<Allocation[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly lastUpdated = signal(new Date());
  readonly search = signal('');
  readonly providerFilter = signal('');
  readonly teamFilter = signal('');
  readonly activeTab = signal<'overview' | 'ingestion' | 'analytics' | 'agent'>(
    window.location.hash === '#analytics' ? 'analytics' : (window.location.hash === '#ingestion' ? 'ingestion' : (window.location.hash === '#agent' ? 'agent' : 'overview'))
  );
  readonly showFilters = signal(false);
  readonly menuOpen = signal(false);
  ngOnInit(): void { timer(0, 15000).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => { if (this.activeTab() === 'overview') this.loadDashboard(); }); }
  switchTab(tab: 'overview' | 'ingestion' | 'analytics' | 'agent', event?: Event): void {
    if (event) event.preventDefault();
    this.activeTab.set(tab);
    window.location.hash = tab;
    this.menuOpen.set(false);
    if (tab === 'overview') this.loadDashboard();
  }
  toggleMenu(): void { this.menuOpen.update(value => !value); }
  toggleFilters(): void { this.showFilters.update(value => !value); }

  loadDashboard(): void {
    this.loading.set(true); this.error.set('');
    const end = new Date(); end.setHours(23, 59, 59, 999); const start = new Date(); start.setDate(start.getDate() - Number(this.period())); start.setHours(0, 0, 0, 0);
    forkJoin({
      allocations: this.http.get<ApiAllocation[]>(`${this.apiBase}/allocations`).pipe(catchError(() => of([]))),
      centers: this.http.get<Center[]>(`${this.apiBase}/v2/centers`).pipe(catchError(() => of([]))),
      budgets: this.http.get<ApiBudget[]>(`${this.apiBase}/budgets`).pipe(catchError(() => of([])))
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: data => {
      const rows = data.allocations.map((row, idx) => ({
        allocationId: row.allocationId ?? row.id ?? idx + 1,
        periodStart: row.periodStart ?? row.allocatedAt ?? new Date().toISOString(),
        externalResourceId: row.externalResourceId ?? row.resourceId ?? 'unknown',
        provider: row.provider,
        resourceType: row.resourceType,
        team: row.team,
        product: row.product,
        environment: row.environment,
        costCenterCode: row.costCenterCode ?? row.costCenter ?? 'UNALLOCATED',
        allocatedAmount: Number(row.allocatedAmount ?? row.allocatedCost ?? 0),
        currency: row.currency || 'USD',
        complianceStatus: row.complianceStatus ?? (row.untaggedFallback ? 'UNTAGGED' : 'COMPLIANT'),
        allocationSource: row.allocationSource ?? row.allocationRule ?? 'DIRECT_TAG'
      }));
      const inPeriod = rows.filter(row => {
        const ts = Date.parse(row.periodStart);
        return Number.isNaN(ts) || (ts >= start.getTime() && ts <= end.getTime());
      });
      this.allocations.set(inPeriod);
      const mappedCenters = data.centers.length
        ? data.centers
        : data.budgets.map(budget => ({ code: `CC-${budget.team.toUpperCase().replaceAll('-', '_')}`, name: budget.team, department: budget.team, owner: '', monthlyBudget: budget.monthlyBudget, currency: budget.currency || 'USD' }));
      this.centers.set(mappedCenters);
      this.rebuildDashboard(); this.loading.set(false); this.lastUpdated.set(new Date());
    }, error: (err: unknown) => { this.error.set(this.describeApiError(err)); this.loading.set(false); } });
  }
  private rebuildDashboard(): void {
    const rows = this.allocations(); const total = rows.reduce((sum, row) => sum + row.allocatedAmount, 0);
    const field: Record<string, keyof Allocation> = { TEAM: 'team', PRODUCT: 'product', ENVIRONMENT: 'environment', COST_CENTER: 'costCenterCode', PROVIDER: 'provider' };
    const grouped = new Map<string, Allocation[]>();
    rows.forEach(row => { const key = String(row[field[this.groupBy()] ?? 'team'] || 'Unassigned'); grouped.set(key, [...(grouped.get(key) ?? []), row]); });
    const budgets = new Map(this.centers().map(center => [center.name, center.monthlyBudget]));
    this.summary.set({ groupBy: this.groupBy(), grandTotal: total, currency: rows[0]?.currency || 'USD', breakdown: [...grouped].map(([key, items]) => { const amount = items.reduce((sum, row) => sum + row.allocatedAmount, 0); const budget = this.groupBy() === 'TEAM' ? budgets.get(key) ?? null : null; return { key, totalAllocatedAmount: amount, percentageOfTotal: total ? amount / total * 100 : 0, allocationCount: items.length, monthlyBudget: budget, budgetUtilizationPercent: budget ? amount / budget * 100 : null }; }).sort((a, b) => b.totalAllocatedAmount - a.totalAllocatedAmount) });
    const points = new Map<string, Allocation[]>(); rows.forEach(row => { const date = new Date(row.periodStart); const key = this.period() === '365' ? `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}` : date.toISOString().slice(0, 10); points.set(key, [...(points.get(key) ?? []), row]); });
    const trendPoints = [...points].sort(([a], [b]) => a.localeCompare(b)).map(([bucket, items]) => ({ bucket, totalAllocatedAmount: items.reduce((sum, row) => sum + row.allocatedAmount, 0), allocationCount: items.length }));
    this.trends.set({ granularity: this.period() === '365' ? 'MONTHLY' : 'DAILY', grandTotal: total, currency: rows[0]?.currency || 'USD', points: trendPoints });
    const missing = rows.filter(row => row.complianceStatus !== 'COMPLIANT'); const spend = missing.reduce((sum, row) => sum + row.allocatedAmount, 0);
    this.compliance.set({ totalRecords: rows.length, compliantRecords: rows.length - missing.length, partiallyTaggedRecords: 0, untaggedRecords: missing.length, complianceRatePercent: rows.length ? (rows.length - missing.length) / rows.length * 100 : 100, totalSpend: total, compliantSpend: total - spend, nonCompliantSpend: spend, nonCompliantItems: missing.map(row => ({ externalResourceId: row.externalResourceId, provider: row.provider, amount: row.allocatedAmount, currency: row.currency, complianceStatus: row.complianceStatus, missingRequiredTags: ['team', 'product', 'environment'] })) });
  }
  private describeApiError(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      if (error.error instanceof SyntaxError || error.message.includes('during parsing')) {
        return 'The request returned HTML instead of API JSON. Stop the Angular dev server and restart it from the frontend folder with npm start so the /api proxy is loaded.';
      }
      if (error.status === 0) return 'Cannot reach the API gateway. Start Eureka, the cost service, and the gateway, then restart npm start so the /api proxy is applied.';
      const body = typeof error.error === 'string' ? error.error : error.error?.message || error.error?.error || '';
      if (typeof body === 'string' && /<!doctype html|<html/i.test(body)) return `The API returned an HTML page (HTTP ${error.status}). Check that localhost:8090 is the Spring gateway and that the cost service is registered in Eureka.`;
      return body || `The API returned HTTP ${error.status} ${error.statusText}.`;
    }
    return error instanceof Error ? error.message : 'The cost service could not be reached.';
  }
  loadSummary(): void { this.rebuildDashboard(); }
  get totalSpend(): () => number { return () => this.summary()?.grandTotal ?? this.trends()?.grandTotal ?? 0; }
  get totalBudget(): () => number { return () => this.centers().reduce((sum, center) => sum + (Number(center.monthlyBudget) || 0), 0); }
  get budgetUtilization(): () => number { return () => this.totalBudget() ? Math.round(this.totalSpend() / this.totalBudget() * 100) : 0; }
  get complianceRate(): () => number { return () => Math.round(this.compliance()?.complianceRatePercent ?? 100); }
  get allocationCount(): () => number { return () => this.summary()?.breakdown.reduce((sum, item) => sum + item.allocationCount, 0) ?? 0; }
  get trendPoints(): () => TrendPoint[] { return () => this.trends()?.points ?? []; }
  get periodLabel(): () => string { return () => this.period() === '365' ? 'in the last 12 months' : `in the last ${this.period()} days`; }
  get groupLabel(): () => string { return () => ({ TEAM: 'team', PRODUCT: 'product', ENVIRONMENT: 'environment', COST_CENTER: 'cost center', PROVIDER: 'provider' }[this.groupBy()] ?? 'team'); }
  get axisMax(): () => number { return () => { const max = Math.max(0, ...this.trendPoints().map(point => point.totalAllocatedAmount)); return max ? Math.ceil(max / 100) * 100 : 100; }; }
  get firstBucket(): () => string { return () => this.trendPoints()[0]?.bucket ?? '—'; }
  get middleBucket(): () => string { return () => this.trendPoints()[Math.floor(this.trendPoints().length / 2)]?.bucket ?? '—'; }
  get lastBucket(): () => string { return () => { const pts = this.trendPoints(); return pts.length ? pts[pts.length - 1].bucket : '—'; }; }
  get latestX(): () => number { return () => this.trendPoints().length <= 1 ? 680 : 680; }
  get latestY(): () => number { return () => { const points = this.trendPoints(); return points.length ? 176 - (points[points.length - 1].totalAllocatedAmount / this.axisMax()) * 156 - 10 : 166; }; }
  get chartLinePath(): () => string { return () => { const points = this.trendPoints(); if (!points.length) return ''; if (points.length === 1) return `M 0 ${this.latestY()} L 680 ${this.latestY()}`; return points.map((point, index) => ` ${index ? 'L' : 'M'} ${(index / (points.length - 1)) * 680} ${176 - (point.totalAllocatedAmount / this.axisMax()) * 156 - 10}`).join(''); }; }
  get chartAreaPath(): () => string { return () => this.chartLinePath() ? `${this.chartLinePath()} L 680 176 L 0 176 Z` : ''; }
  get donutGradient(): () => string { return () => { const rate = this.complianceRate(); return `conic-gradient(#12a77c 0% ${rate}%, #f0b84b ${rate}% 100%)`; }; }
  get filteredAllocations(): () => Allocation[] { return () => { const query = this.search().trim().toLowerCase(); return this.allocations().filter(row => (!query || [row.externalResourceId, row.team, row.product, row.costCenterCode].some(value => value?.toLowerCase().includes(query))) && (!this.providerFilter() || row.provider === this.providerFilter()) && (!this.teamFilter().trim() || row.team?.toLowerCase().includes(this.teamFilter().trim().toLowerCase()))); }; }
  get recentAllocations(): () => Allocation[] { return () => this.filteredAllocations().slice().sort((a, b) => Date.parse(b.periodStart) - Date.parse(a.periodStart) || b.allocationId - a.allocationId).slice(0, 8); }
  money(value: number | null | undefined, currency = this.summary()?.currency ?? 'USD'): string { return new Intl.NumberFormat('en-US', { style: 'currency', currency: currency || 'USD', maximumFractionDigits: 0 }).format(value ?? 0); }
  barWidth(value: number): number { return value > 0 ? Math.max(2, value) : 0; }
  centerSpent(center: Center): number { return this.allocations().filter(allocation => allocation.costCenterCode?.toLowerCase() === center.code.toLowerCase()).reduce((sum, allocation) => sum + allocation.allocatedAmount, 0); }
  centerUtilization(center: Center): number { return center.monthlyBudget ? this.centerSpent(center) / center.monthlyBudget * 100 : 0; }
  progressWidth(value: number): number { return Math.min(100, Math.max(2, value)); }
  formatSource(source: string): string { return source === 'RULE_MATCH' ? 'Rule based' : source === 'SHARED_SPLIT' ? 'Shared split' : source === 'TAG_MATCH' ? 'Tag matched' : source || 'Allocated'; }
  formatStatus(status: string): string { return status === 'COMPLIANT' ? 'Compliant' : status === 'PARTIALLY_TAGGED' ? 'Partial tags' : 'Missing tags'; }
  clearFilters(): void { this.search.set(''); this.providerFilter.set(''); this.teamFilter.set(''); }
  exportReport(): void { const columns = ['resource', 'provider', 'team', 'product', 'environment', 'cost center', 'allocated cost', 'currency', 'date']; const csv = [columns, ...this.allocations().map(row => [row.externalResourceId, row.provider, row.team, row.product, row.environment, row.costCenterCode, row.allocatedAmount, row.currency, row.periodStart])].map(line => line.map(value => `"${String(value ?? '').replaceAll('"', '""')}"`).join(',')).join('\r\n'); const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' })); const link = document.createElement('a'); link.href = url; link.download = 'cloudoptima-allocations.csv'; link.click(); URL.revokeObjectURL(url); }
}
