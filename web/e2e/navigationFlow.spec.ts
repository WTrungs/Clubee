import { expect, test } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, settleToast, snap } from './helpers.ts'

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

test.describe('Giao diện', () => {
  test('menu Giao diện đổi sang Nhiều màu: thanh trên mang màu nhấn, tải lại vẫn giữ, đổi sang Tối', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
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
  test('mặc định chỉ mở nhóm của trang đang xem, đóng mở được, tải lại vẫn nhớ', async ({ page }, testInfo) => {
    const openMenu = async () => {
      if ((page.viewportSize()?.width ?? 1440) < 1024) await page.getByRole('button', { name: 'Mở menu' }).click()
    }
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/members')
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

test.describe('Số việc đang chờ', () => {
  test('menu có số việc chờ của mục, xử lý xong thì số giảm; thanh bên thu gọn còn chấm', async ({ page }, testInfo) => {
    const narrow = (page.viewportSize()?.width ?? 1440) < 1024
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/assets?tab=loans')
    const assetsLink = async () => {
      if (narrow) {
        const menu = page.getByRole('button', { name: 'Mở menu' })
        await expect(menu).toHaveAccessibleDescription('Có việc đang chờ bạn xử lý')
        await menu.click()
      }
      return page.getByRole('navigation', { name: 'Điều hướng chính' }).getByRole('link', { name: 'Tài sản', exact: true }).filter({ visible: true })
    }
    const closeMenu = async () => {
      if (!narrow) return
      await page.keyboard.press('Escape')
      await expect(page.getByRole('dialog', { name: 'Menu' })).toHaveCount(0)
    }

    let link = await assetsLink()
    await expect(link).toHaveAccessibleDescription('3 việc đang chờ bạn xử lý')
    await expect(link).toContainText('3')
    const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
    const people = nav.getByRole('button', { name: 'Nhân sự', exact: true })
    await expect(people).toHaveAttribute('aria-expanded', 'false')
    await expect(people).toHaveAccessibleDescription(/việc đang chờ bạn xử lý$/)
    await people.click()
    await expect(nav.getByRole('link', { name: 'Thành viên', exact: true })).toHaveAccessibleDescription('3 việc đang chờ bạn xử lý')
    await snap(page, testInfo, 'navCounts', { fullPage: false })
    await closeMenu()

    await expect(page.getByRole('tab', { name: /^Lượt mượn/ })).toContainText('3')
    const cajon = page.getByRole('article', { name: '1 Trống cajon của Lê Thu Hà' })
    await cajon.getByRole('button', { name: 'Từ chối' }).click()
    const reject = page.getByRole('dialog', { name: 'Từ chối yêu cầu mượn' })
    await reject.getByRole('textbox', { name: 'Lý do' }).fill('Trống đang bảo dưỡng.')
    await reject.getByRole('button', { name: 'Từ chối' }).click()
    await settleToast(page, 'Đã từ chối yêu cầu mượn.')
    await expect(page.getByRole('tab', { name: /^Lượt mượn/ })).toContainText('2')

    link = await assetsLink()
    await expect(link).toHaveAccessibleDescription('2 việc đang chờ bạn xử lý')
    await closeMenu()
    if (narrow) return

    const sidebar = page.getByRole('complementary', { name: 'Thanh bên' })
    await sidebar.getByRole('button', { name: 'Thu gọn thanh bên' }).click()
    await expect(sidebar).toHaveCSS('width', '72px')
    const collapsed = sidebar.getByRole('link', { name: 'Tài sản', exact: true })
    await expect(collapsed).toHaveAccessibleDescription('2 việc đang chờ bạn xử lý')
    await collapsed.hover()
    await expect(page.getByRole('tooltip', { name: 'Tài sản (2)' })).toBeVisible()
    await snap(page, testInfo, 'navCountsCollapsed', { fullPage: false })
  })
  test('số trên các tab chỉ đếm việc chờ bạn xử lý, cộng lại bằng số trên menu', async ({ page }, testInfo) => {
    const narrow = (page.viewportSize()?.width ?? 1440) < 1024
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/members')
    if (narrow) await page.getByRole('button', { name: 'Mở menu' }).click()
    const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
    await expect(nav.getByRole('link', { name: 'Thành viên', exact: true })).toHaveAccessibleDescription('3 việc đang chờ bạn xử lý')
    if (narrow) {
      await page.keyboard.press('Escape')
      await expect(page.getByRole('dialog', { name: 'Menu' })).toHaveCount(0)
    }

    const tabs = page.getByRole('tablist', { name: 'Thành viên và các yêu cầu' })
    await expect(tabs.getByRole('tab', { name: /^Yêu cầu gia nhập/ })).toHaveText(/^Yêu cầu gia nhập\s*2$/)
    await expect(tabs.getByRole('tab', { name: /^Xin tạm nghỉ/ })).toHaveText(/^Xin tạm nghỉ\s*1$/)
    await expect(tabs.getByRole('tab', { name: /^Tồn đọng/ })).toHaveText(/^Tồn đọng$/)
    await snap(page, testInfo, 'tabActionCounts', { fullPage: false })

    await page.goto('/clubs/c-guitar/finance?view=events')
    await expect(page.getByRole('tab', { name: /^Quỹ sự kiện/ })).toHaveText(/^Quỹ sự kiện\s*1$/)
    await expect(page.getByText('1 chờ bạn xử lý')).toHaveCount(1)
    await expectNoHorizontalScroll(page)
  })
})
