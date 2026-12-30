import { expect, test, type APIRequestContext } from '@playwright/test';
import { randomUUID } from 'node:crypto';

const api = '/api/cost/v2';
const unique = () => randomUUID().replace(/-/g, '');

function record(id: string, tags: Record<string, string> = {}) {
  return {
    idempotencyKey: `pw-${id}`,
    externalResourceId: `pw-${id}`,
    provider: 'AWS',
    resourceType: 'EC2',
    region: 'eu-west-1',
    periodStart: '2026-01-01T00:00:00Z',
    periodEnd: '2026-01-02T00:00:00Z',
    amount: 123.45,
    currency: 'USD',
    billingCategory: 'Compute',
    tags,
  };
}

async function ingest(request: APIRequestContext, data: ReturnType<typeof record>) {
  const response = await request.post(`${api}/records`, { data });
  expect(response.status(), await response.text()).toBe(201);
  return response.json();
}

test('allocates tagged costs and returns them through team filters', async ({ request }) => {
  const id = unique();
  const team = `team-${id}`;
  const result = await ingest(request, record(id, {
    Team: team, Product: 'Checkout', Environment: 'Production', 'cost-center': 'CC-CHECKOUT',
  }));
  expect(result).toMatchObject({ processedRecords: 1, newlyCreatedRecords: 1, skippedDuplicates: 0, generatedAllocations: 1 });
  expect(result.allocations[0]).toMatchObject({
    externalResourceId: `pw-${id}`, team, product: 'checkout', environment: 'prod',
    costCenterCode: 'CC-CHECKOUT', allocatedAmount: 123.45, allocationPercentage: 100,
    allocationSource: 'DIRECT_TAG', complianceStatus: 'COMPLIANT',
  });
  const response = await request.get(`${api}/allocations`, { params: { team } });
  expect(response.ok()).toBeTruthy();
  const lines = await response.json();
  expect(lines).toHaveLength(1);
  expect(lines[0].costRecordId).toBe(result.allocations[0].costRecordId);
});

test('skips duplicates within a batch and on retry', async ({ request }) => {
  const data = record(unique(), { team: `team-${unique()}`, environment: 'dev', product: 'billing' });
  const response = await request.post(`${api}/records/batch`, { data: { records: [data, data] } });
  expect(response.status(), await response.text()).toBe(201);
  expect(await response.json()).toMatchObject({ processedRecords: 2, newlyCreatedRecords: 1, skippedDuplicates: 1, generatedAllocations: 1 });
  const retry = await ingest(request, data);
  expect(retry).toMatchObject({ processedRecords: 1, newlyCreatedRecords: 0, skippedDuplicates: 1, generatedAllocations: 0, allocations: [] });
});

test('splits shared costs and preserves the original amount', async ({ request }) => {
  const id = unique();
  const prefix = `split-${id}`;
  const rule = await request.post(`${api}/rules`, { data: {
    name: `shared-${id}`, strategy: 'SHARED_SPLIT', priority: 1, matchResourcePrefix: prefix,
    splitAllocations: [
      { team: `alpha-${id}`, costCenterCode: 'CC-ALPHA', percentage: 60 },
      { team: `beta-${id}`, costCenterCode: 'CC-BETA', percentage: 40 },
    ],
  } });
  expect(rule.status(), await rule.text()).toBe(201);
  const { id: ruleId } = await rule.json();
  try {
    const result = await ingest(request, { ...record(id), externalResourceId: `${prefix}-resource` });
    expect(result.generatedAllocations).toBe(2);
    expect(result.allocations).toEqual(expect.arrayContaining([
      expect.objectContaining({ team: `alpha-${id}`, allocationSource: 'SHARED_SPLIT', allocatedAmount: 74.07 }),
      expect.objectContaining({ team: `beta-${id}`, allocationSource: 'SHARED_SPLIT', allocatedAmount: 49.38 }),
    ]));
    expect(result.allocations.reduce((sum: number, line: { allocatedAmount: number }) => sum + line.allocatedAmount, 0)).toBeCloseTo(123.45, 4);
  } finally {
    const disabled = await request.put(`${api}/rules/${ruleId}/toggle`, { params: { active: 'false' } });
    expect(disabled.ok()).toBeTruthy();
  }
});

test('validates input and rejects duplicate cost centers', async ({ request }) => {
  const code = `PW-${unique().toUpperCase()}`;
  const center = { code, name: 'Playwright center', department: 'Testing', monthlyBudget: 1000, currency: 'USD' };
  const created = await request.post(`${api}/centers`, { data: center });
  expect(created.status(), await created.text()).toBe(201);
  const duplicate = await request.post(`${api}/centers`, { data: { ...center, code: code.toLowerCase() } });
  expect(duplicate.status()).toBe(409);
  const fetched = await request.get(`${api}/centers/${code}`);
  expect(fetched.ok()).toBeTruthy();
  expect(await fetched.json()).toMatchObject({ code, monthlyBudget: 1000 });
  const invalid = await request.post(`${api}/records`, { data: { ...record(unique()), amount: -1 } });
  expect(invalid.status()).toBe(400);
  const missing = await request.get(`${api}/centers/UNKNOWN-${unique()}`);
  expect(missing.status()).toBe(404);
});

test('rejects invalid split percentages and supports filtered reports', async ({ request }) => {
  const id = unique();
  const invalidRule = await request.post(`${api}/rules`, { data: {
    name: `invalid-${id}`, strategy: 'SHARED_SPLIT',
    splitAllocations: [{ team: 'alpha', costCenterCode: 'CC-ALPHA', percentage: 50 }],
  } });
  expect(invalidRule.status()).toBe(400);
  const team = `team-${id}`;
  await ingest(request, record(id, { team, environment: 'prod', product: 'test' }));
  const report = await request.get(`${api}/reports/export`, { params: { format: 'CSV', team } });
  expect(report.ok()).toBeTruthy();
  expect(report.headers()['content-type']).toContain('text/csv');
  expect(await report.text()).toContain(team);
});
