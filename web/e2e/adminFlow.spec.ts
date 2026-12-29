import type { Page } from '@playwright/test'
import { createClub, expect, test } from './realFixtures.ts'
import { loginAs, loginAsAdmin, openNavLink, settleToast, snap } from './helpers.ts'

/** Đăng xuất bằng menu trong app (không tải lại trang) để dữ liệu mock vừa ghi vẫn còn. */
async function logout(page: Page, name: string): Promise<void> {
  await page.getByRole('button', { name: `Tài khoản: ${name}` }).click()
  await page.getByRole('menuitem', { name: 'Đăng xuất' }).click()
  await page.waitForURL('**/login')
}

async function fillLogin(page: Page, email: string, password: string): Promise<void> {
  await page.getByRole('textbox', { name: 'Email' }).fill(email)
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
  await page.getByRole('button', { name: 'Đăng nhập' }).click()
}

test.describe('Quản trị hệ thống', () => {
  test('Admin khóa một tài khoản kèm lý do, người đó không đăng nhập được, rồi mở khóa', async ({ page, account }, testInfo) => {
    await loginAs(page, account.email, account.password)
    await createClub(page)
    await createClub(page)
    await logout(page, account.fullName)
    await loginAsAdmin(page)
    await expect(page.getByRole('heading', { name: 'Số liệu vận hành' })).toBeVisible()
    await expect(page.getByRole('list', { name: 'Số liệu' }).getByText('Tài khoản bị khóa')).toBeVisible()
    await snap(page, testInfo, 'adminMetrics')

    await openNavLink(page, 'Tài khoản')
    const list = page.getByRole('list', { name: 'Danh sách tài khoản' })
    await expect(list.getByRole('listitem').first()).toBeVisible()
    await page.getByRole('searchbox', { name: 'Tìm tài khoản' }).fill(account.email)
    const row = list.getByRole('listitem').filter({ hasText: account.email })
    await expect(row.getByText('Đang tham gia 2 CLB')).toBeVisible()
    await row.getByRole('button', { name: 'Khóa' }).click()
    const dialog = page.getByRole('dialog', { name: 'Khóa tài khoản' })
    await dialog.getByRole('textbox').fill('Gửi tin nhắn rác cho nhiều thành viên.')
    await dialog.getByRole('button', { name: 'Khóa' }).click()
    await settleToast(page, `Đã khóa tài khoản ${account.email}.`)
    await expect(row.getByText('Bị khóa', { exact: true })).toBeVisible()
    await expect(row.getByText('Gửi tin nhắn rác cho nhiều thành viên.', { exact: false })).toBeVisible()
    await snap(page, testInfo, 'adminAccounts')

    await logout(page, 'Quản trị hệ thống')
    await fillLogin(page, account.email, account.password)
    await expect(page.getByText('Tài khoản đang bị khóa. Liên hệ quản trị hệ thống.')).toBeVisible()

    // Đăng nhập lại có thể quay về đúng trang đang mở lúc đăng xuất (/admin/accounts).
    await loginAsAdmin(page)
    await openNavLink(page, 'Tài khoản')
    await page.getByRole('searchbox', { name: 'Tìm tài khoản' }).fill(account.email)
    await row.getByRole('button', { name: 'Xem chi tiết' }).click()
    const detail = page.getByRole('dialog', { name: account.fullName })
    await expect(detail.getByText('Lý do: Gửi tin nhắn rác cho nhiều thành viên.')).toBeVisible()
    await expect(detail.getByText('CLB Guitar Sinh viên')).toHaveCount(0)
    await snap(page, testInfo, 'adminAccountDetail', { fullPage: false })
    await detail.getByRole('button', { name: 'Mở khóa' }).click()
    const unlock = page.getByRole('dialog', { name: 'Mở khóa tài khoản' })
    await unlock.getByRole('textbox').fill('Đã xác minh, mở lại cho bạn.')
    await unlock.getByRole('button', { name: 'Mở khóa' }).click()
    await settleToast(page, `Đã mở khóa tài khoản ${account.email}.`)
    await expect(detail.getByText('Hoạt động', { exact: true })).toBeVisible()
    await detail.getByRole('button', { name: 'Đóng' }).click()
    await expect(row.getByText('Hoạt động', { exact: true })).toBeVisible()
  })

  test('Admin mở trang CLB thì về khu quản trị, không có ô chọn CLB', async ({ page }) => {
    await loginAsAdmin(page)
    await page.goto('/clubs/00000000-0000-0000-0000-000000000001')
    await page.waitForURL('**/admin')
    await expect(page.getByRole('heading', { name: 'Số liệu vận hành' })).toBeVisible()
    // Ô chọn CLB có tên "CLB hiện hành …" hoặc "Chọn CLB" tùy có CLB hay không; Admin không có cả hai.
    await expect(page.getByRole('button', { name: /Chọn CLB|CLB hiện hành/ })).toHaveCount(0)
    await expect(page.getByRole('banner').getByText('Quản trị hệ thống', { exact: true })).toBeVisible()
  })

  test('Admin xem danh sách CLB, tìm theo tên', async ({ page }, testInfo) => {
    await loginAsAdmin(page)
    await openNavLink(page, 'CLB')
    const list = page.getByRole('list', { name: 'Danh sách CLB' })
    await expect(list.getByRole('listitem').filter({ hasText: 'CLB Guitar Sinh viên' })).toBeVisible()
    await page.getByRole('searchbox', { name: 'Tìm CLB' }).fill('guitar')
    await expect(list.getByRole('listitem')).toHaveCount(1)
    await snap(page, testInfo, 'adminClubs')
  })

  test('tài khoản thường mở /admin thấy lý do không có quyền', async ({ page, account }, testInfo) => {
    await loginAs(page, account.email, account.password)
    await page.goto('/admin')
    await expect(page.getByText('Trang này chỉ dành cho quản trị hệ thống')).toBeVisible()
    await snap(page, testInfo, 'adminForbidden')
  })
})
