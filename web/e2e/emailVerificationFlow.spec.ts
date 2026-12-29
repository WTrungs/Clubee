import { expect, test } from '@playwright/test'
import { snap } from './helpers.ts'

test.describe('Xác thực email (FR-ACC-01)', () => {
  test('đăng ký, mở liên kết trong email rồi đăng nhập được', async ({ page }, testInfo) => {
    const password = `Moi-${crypto.randomUUID()}`
    await page.goto('/register')
    await page.getByRole('textbox', { name: 'Họ và tên' }).fill('Bạn Mới')
    await page.getByRole('textbox', { name: 'Email' }).fill('ban.moi@demo.test')
    await page.getByRole('textbox', { name: 'MSSV' }).fill('26009997')
    await page.getByRole('combobox', { name: 'Khoa' }).selectOption({ label: 'Công nghệ phần mềm' })
    await page.getByRole('combobox', { name: 'Lớp' }).selectOption('KTPM2024.1')
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
    await page.getByRole('textbox', { name: 'Nhập lại mật khẩu' }).fill(password)
    await page.getByRole('button', { name: 'Đăng ký' }).click()
    await expect(page.getByRole('heading', { name: 'Kiểm tra hộp thư của bạn' })).toBeVisible()
    await snap(page, testInfo, 'registerSent')

    await page.getByRole('link', { name: 'Mở liên kết xác thực' }).click()
    await expect(page.getByRole('heading', { name: 'Xác thực email' })).toBeVisible()
    await snap(page, testInfo, 'verifyEmail')
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Đã xác thực email' })).toBeVisible()
    await snap(page, testInfo, 'verifyEmailDone')

    await page.getByRole('link', { name: 'Đăng nhập', exact: true }).click()
    await page.getByRole('textbox', { name: 'Email' }).fill('ban.moi@demo.test')
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await page.waitForURL('**/clubs')
  })

  test('đăng nhập khi chưa xác thực thì gửi lại được thư', async ({ page }, testInfo) => {
    const password = `Moi-${crypto.randomUUID()}`
    await page.goto('/register')
    await page.getByRole('textbox', { name: 'Họ và tên' }).fill('Bạn Chờ')
    await page.getByRole('textbox', { name: 'Email' }).fill('ban.cho@demo.test')
    await page.getByRole('textbox', { name: 'MSSV' }).fill('26009998')
    await page.getByRole('combobox', { name: 'Khoa' }).selectOption({ label: 'Công nghệ phần mềm' })
    await page.getByRole('combobox', { name: 'Lớp' }).selectOption('KTPM2024.1')
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
    await page.getByRole('textbox', { name: 'Nhập lại mật khẩu' }).fill(password)
    await page.getByRole('button', { name: 'Đăng ký' }).click()
    await page.getByRole('link', { name: 'Đăng nhập', exact: true }).click()
    await expect(page.getByRole('heading', { name: 'Chào mừng bạn trở lại' })).toBeVisible()

    await page.getByRole('textbox', { name: 'Email' }).fill('ban.cho@demo.test')
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await page.getByRole('button', { name: 'Gửi lại thư xác thực' }).click()

    await expect(page.getByRole('status').filter({ hasText: 'thư mới sẽ tới' })).toBeVisible()
    await expect(page.getByRole('link', { name: 'Mở liên kết xác thực' })).toBeVisible()
    await snap(page, testInfo, 'loginResendVerification')
  })

  test('liên kết sai', async ({ page }) => {
    await page.goto('/verify-email?token=khong-co')
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Liên kết không đúng' })).toBeVisible()
  })
})
