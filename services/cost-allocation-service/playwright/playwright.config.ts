import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './tests',
  fullyParallel: false,
  workers: 1,
  timeout: 30_000,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.COST_ALLOCATION_BASE_URL || 'http://127.0.0.1:8082',
    trace: 'retain-on-failure',
  },
});
