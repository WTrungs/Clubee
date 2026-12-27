import { expect, test } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, loginAsAdmin, openNavLink } from './helpers.ts'

test('Thành viên gửi yêu cầu và admin chuyển quyền chủ nhiệm', async ({ page }) => {
  await loginAs(page, 'ha.le@demo.test')
  await page.evaluate(async () => {
    const path = '/src/api/mocks/presidencyTransferFixtures.ts'
    const fixtures: typeof import('../src/api/mocks/presidencyTransferFixtures.ts') = await import(path)
    fixtures.preparePresidencyTransferFixture()
  })
  await page.getByRole('main').getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
  await page.getByRole('button', { name: 'Gửi yêu cầu chuyển quyền', exact: true }).click()
  const request = page.getByRole('dialog', { name: 'Yêu cầu chuyển quyền chủ nhiệm' })
  await request.getByRole('textbox', { name: 'Lý do' }).fill('Khôi phục điều hành CLB')
  await request.getByRole('button', { name: 'Gửi yêu cầu', exact: true }).click()
  await expect(request).not.toBeVisible()
  await page.getByRole('button', { name: 'Tài khoản: Lê Thu Hà' }).click()
  await page.getByRole('menuitem', { name: 'Đăng xuất' }).click()
  await page.getByRole('textbox', { name: 'Email', exact: true }).fill('admin@demo.test')
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(crypto.randomUUID())
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await page.waitForURL('**/admin')
  await openNavLink(page, 'Chuyển quyền chủ nhiệm')
  await page.getByRole('button', { name: 'Xử lý yêu cầu' }).click()
  await page.getByRole('combobox', { name: 'Chủ nhiệm mới' }).selectOption('u-bao')
  await page.getByRole('button', { name: 'Chuyển quyền chủ nhiệm', exact: true }).click()
  await page.getByRole('button', { name: 'Xác nhận chuyển quyền', exact: true }).click()
  await expect(page.getByText('Không có yêu cầu chờ xử lý phù hợp.')).toBeVisible()
  await expectNoHorizontalScroll(page)
})

test('Yêu cầu bị chặn khi người giữ quyền vẫn đăng nhập trong 30 ngày', async ({ page }) => {
  await loginAs(page, 'ha.le@demo.test')
  await page.getByRole('main').getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
  await page.getByRole('button', { name: 'Gửi yêu cầu chuyển quyền', exact: true }).click()
  const dialog = page.getByRole('dialog', { name: 'Yêu cầu chuyển quyền chủ nhiệm' })
  await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Khôi phục điều hành CLB')
  await dialog.getByRole('button', { name: 'Gửi yêu cầu', exact: true }).click()
  await expect(dialog.getByRole('alert')).toContainText('Chưa đủ điều kiện chuyển quyền')
  await expectNoHorizontalScroll(page)
})

test('Admin được yêu cầu tải lại khi yêu cầu đã được xử lý ở phiên khác', async ({ page }) => {
  await loginAsAdmin(page)
  await page.evaluate(async () => {
    const fixturePath = '/src/api/mocks/presidencyTransferFixtures.ts'
    const rulesPath = '/src/api/mocks/mockPresidencyTransfers.ts'
    const fixtures: typeof import('../src/api/mocks/presidencyTransferFixtures.ts') = await import(fixturePath)
    const rules: typeof import('../src/api/mocks/mockPresidencyTransfers.ts') = await import(rulesPath)
    const f = fixtures.preparePresidencyTransferFixture()
    rules.createPresidencyRequest(f.clubId, f.requesterId, 'Khôi phục điều hành CLB')
  })
  await openNavLink(page, 'Chuyển quyền chủ nhiệm')
  await page.getByRole('button', { name: 'Xử lý yêu cầu' }).click()
  await page.getByRole('combobox', { name: 'Chủ nhiệm mới' }).selectOption('u-bao')
  await page.evaluate(async () => {
    const path = '/src/api/mocks/db.ts'
    const { db }: typeof import('../src/api/mocks/db.ts') = await import(path)
    const request = db.presidencyTransferRequests[0]
    if (request) Object.assign(request, { status: 'COMPLETED', resolvedBy: 'u-admin', successorId: 'u-bao', resolvedAt: new Date().toISOString() })
  })
  await page.getByRole('button', { name: 'Chuyển quyền chủ nhiệm', exact: true }).click()
  await page.getByRole('button', { name: 'Xác nhận chuyển quyền', exact: true }).click()
  await expect(page.getByRole('button', { name: 'Tải lại', exact: true })).toBeVisible()
  await page.getByRole('button', { name: 'Tải lại', exact: true }).click()
  await expect(page.getByText('Không có yêu cầu chờ xử lý phù hợp.')).toBeVisible()
})
