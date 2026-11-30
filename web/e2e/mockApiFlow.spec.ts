import { expect, test } from '@playwright/test'
import { loginAs, openNavLink } from './helpers.ts'

test.describe('Mock API chạy trong trang', () => {
  test('request API không rời khỏi trang, kể cả sau khi tải lại', async ({ page }) => {
    const leaked: string[] = []
    page.on('request', (request) => {
      if (new URL(request.url()).pathname.startsWith('/api/')) leaked.push(`${request.method()} ${request.url()}`)
    })
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    await openNavLink(page, 'Công việc')
    await expect(page.getByRole('heading', { level: 1, name: 'Công việc' })).toBeVisible()
    await page.reload()
    await expect(page.getByRole('heading', { level: 1, name: 'Công việc' })).toBeVisible()
    await expect(page.getByText('Không tải được dữ liệu')).toHaveCount(0)
    await page.getByRole('link', { name: /^Thông báo/ }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Thông báo' })).toBeVisible()
    expect(leaked).toEqual([])
  })
})
