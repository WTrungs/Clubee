import { expect, test } from '@playwright/test'
import { loginAs, snap } from './helpers.ts'

test.describe('Thanh bên', () => {
  test('thu gọn thanh bên, rê chuột vào icon thấy tên mục, tải lại vẫn thu gọn', async ({ page }, testInfo) => {
    test.skip((page.viewportSize()?.width ?? 0) < 1024, 'Màn hẹp dùng menu dạng drawer, không có nút thu gọn')
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    const sidebar = page.getByRole('complementary', { name: 'Thanh bên' })
    const nav = sidebar.getByRole('navigation', { name: 'Điều hướng chính' })
    await expect(sidebar).toHaveCSS('width', '256px')

    await sidebar.getByRole('button', { name: 'Thu gọn thanh bên' }).click()
    await expect(sidebar).toHaveCSS('width', '72px')
    await expect(nav.getByText('Thành viên', { exact: true })).not.toBeInViewport({ ratio: 0.5 })
    const members = nav.getByRole('link', { name: 'Thành viên', exact: true })
    await members.hover()
    await expect(page.getByRole('tooltip', { name: 'Thành viên' })).toBeVisible()
    await snap(page, testInfo, 'sidebarCollapsed', { fullPage: false })
    await members.click()
    await expect(page.getByRole('heading', { level: 1, name: 'Thành viên' })).toBeVisible()

    await page.reload()
    await expect(sidebar).toHaveCSS('width', '72px')
    await sidebar.getByRole('button', { name: 'Mở rộng thanh bên' }).click()
    await expect(sidebar).toHaveCSS('width', '256px')
    await expect(nav.getByRole('link', { name: 'Thành viên', exact: true })).toContainText('Thành viên')
    await snap(page, testInfo, 'sidebarExpanded', { fullPage: false })
  })
})
