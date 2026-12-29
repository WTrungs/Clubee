import { defineConfig, devices } from '@playwright/test'

export default defineConfig({
  testDir: 'e2eServer',
  outputDir: 'test-results/server',
  fullyParallel: true,
  workers: 3,
  reporter: 'list',
  timeout: 120_000,
  use: {
    ...devices['Desktop Chrome'],
    baseURL: process.env.PLAYWRIGHT_BASE_URL ?? 'http://localhost:5173',
    locale: 'vi-VN',
    timezoneId: 'Asia/Ho_Chi_Minh',
    viewport: { width: 1440, height: 900 },
  },
})
