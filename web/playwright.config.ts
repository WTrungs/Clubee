import { defineConfig, devices } from '@playwright/test'

const baseURL = process.env.PLAYWRIGHT_BASE_URL ?? 'http://localhost:5173'
const realApiSpecs = ['authFlow', 'realAccountFlow', 'registerFlow', 'emailVerificationFlow', 'profileFlow', 'landingFlow', 'visualCheck', 'scanFlow', 'adminFlow', 'clubFlow', 'reportFlow', 'auditFlow', 'contributionFlow', 'newsFlow', 'memberSelfFlow', 'eventReportFlow', 'calendarFlow', 'myActivityFlow', 'realInvitationFlow', 'financeReportFlow', 'realAssetFlow', 'sessionSeriesFlow', 'sessionRegistrationFlow', 'absenceFlow', 'realAttendanceFlow', 'realOrgFlow', 'realPublicDirectoryFlow', 'realNavigationFlow', 'realNotificationFlow', 'realGuestRegistrationFlow', 'realTermArchiveFlow', 'realMemberFlow', 'realTaskFlow', 'realEventFlow', 'realTermFlow', 'realRecruitmentFlow'].map((name) => `**/${name}.spec.ts`)

realApiSpecs.push('**/realAttendanceEditFlow.spec.ts')
realApiSpecs.push('**/realAdvanceFlow.spec.ts')
realApiSpecs.push('**/realDuesFlow.spec.ts')
realApiSpecs.push('**/realFinanceFlow.spec.ts')
realApiSpecs.push('**/realDocumentFlow.spec.ts')
realApiSpecs.push('**/realRoleFlow.spec.ts')
realApiSpecs.push('**/realInterviewFlow.spec.ts')
realApiSpecs.push('**/realEventStaffFlow.spec.ts')
realApiSpecs.push('**/realPresidencyTransferFlow.spec.ts')
realApiSpecs.push('**/realHandoverFlow.spec.ts')

export default defineConfig({
  testDir: 'e2e',
  testMatch: process.env.E2E_REAL_API === 'true' ? realApiSpecs : '**/*.spec.ts',
  testIgnore: process.env.E2E_REAL_API === 'true' ? undefined : realApiSpecs,
  outputDir: 'test-results/playwright',
  fullyParallel: true,
  reporter: 'list',
  timeout: process.env.E2E_REAL_API === 'true' ? 180_000 : 60_000,
  use: {
    baseURL,
    locale: 'vi-VN',
    timezoneId: 'Asia/Ho_Chi_Minh',
  },
  webServer: process.env.PLAYWRIGHT_BASE_URL ? undefined : {
    command: 'npm run dev -- --port 5173 --strictPort',
    url: 'http://localhost:5173',
    env: {
      VITE_API_BASE_URL: '/api/v1',
    },
    reuseExistingServer: false,
    timeout: 120_000,
  },
  projects: [
    {
      name: 'mobile360',
      use: { ...devices['Desktop Chrome'], viewport: { width: 360, height: 780 }, isMobile: true, hasTouch: true, deviceScaleFactor: 2 },
    },
    {
      name: 'desktop1440',
      use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 } },
    },
  ],
})
