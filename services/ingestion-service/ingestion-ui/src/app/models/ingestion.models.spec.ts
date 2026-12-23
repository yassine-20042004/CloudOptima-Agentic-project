import {
  buildResourcesCsv,
  isLowCpuResource,
  isUnattachedResource,
  NormalizedResourceRecord,
  translateEnv,
  translateState,
  translateType
} from './ingestion.models';

describe('ingestion.models', () => {
  it('marks "Peu utilisé" only for servers, GPU and databases with CPU < 10%', () => {
    expect(isLowCpuResource({ resourceType: 'COMPUTE_VM', cpuUtilization: 5.2 })).toBe(true);
    expect(isLowCpuResource({ resourceType: 'GPU_INSTANCE', cpuUtilization: 3.1 })).toBe(true);
    expect(isLowCpuResource({ resourceType: 'DATABASE', cpuUtilization: 8.9 })).toBe(true);

    // >= 10 % -> non
    expect(isLowCpuResource({ resourceType: 'COMPUTE_VM', cpuUtilization: 10.0 })).toBe(false);
    expect(isLowCpuResource({ resourceType: 'DATABASE', cpuUtilization: 42.0 })).toBe(false);

    // Disques, IP, snapshots, K8s -> jamais "Peu utilisé"
    expect(isLowCpuResource({ resourceType: 'STORAGE_DISK', cpuUtilization: 0 })).toBe(false);
    expect(isLowCpuResource({ resourceType: 'ELASTIC_IP', cpuUtilization: 0 })).toBe(false);
    expect(isLowCpuResource({ resourceType: 'SNAPSHOT', cpuUtilization: 0 })).toBe(false);
    expect(isLowCpuResource({ resourceType: 'KUBERNETES_NODE', cpuUtilization: 4.0 })).toBe(false);
  });

  it('marks "Non attaché" only when attached is false', () => {
    expect(isUnattachedResource({ attached: false })).toBe(true);
    expect(isUnattachedResource({ attached: true })).toBe(false);
  });

  it('translates labels to French and builds valid UTF-8 CSV', () => {
    expect(translateType('STORAGE_DISK')).toBe('Disque de stockage');
    expect(translateState('deallocated')).toBe('Désallouée');
    expect(translateEnv('staging')).toBe('Pré-prod');

    const records: NormalizedResourceRecord[] = [
      {
        id: 1,
        externalResourceId: 'vol-001',
        provider: 'AWS',
        resourceType: 'STORAGE_DISK',
        region: 'eu-west-3',
        owner: 'data-ops',
        teamTag: 'data-platform',
        productTag: 'lake',
        environmentTag: 'dev',
        resourceState: 'available',
        billingAmount: 89.5,
        currency: 'USD',
        usageQuantity: 800,
        usageUnit: 'GB-Mo',
        cpuUtilization: 0,
        memoryUtilization: 0,
        storageGb: 800,
        attached: false,
        idempotencyKey: 'abc',
        checkpointToken: 'chk-1',
        collectedAt: '2026-12-23T00:00:00Z'
      }
    ];

    const csv = buildResourcesCsv(records);
    expect(csv.startsWith('\uFEFF')).toBe(true);
    expect(csv).toContain('vol-001');
    expect(csv).toContain('Disque de stockage');
    expect(csv).toContain('Non attaché');
    expect(csv).not.toContain('Peu utilisé');
  });
});
