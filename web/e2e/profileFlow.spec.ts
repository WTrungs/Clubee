import type { Page } from '@playwright/test'
import { expect, mailLink, test } from './realFixtures.ts'
import { loginAs, snap } from './helpers.ts'

// Ảnh PNG 1×1 hợp lệ để thử tải ảnh đại diện.
const PNG_1PX = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==', 'base64')

/** Mở trang Hồ sơ từ menu tài khoản. */
async function openProfile(page: Page, fullName: string): Promise<void> {
  await page.getByRole('button', { name: `Tài khoản: ${fullName}` }).click()
  await page.getByRole('menuitem', { name: 'Hồ sơ cá nhân' }).click()
  await expect(page.getByRole('heading', { name: 'Hồ sơ cá nhân' })).toBeVisible()
}

const formWith = (page: Page, button: string) => page.locator('form').filter({ has: page.getByRole('button', { name: button }) })

test.describe('Hồ sơ cá nhân', () => {
  test('sửa thông tin, đổi ảnh đại diện và xác thực email mới', async ({ page, playwright, account }, testInfo) => {
    await loginAs(page, account.email, account.password)
    await openProfile(page, account.fullName)
    await snap(page, testInfo, 'profile')

    const info = formWith(page, 'Lưu thay đổi')
    await info.getByRole('textbox', { name: 'Ngày sinh' }).fill('31/02/2004')
    await info.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(info.getByText('Ngày sinh phải là một ngày có thật trước hôm nay.')).toBeVisible()
    await info.getByRole('textbox', { name: 'Ngày sinh' }).fill('09/03/2004')
    await info.getByRole('textbox', { name: 'Số điện thoại' }).fill('091 234 5678')
    await expect(info.getByRole('textbox', { name: 'MSSV' })).toHaveValue(account.studentId)
    await expect(info.getByRole('combobox', { name: 'Khoa' })).toHaveValue('f-se')
    await expect(info.getByRole('combobox', { name: 'Lớp' })).toHaveValue('KTPM2024.1')
    await info.getByRole('combobox', { name: 'Khoa' }).selectOption({ label: 'Khoa học máy tính' })
    await info.getByRole('combobox', { name: 'Lớp' }).selectOption('KHMT2024.1')
    await info.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(page.getByText('Đã lưu thông tin cá nhân.')).toBeVisible()
    await expect(info.getByRole('textbox', { name: 'Số điện thoại' })).toHaveValue('0912345678')
    await page.reload()
    await expect(info.getByRole('textbox', { name: 'Số điện thoại' })).toHaveValue('0912345678')
    await expect(info.getByRole('combobox', { name: 'Lớp' })).toHaveValue('KHMT2024.1')

    await page.getByLabel('Chọn ảnh đại diện').setInputFiles({ name: 'anh.png', mimeType: 'image/png', buffer: PNG_1PX })
    await expect(page.getByText('Đã cập nhật ảnh đại diện.')).toBeVisible()
    await page.getByLabel('Chọn ảnh đại diện').setInputFiles({ name: 'cv.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF') })
    await expect(page.getByText('Ảnh đại diện chỉ nhận tệp JPG hoặc PNG.')).toBeVisible()

    const newEmail = 'e2e.' + crypto.randomUUID() + '@demo.test'
    const email = formWith(page, 'Gửi liên kết xác thực')
    await email.getByRole('textbox', { name: 'Email mới' }).fill(newEmail)
    await email.getByRole('textbox', { name: 'Mật khẩu hiện tại' }).fill(account.password)
    await email.getByRole('button', { name: 'Gửi liên kết xác thực' }).click()
    await expect(page.getByText(`Đã gửi liên kết xác thực tới ${newEmail}.`)).toBeVisible()
    await expect(page.getByRole('status').filter({ hasText: 'Đang chờ xác thực' })).toContainText(newEmail)
    await snap(page, testInfo, 'profileSaved')
    await page.goto(await mailLink(playwright, newEmail, 'verify-email'))
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Đã xác thực email' })).toBeVisible()
    await page.goto('/me/profile')
    await expect(page.getByRole('heading', { name: 'Hồ sơ cá nhân' })).toBeVisible()
    await expect(page.getByText(newEmail, { exact: true }).first()).toBeVisible()
    await expect(page.getByRole('status').filter({ hasText: 'Đang chờ xác thực' })).toHaveCount(0)
  })

  test('đổi mật khẩu, đăng xuất rồi chỉ mật khẩu mới đăng nhập được', async ({ page, account }) => {
    const newPassword = `Moi-${crypto.randomUUID()}`
    await loginAs(page, account.email, account.password)
    await openProfile(page, account.fullName)

    const form = formWith(page, 'Đổi mật khẩu')
    await form.getByRole('textbox', { name: 'Mật khẩu hiện tại' }).fill(account.password)
    await form.getByRole('textbox', { name: 'Mật khẩu mới', exact: true }).fill(newPassword)
    await form.getByRole('textbox', { name: 'Nhập lại mật khẩu mới' }).fill(newPassword)
    await form.getByRole('button', { name: 'Đổi mật khẩu' }).click()
    await expect(page.getByText('Đã đổi mật khẩu.', { exact: false })).toBeVisible()

    await page.getByRole('button', { name: `Tài khoản: ${account.fullName}` }).click()
    await page.getByRole('menuitem', { name: 'Đăng xuất' }).click()
    await page.waitForURL('**/login')
    await page.getByRole('textbox', { name: 'Email' }).fill(account.email)
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(account.password)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await expect(page.getByText('Email hoặc mật khẩu không đúng.')).toBeVisible()
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(newPassword)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    // Đăng nhập lại thì quay về trang đang mở trước khi đăng xuất.
    await expect(page.getByRole('heading', { name: 'Hồ sơ cá nhân' })).toBeVisible()
  })
})
