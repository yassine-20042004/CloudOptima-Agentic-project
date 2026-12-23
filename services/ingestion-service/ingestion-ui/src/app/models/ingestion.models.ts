export type CloudProvider = 'AWS' | 'AZURE';

export type ResourceType =
  | 'COMPUTE_VM'
  | 'GPU_INSTANCE'
  | 'STORAGE_DISK'
  | 'DATABASE'
  | 'KUBERNETES_NODE'
  | 'ELASTIC_IP'
  | 'SNAPSHOT';

export interface NormalizedResourceRecord {
  id: number;
  externalResourceId: string;
  provider: CloudProvider;
  resourceType: ResourceType | string;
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
  attached: boolean;
  idempotencyKey: string;
  checkpointToken: string;
  collectedAt: string;
}

export interface IngestionCheckpoint {
  id: number;
  provider: CloudProvider;
  accountId: string;
  lastCheckpointToken: string;
  totalRecordsIngested: number;
  lastSuccessAt: string;
  status: string;
}

export interface IngestionCollectionHistory {
  id: number;
  collectedAt: string;
  provider: string;
  accountId: string;
  resourceCount: number;
  status: 'SUCCESS' | 'FAILED' | string;
  errorMessage: string | null;
}

export interface IngestionSummaryResponse {
  totalNormalizedRecords: number;
  activeCheckpoints: number;
  totalIngestedCostUsd: number;
  recordsByProvider: Record<string, number>;
  message: string;
}

export interface CollectResponse {
  status: string;
  count?: number;
  records?: NormalizedResourceRecord[];
  provider?: string;
  accountId?: string;
}

export interface AutoCollectConfig {
  enabled: boolean;
  intervalMinutes: number;
  awsAccountId?: string;
  azureAccountId?: string;
  lastAutoCollectAt?: string | null;
  nextScheduledAt?: string | null;
}

// "Peu utilisé" (CPU < 10 %) s'applique UNIQUEMENT aux serveurs, GPU et bases de données.
export const LOW_CPU_ELIGIBLE_TYPES: ReadonlySet<string> = new Set([
  'COMPUTE_VM',
  'GPU_INSTANCE',
  'DATABASE'
]);

const NON_CPU_TYPES: ReadonlySet<string> = new Set([
  'STORAGE_DISK',
  'SNAPSHOT',
  'ELASTIC_IP'
]);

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

export function isCpuTrackedType(resourceType: string): boolean {
  return !NON_CPU_TYPES.has(resourceType);
}

export function isLowCpuResource(record: Pick<NormalizedResourceRecord, 'resourceType' | 'cpuUtilization'>): boolean {
  if (!LOW_CPU_ELIGIBLE_TYPES.has(record.resourceType)) {
    return false;
  }
  return Number(record.cpuUtilization ?? 0) < 10;
}

export function isUnattachedResource(record: Pick<NormalizedResourceRecord, 'attached'>): boolean {
  return record.attached === false;
}

export function translateType(type: string): string {
  return TYPE_LABELS[type] ?? type ?? 'Ressource';
}

export function translateState(state: string): string {
  const key = String(state || 'unknown').toLowerCase();
  return STATE_LABELS[key] ?? state ?? 'Inconnu';
}

export function translateEnv(env: string): string {
  const key = String(env || 'unknown').toLowerCase();
  return ENV_LABELS[key] ?? env ?? 'Non défini';
}

export function translateOwner(owner: string): string {
  if (!owner || owner === 'unassigned') {
    return 'non assigné';
  }
  return owner;
}

export function translateUnit(unit: string): string {
  return UNIT_LABELS[unit] ?? unit ?? '';
}

export function shortResourceId(id: string): string {
  if (!id) return '—';
  if (id.length <= 42) return id;
  const parts = id.split('/');
  return parts[parts.length - 1] || id;
}

export function formatCurrencyFr(amount: number | null | undefined, currency = 'USD'): string {
  return new Intl.NumberFormat('fr-FR', {
    style: 'currency',
    currency: currency || 'USD',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  }).format(Number(amount ?? 0));
}

export function formatDateTimeFr(iso: string | null | undefined): string {
  if (!iso) return 'Aucune collecte';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat('fr-FR', {
    dateStyle: 'short',
    timeStyle: 'medium'
  }).format(date);
}

export function getCurrentUtcMonthLabel(): string {
  const now = new Date();
  return `${now.getUTCFullYear()}-${String(now.getUTCMonth() + 1).padStart(2, '0')}`;
}

function escapeCsvCell(value: unknown): string {
  const str = String(value ?? '');
  if (/[;"\n\r]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
}

export function buildResourcesCsv(records: NormalizedResourceRecord[]): string {
  const headers = [
    'ID Ressource',
    'Cloud',
    'Type',
    'État',
    'Équipe',
    'Produit',
    'Environnement',
    'Propriétaire',
    'Région',
    'CPU (%)',
    'RAM (%)',
    'Stockage (Go)',
    'Usage',
    'Unité',
    'Attaché',
    'Alerte',
    'Coût mensuel',
    'Devise',
    'Date collecte'
  ];

  const rows = records.map(r => {
    const alerts: string[] = [];
    if (isLowCpuResource(r)) alerts.push('Peu utilisé');
    if (isUnattachedResource(r)) alerts.push('Non attaché');

    return [
      r.externalResourceId,
      r.provider,
      translateType(r.resourceType),
      translateState(r.resourceState),
      r.teamTag || 'non-assigné',
      r.productTag || '',
      translateEnv(r.environmentTag),
      translateOwner(r.owner),
      r.region,
      Number(r.cpuUtilization ?? 0).toFixed(1),
      Number(r.memoryUtilization ?? 0).toFixed(1),
      Number(r.storageGb ?? 0).toFixed(0),
      Number(r.usageQuantity ?? 0).toFixed(0),
      translateUnit(r.usageUnit),
      r.attached ? 'Oui' : 'Non',
      alerts.join(' / ') || 'OK',
      Number(r.billingAmount ?? 0).toFixed(2),
      r.currency || 'USD',
      r.collectedAt || ''
    ].map(escapeCsvCell).join(';');
  });

  return '\uFEFF' + [headers.map(escapeCsvCell).join(';'), ...rows].join('\r\n');
}
