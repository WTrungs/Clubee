import { expect, test } from '@playwright/test'
import { loginAs } from './helpers.ts'

test.describe('Xác thực với API thật', () => {
  test('đăng nhập, duy trì phiên và đăng xuất', async ({ page, context }) => {
    await loginAs(page, 'ha.le@demo.test')
    await expect.poll(async () => (await context.cookies()).some((cookie) => cookie.name === 'SESSION' && cookie.httpOnly)).toBe(true)
    await page.reload()
    await expect(page).toHaveURL(/\/clubs/)
    const me = await page.request.get('/api/v1/me')
    expect(me.status()).toBe(200)

    await page.getByRole('button', { name: 'Tài khoản: Lê Thu Hà' }).click()
    await page.getByRole('menuitem', { name: 'Đăng xuất' }).click()
    await page.waitForURL('**/login')
    const afterLogout = await page.request.get('/api/v1/me')
    expect(afterLogout.status()).toBe(401)
  })

  test('từ chối mật khẩu sai', async ({ page }) => {
    await page.goto('/login')
    await page.getByRole('textbox', { name: 'Email' }).fill('ha.le@demo.test')
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(`Sai-${crypto.randomUUID()}`)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await expect(page.getByText('Email hoặc mật khẩu không đúng.')).toBeVisible()
    await expect(page).toHaveURL(/\/login/)
  })
})
