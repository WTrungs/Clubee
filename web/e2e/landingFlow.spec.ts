import { expect, test, type Page } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, loginAsAdmin, snap, useDarkTheme } from './helpers.ts'

const title = 'Mọi hoạt động của CLB, gọn trong một tổ ong'

function collectPageErrors(page: Page): string[] {
  const errors: string[] = []
  page.on('pageerror', (error) => errors.push(error.message))
  return errors
}

test.describe('Landing page ở trang gốc', () => {
  test('khách xem giới thiệu rồi sang trang đăng ký và danh sách CLB', async ({ page }, testInfo) => {
    const errors = collectPageErrors(page)
    await page.goto('/')
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
    await expect(page.locator('canvas')).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'landing')

    await page.getByRole('navigation', { name: 'Tài khoản' }).getByRole('link', { name: 'Đăng ký' }).click()
    await page.waitForURL('**/register')
    await page.goBack()
    await page.getByRole('link', { name: 'Xem danh sách CLB' }).click()
    await expect(page.getByRole('heading', { name: 'Danh sách CLB', level: 1 })).toBeVisible()
    expect(errors).toEqual([])
  })

  test('người đã đăng nhập mở trang gốc thì vào thẳng CLB của tôi', async ({ page }) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/')
    await page.waitForURL('**/clubs')
    await expect(page.getByRole('heading', { level: 1, name: title })).toHaveCount(0)
  })

  test('Admin mở trang gốc thì vào khu quản trị (NFR-SEC-06)', async ({ page }) => {
    await loginAsAdmin(page)
    await page.goto('/')
    await page.waitForURL('**/admin')
  })

  test('chế độ tối và giảm chuyển động vẫn hiện đủ trang', async ({ page }, testInfo) => {
    const errors = collectPageErrors(page)
    await useDarkTheme(page)
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await page.goto('/')
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
    await expect(page.locator('canvas')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Tạo tài khoản' }).first()).toBeVisible()
    await snap(page, testInfo, 'landingDarkReduced')
    expect(errors).toEqual([])
  })
})
