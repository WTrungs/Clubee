import { expect, mailLink, newAccount, registerAccount, test } from './realFixtures.ts'
import { snap } from './helpers.ts'

test.describe('Xác thực email (FR-ACC-01)', () => {
  test('đăng ký, mở liên kết trong email rồi đăng nhập được', async ({ page, playwright }, testInfo) => {
    const account = newAccount()
    const password = account.password
    await registerAccount(page, account)
    await expect(page.getByRole('heading', { name: 'Kiểm tra hộp thư của bạn' })).toBeVisible()
    await snap(page, testInfo, 'registerSent')

    await page.goto(await mailLink(playwright, account.email, 'verify-email'))
    await expect(page.getByRole('heading', { name: 'Xác thực email' })).toBeVisible()
    await snap(page, testInfo, 'verifyEmail')
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Đã xác thực email' })).toBeVisible()
    await snap(page, testInfo, 'verifyEmailDone')

    await page.getByRole('link', { name: 'Đăng nhập', exact: true }).click()
    await page.getByRole('textbox', { name: 'Email' }).fill(account.email)
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await page.waitForURL('**/clubs')
  })

  test('đăng nhập khi chưa xác thực thì gửi lại được thư', async ({ page, playwright }, testInfo) => {
    const account = newAccount()
    const password = account.password
    await registerAccount(page, account)
    const originalLink = await mailLink(playwright, account.email, 'verify-email')
    await page.getByRole('link', { name: 'Về trang đăng nhập', exact: true }).click()
    await expect(page.getByRole('heading', { name: 'Chào mừng bạn trở lại' })).toBeVisible()

    await page.getByRole('textbox', { name: 'Email' }).fill(account.email)
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await page.getByRole('button', { name: 'Gửi lại thư xác thực' }).click()

    await expect(page.getByRole('status').filter({ hasText: 'thư mới sẽ tới' })).toBeVisible()
    await page.goto(await mailLink(playwright, account.email, 'verify-email', originalLink))
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Đã xác thực email' })).toBeVisible()
    await snap(page, testInfo, 'loginResendVerification')
  })

  test('liên kết sai', async ({ page }) => {
    await page.goto('/verify-email?token=khong-co')
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page.getByRole('heading', { name: 'Liên kết không đúng' })).toBeVisible()
  })
})
