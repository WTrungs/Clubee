import { expect, test as base, type Browser, type Page, type PlaywrightWorkerArgs } from '@playwright/test'
import { loginAs } from './helpers.ts'

type Playwright = PlaywrightWorkerArgs['playwright']

export type Account = { email: string; password: string; fullName: string; studentId: string }
export type Club = { id: string; name: string; shortName: string }
export type Member = Account & { id: string; membershipId: string; departmentId: string }

export function newAccount(): Account {
  const id = crypto.randomUUID().replaceAll('-', '')
  return { email: `e2e.${id}@demo.test`, password: `E2e-${crypto.randomUUID()}!`, fullName: 'Bạn Kiểm Thử', studentId: `E2E${id.slice(0, 17)}` }
}

export async function registerAccount(page: Page, account: Account): Promise<void> {
  await page.goto('/register')
  await page.getByRole('textbox', { name: 'Họ và tên' }).fill(account.fullName)
  await page.getByRole('textbox', { name: 'Email' }).fill(account.email)
  await page.getByRole('textbox', { name: 'MSSV' }).fill(account.studentId)
  await page.getByRole('combobox', { name: 'Khoa' }).selectOption({ label: 'Công nghệ phần mềm' })
  await page.getByRole('combobox', { name: 'Lớp' }).selectOption('KTPM2024.1')
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(account.password)
  await page.getByRole('textbox', { name: 'Nhập lại mật khẩu' }).fill(account.password)
  await page.getByRole('button', { name: 'Đăng ký' }).click()
  await expect(page.getByRole('heading', { name: 'Kiểm tra hộp thư của bạn' })).toBeVisible()
}

export async function apiWrite<T>(page: Page, path: string, body: unknown, method: 'POST' | 'PUT' | 'PATCH' = 'POST'): Promise<T> {
  const session = await page.request.get('/api/v1/me')
  expect(session.ok(), `Không có phiên E2E hợp lệ: HTTP ${session.status()}`).toBe(true)
  const csrf = (await page.context().cookies()).find((cookie) => cookie.name === 'XSRF-TOKEN')
  if (!csrf) throw new Error('Không có cookie CSRF để tạo dữ liệu E2E')
  const response = await page.request.fetch(`/api/v1${path}`, {
    method,
    headers: { 'X-XSRF-TOKEN': decodeURIComponent(csrf.value) },
    data: body,
  })
  expect(response.ok(), `Không tạo được dữ liệu E2E tại ${path}: HTTP ${response.status()}`).toBe(true)
  if (response.status() === 204) return undefined as T
  return await response.json() as T
}

export async function createClub(page: Page): Promise<Club> {
  const id = crypto.randomUUID().replaceAll('-', '')
  return apiWrite<Club>(page, '/clubs', {
    name: `CLB Kiểm thử ${id}`,
    shortName: `E${id.slice(0, 8)}`,
    field: 'Nghệ thuật',
    description: 'Câu lạc bộ dành cho kiểm thử tự động.',
  })
}

export async function createVerifiedAccount(browser: Browser, baseURL: string | undefined, playwright: Playwright): Promise<Account & { id: string }> {
  const context = await browser.newContext({ baseURL })
  try {
    const page = await context.newPage()
    const account = newAccount()
    account.fullName = `Bạn Ứng Viên ${crypto.randomUUID().slice(0, 8)}`
    await registerAccount(page, account)
    await page.goto(await mailLink(playwright, account.email, 'verify-email'))
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Đã xác thực email' })).toBeVisible()
    await loginAs(page, account.email, account.password)
    const me = await page.request.get('/api/v1/me')
    expect(me.ok()).toBe(true)
    const identity = await me.json() as { id: string }
    return { ...account, id: identity.id }
  } finally {
    await context.close()
  }
}

export async function createJoinRequest(browser: Browser, baseURL: string | undefined, playwright: Playwright, club: Club): Promise<Account & { id: string; membershipId: string }> {
  const account = await createVerifiedAccount(browser, baseURL, playwright)
  const context = await browser.newContext({ baseURL })
  try {
    const page = await context.newPage()
    await loginAs(page, account.email, account.password)
    const request = await apiWrite<{ membershipId: string }>(page, `/clubs/${club.id}/join-requests`, {
      introduction: 'Mình muốn tham gia câu lạc bộ kiểm thử.', invitationToken: null,
    })
    return { ...account, membershipId: request.membershipId }
  } finally {
    await context.close()
  }
}

export async function assignDepartmentHead(page: Page, club: Club, member: Member): Promise<void> {
  const response = await page.request.get(`/api/v1/clubs/${club.id}`)
  expect(response.ok(), `Không đọc được nhiệm kỳ CLB: HTTP ${response.status()}`).toBe(true)
  const detail = await response.json() as { currentTerm: { startOn: string; endOn: string } | null }
  if (!detail.currentTerm) throw new Error('CLB kiểm thử chưa có nhiệm kỳ hiện hành')
  await apiWrite(page, `/clubs/${club.id}/positions`, {
    userId: member.id, role: 'DEPARTMENT_HEAD', roleId: null, scopeId: member.departmentId,
    startOn: detail.currentTerm.startOn, endOn: detail.currentTerm.endOn,
  })
}

export async function mailLink(playwright: Playwright, email: string, path: 'verify-email' | 'reset-password', excludeLink?: string): Promise<string> {
  const mailpitUrl = process.env.E2E_MAILPIT_URL
  if (!mailpitUrl) throw new Error('Cần đặt E2E_MAILPIT_URL để đọc thư E2E')
  const mailbox = await playwright.request.newContext({ baseURL: mailpitUrl })
  try {
    let link = ''
    await expect.poll(async () => {
      const response = await mailbox.get('/api/v1/search', { params: { query: `to:${email}` } })
      if (!response.ok()) return false
      const data = await response.json() as { messages?: { ID: string }[] }
      for (const item of data.messages ?? []) {
        const messageResponse = await mailbox.get(`/api/v1/message/${encodeURIComponent(item.ID)}`)
        if (!messageResponse.ok()) continue
        const message = await messageResponse.json() as { Text: string }
        const url = message.Text.match(new RegExp(`https?://[^\\s]+/${path}\\?token=[^\\s]+`))
        if (url) {
          const parsed = new URL(url[0])
          const candidate = `${parsed.pathname}${parsed.search}`
          if (candidate === excludeLink) continue
          link = candidate
          return true
        }
      }
      return false
    }, { timeout: 30_000, message: 'Không nhận được thư E2E tương ứng' }).toBe(true)
    return link
  } finally {
    await mailbox.dispose()
  }
}

async function enrollMember(browser: Browser, baseURL: string | undefined, page: Page, playwright: Playwright, club: Club, departmentId: string): Promise<Member> {
  const context = await browser.newContext({ baseURL })
  try {
    const memberPage = await context.newPage()
    const member = newAccount()
    member.fullName = `Bạn Thành Viên ${crypto.randomUUID().slice(0, 8)}`
    await registerAccount(memberPage, member)
    await memberPage.goto(await mailLink(playwright, member.email, 'verify-email'))
    await memberPage.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(memberPage.getByRole('heading', { name: 'Đã xác thực email' })).toBeVisible()
    await loginAs(memberPage, member.email, member.password)
    const me = await memberPage.request.get('/api/v1/me')
    expect(me.ok(), `Không đọc được tài khoản E2E: HTTP ${me.status()}`).toBe(true)
    const identity = await me.json() as { id: string }
    const request = await apiWrite<{ membershipId: string }>(memberPage, `/clubs/${club.id}/join-requests`, {
      introduction: 'Mình muốn tham gia câu lạc bộ kiểm thử.', invitationToken: null,
    })
    const response = await page.request.get(`/api/v1/clubs/${club.id}/join-requests`)
    expect(response.ok(), `Không đọc được yêu cầu gia nhập: HTTP ${response.status()}`).toBe(true)
    const requests = await response.json() as { content: { membershipId: string; version: number }[] }
    const pending = requests.content.find((item) => item.membershipId === request.membershipId)
    if (!pending) throw new Error('Không tìm thấy yêu cầu gia nhập vừa tạo')
    await apiWrite(page, `/clubs/${club.id}/members/${request.membershipId}/transitions`, {
      action: 'APPROVE_ACTIVE', version: pending.version, departmentId, reason: null,
    })
    return { ...member, id: identity.id, membershipId: request.membershipId, departmentId }
  } finally {
    await context.close()
  }
}

export const test = base.extend<{ account: Account; club: Club; member: Member; secondMember: Member; otherDepartmentMember: Member }>({
  account: async ({ page, playwright }, provideFixture) => {
    const account = newAccount()
    await registerAccount(page, account)

    await page.goto(await mailLink(playwright, account.email, 'verify-email'))
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Đã xác thực email' })).toBeVisible()
    await provideFixture(account)
  },
  club: async ({ page, account }, provideFixture) => {
    await loginAs(page, account.email, account.password)
    const club = await createClub(page)
    await page.goto(`/clubs/${club.id}`)
    await expect(page.getByRole('heading', { name: club.name, level: 1 })).toBeVisible()
    await provideFixture(club)
  },
  member: async ({ browser, baseURL, page, playwright, club }, provideFixture) => {
    const department = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/departments`, {
      name: 'Kiểm thử', description: 'Ban dành cho kiểm thử tự động.',
    })
    await provideFixture(await enrollMember(browser, baseURL, page, playwright, club, department.id))
  },
  secondMember: async ({ browser, baseURL, page, playwright, club, member }, provideFixture) => {
    await provideFixture(await enrollMember(browser, baseURL, page, playwright, club, member.departmentId))
  },
  otherDepartmentMember: async ({ browser, baseURL, page, playwright, club }, provideFixture) => {
    const department = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/departments`, {
      name: 'Hậu cần', description: 'Ban thứ hai dành cho kiểm thử.',
    })
    await provideFixture(await enrollMember(browser, baseURL, page, playwright, club, department.id))
  },
})

export { expect } from '@playwright/test'
