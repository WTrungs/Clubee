import { expect, test } from '@playwright/test'
import { snap } from './helpers.ts'

test.describe('Xác thực email (FR-ACC-01)', () => {
  test('đăng ký, mở liên kết trong email rồi đăng nhập được', async ({ page }, testInfo) => {
    const password = `Moi-${crypto.randomUUID()}`
    await page.goto('/register')
    await page.getByRole('textbox', { name: 'Họ và tên' }).fill('Bạn Mới')
    await page.getByRole('textbox', { name: 'Email' }).fill('ban.moi@demo.test')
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

  test('liên kết sai', async ({ page }) => {
    await page.goto('/verify-email?token=khong-co')
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Liên kết không đúng' })).toBeVisible()
  })
})
