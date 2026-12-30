import type { Page } from '@playwright/test'
import { apiWrite, expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, loginAs, loginAsAdmin, settleToast } from './helpers.ts'

type TransferRequest = { id: string; clubId: string; requestedBy: string; status: string }

async function openTransferClub(page: Page, viewport: string, scenario: 'transfer' | 'conflict'): Promise<string> {
  await loginAs(page, 'anh.nguyen@demo.test')
  const name = `CLB E2E Chuyển quyền ${viewport} ${scenario}`
  const response = await page.request.get('/api/v1/clubs', { params: { q: name } })
  expect(response.ok()).toBe(true)
  const result = await response.json() as { content: { id: string; name: string }[] }
  const club = result.content.find((item) => item.name === name)
  if (!club) throw new Error(`Không tìm thấy CLB E2E ${name}`)
  await page.goto(`/clubs/${club.id}`)
  await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible()
  return club.id
}

async function submitRequest(page: Page): Promise<TransferRequest> {
  await page.getByRole('button', { name: 'Gửi yêu cầu chuyển quyền' }).click()
  const dialog = page.getByRole('dialog', { name: 'Yêu cầu chuyển quyền chủ nhiệm' })
  await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Khôi phục điều hành CLB kiểm thử')
  const responsePromise = page.waitForResponse((response) => response.request().method() === 'POST' && response.url().endsWith('/presidency-transfer-requests'))
  await dialog.getByRole('button', { name: 'Gửi yêu cầu', exact: true }).click()
  const response = await responsePromise
  expect(response.status()).toBe(201)
  await settleToast(page, 'Đã gửi yêu cầu chuyển quyền chủ nhiệm. Chờ admin xử lý.')
  await expect(dialog).toBeHidden()
  return await response.json() as TransferRequest
}

async function openAdminRequest(page: Page, request: TransferRequest) {
  await loginAsAdmin(page)
  await page.goto('/admin/presidency-transfer-requests')
  const row = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: `CLB: ${request.clubId}` }) })
  await row.getByRole('button', { name: 'Xử lý yêu cầu' }).click()
  const sheet = page.getByRole('dialog', { name: 'Xử lý yêu cầu chuyển quyền' })
  await sheet.getByRole('combobox', { name: 'Chủ nhiệm mới' }).selectOption(request.requestedBy)
  await sheet.getByRole('button', { name: 'Chuyển quyền chủ nhiệm' }).click()
  return { row, sheet, confirm: page.getByRole('dialog', { name: 'Xác nhận chuyển quyền chủ nhiệm' }) }
}

test('thành viên gửi yêu cầu và admin chuyển quyền chủ nhiệm', async ({ page }, testInfo) => {
  const clubId = await openTransferClub(page, testInfo.project.name, 'transfer')
  const request = await submitRequest(page)
  expect(request).toMatchObject({ clubId, status: 'PENDING' })
  const { row, confirm } = await openAdminRequest(page, request)
  await confirm.getByRole('button', { name: 'Xác nhận chuyển quyền' }).click()
  await settleToast(page, 'Đã chuyển quyền chủ nhiệm và thông báo tới toàn CLB.')
  await expect(row).toHaveCount(0)
  await expectNoHorizontalScroll(page)
})

test('chặn yêu cầu khi người giữ quyền đã đăng nhập trong 30 ngày', async ({ page, club }) => {
  await page.goto(`/clubs/${club.id}`)
  await page.getByRole('button', { name: 'Gửi yêu cầu chuyển quyền' }).click()
  const dialog = page.getByRole('dialog', { name: 'Yêu cầu chuyển quyền chủ nhiệm' })
  await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Khôi phục điều hành CLB kiểm thử')
  await dialog.getByRole('button', { name: 'Gửi yêu cầu', exact: true }).click()
  await expect(dialog.getByRole('alert')).toContainText('Chưa đủ điều kiện chuyển quyền')
  await expectNoHorizontalScroll(page)
})

test('admin tải lại khi yêu cầu đã được xử lý ở phiên khác', async ({ page, browser, baseURL }, testInfo) => {
  await openTransferClub(page, testInfo.project.name, 'conflict')
  const request = await submitRequest(page)
  const { row, sheet, confirm } = await openAdminRequest(page, request)
  const otherSession = await browser.newContext({ baseURL })
  try {
    const otherPage = await otherSession.newPage()
    await loginAsAdmin(otherPage)
    const completed = await apiWrite<TransferRequest>(otherPage, `/admin/presidency-transfer-requests/${request.id}/completion`, { accountId: request.requestedBy })
    expect(completed.status).toBe('COMPLETED')
    await confirm.getByRole('button', { name: 'Xác nhận chuyển quyền' }).click()
    await expect(sheet.getByRole('alert')).toContainText('Dữ liệu đã được người khác thay đổi')
    await sheet.getByRole('button', { name: 'Tải lại' }).click()
    await expect(sheet.getByText('Dữ liệu đã được người khác thay đổi.', { exact: false })).toHaveCount(0)
    await sheet.getByRole('button', { name: 'Đóng' }).click()
    await expect(row).toHaveCount(0)
    await expectNoHorizontalScroll(page)
  } finally {
    await otherSession.close()
  }
})
