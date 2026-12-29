import { expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, snap } from './helpers.ts'

test.describe('Thanh bên', () => {
  test('thu gọn thanh bên, rê chuột vào icon thấy tên mục, tải lại vẫn thu gọn', async ({ page, club }, testInfo) => {
    test.skip((page.viewportSize()?.width ?? 0) < 1024, 'Màn hẹp dùng menu dạng drawer, không có nút thu gọn')
    await page.goto(`/clubs/${club.id}`)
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

test.describe('Giao diện', () => {
  test('menu Giao diện đổi sang Nhiều màu: thanh trên mang màu nhấn, tải lại vẫn giữ, đổi sang Tối', async ({ page, club }, testInfo) => {
    await page.goto(`/clubs/${club.id}`)
    const root = page.locator('html')
    const banner = page.getByRole('banner')
    await expect(banner).toHaveCSS('background-color', 'rgb(255, 255, 255)')

    await page.getByRole('button', { name: 'Giao diện: Sáng' }).click()
    await page.getByRole('menuitemradio', { name: 'Nhiều màu' }).click()
    await expect(root).toHaveAttribute('data-shell', 'tinted')
    await expect(banner).toHaveCSS('background-color', 'rgb(18, 63, 120)')
    await snap(page, testInfo, 'themeColorful', { fullPage: false })

    await page.reload()
    await expect(root).toHaveAttribute('data-shell', 'tinted')
    await page.getByRole('button', { name: 'Giao diện: Nhiều màu' }).click()
    await page.getByRole('menuitemradio', { name: 'Tối' }).click()
    await expect(root).toHaveClass(/\bdark\b/)
    await expect(root).not.toHaveAttribute('data-shell', 'tinted')
  })
})

test.describe('Nhóm mục CLB', () => {
  test('mặc định chỉ mở nhóm của trang đang xem, đóng mở được, tải lại vẫn nhớ', async ({ page, club }, testInfo) => {
    const openMenu = async () => {
      if ((page.viewportSize()?.width ?? 1440) < 1024) await page.getByRole('button', { name: 'Mở menu' }).click()
    }
    await page.goto(`/clubs/${club.id}`)
    await page.goto(`/clubs/${club.id}/members`)
    await openMenu()
    const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
    await expect(nav.getByRole('button', { name: 'Nhân sự', exact: true })).toHaveAttribute('aria-expanded', 'true')
    await expect(nav.getByRole('link', { name: 'Thành viên', exact: true })).toBeVisible()
    const resources = nav.getByRole('button', { name: 'Nguồn lực', exact: true })
    await expect(resources).toHaveAttribute('aria-expanded', 'false')
    await expect(nav.getByRole('link', { name: 'Tài chính', exact: true })).toHaveCount(0)
    await resources.click()
    await expect(nav.getByRole('link', { name: 'Tài chính', exact: true })).toBeVisible()
    await nav.getByRole('button', { name: 'Hoạt động', exact: true }).click()
    await expect(nav.getByRole('link', { name: 'Sự kiện', exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'navGroups', { fullPage: false })

    await page.reload()
    await openMenu()
    await expect(nav.getByRole('link', { name: 'Tài chính', exact: true })).toBeVisible()
    await expect(nav.getByRole('link', { name: 'Sự kiện', exact: true })).toBeVisible()
    await expect(nav.getByRole('button', { name: 'Quản trị', exact: true })).toHaveAttribute('aria-expanded', 'false')
    await expect(nav.getByRole('link', { name: 'Nhiệm kỳ', exact: true })).toHaveCount(0)
  })
})
