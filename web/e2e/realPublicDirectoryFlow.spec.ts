import type { Page } from '@playwright/test'
import { expect, test } from './realFixtures.ts'
import { closeFilters, expectNoHorizontalScroll, loginAs, openFilters, snap } from './helpers.ts'

async function openPublicClub(page: Page, name: string): Promise<void> {
  await page.goto('/explore')
  await page.getByRole('searchbox', { name: 'Tìm CLB theo tên' }).fill(name)
  await page.getByRole('list', { name: 'Danh sách CLB' }).getByRole('link', { name: new RegExp(name) }).click()
  await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible()
}

test.describe('Danh sách CLB công khai với API thật (FR-CLB-05, FR-CLB-07)', () => {
  test('khách tìm CLB, xem trang CLB rồi đăng nhập để nộp đơn', async ({ page, account }, testInfo) => {
    await page.goto('/login')
    await page.getByRole('link', { name: 'Danh sách CLB' }).click()
    await expect(page.getByRole('heading', { name: 'Danh sách CLB', level: 1 })).toBeVisible()
    await expect(page.getByRole('link', { name: 'Đăng ký' })).toBeVisible()
    const search = page.getByRole('searchbox', { name: 'Tìm CLB theo tên' })
    await search.fill('CLB Guitar Sinh viên')
    const list = page.getByRole('list', { name: 'Danh sách CLB' })
    await expect(list.getByRole('listitem')).toHaveCount(1)
    await (await openFilters(page)).getByRole('combobox', { name: 'Lĩnh vực' }).selectOption('Âm nhạc')
    await closeFilters(page)
    await expect(list.getByRole('listitem')).toHaveCount(1)
    await expect(list).toContainText('Đang tuyển')
    await snap(page, testInfo, 'publicDirectory')
    await page.getByRole('button', { name: 'Bỏ lọc Âm nhạc' }).click()
    await search.fill('tinh nguyen')
    await expect(list.getByRole('listitem')).toHaveCount(1)
    await expect(list).toContainText('Đội Tình nguyện Xanh')
    await search.fill('CLB Guitar Sinh viên')
    await list.getByRole('link', { name: /CLB Guitar Sinh viên/ }).click()
    await expect(page.getByRole('heading', { name: 'CLB Guitar Sinh viên', level: 1 })).toBeVisible()
    await expect(page.getByRole('list', { name: 'Liên hệ công khai' })).toContainText('guitar.gsv@demo.test')
    await expect(page.getByText('Ban Chuyên môn: 5 chỉ tiêu')).toBeVisible()
    await snap(page, testInfo, 'publicClub')

    await page.getByRole('link', { name: /^Nộp đơn: / }).click()
    await page.waitForURL('**/login')
    await page.getByRole('textbox', { name: 'Email' }).fill(account.email)
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(account.password)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await page.waitForURL(/\/recruitments\/[0-9a-f-]+$/)
  })

  test('người đã đăng nhập thấy nút Vào ứng dụng thay cho Đăng nhập', async ({ page }) => {
    await loginAs(page, 'ha.le@demo.test')
    await openPublicClub(page, 'CLB Tiếng Anh Giao tiếp')
    await expect(page.getByText('Chưa có đợt tuyển nào đang mở')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Đăng nhập', exact: true })).toHaveCount(0)
    await page.getByRole('link', { name: 'Vào ứng dụng' }).click()
    await page.waitForURL('**/clubs')
  })

  test('CLB không có thì báo không tìm thấy', async ({ page }) => {
    await page.goto('/explore/00000000-0000-0000-0000-000000000001')
    await expect(page.getByText('Không tìm thấy CLB, hoặc CLB không còn hoạt động')).toBeVisible()
  })

  test('khách lọc hoạt động đang mở và xem hoạt động đã tổ chức của CLB', async ({ page }, testInfo) => {
    await page.goto('/explore')
    await page.getByRole('tab', { name: 'Hoạt động đang mở' }).click()
    await expect(page).toHaveURL(/tab=activities/)
    await page.getByRole('searchbox', { name: 'Tìm hoạt động' }).fill('CLB Guitar Sinh viên')
    const activities = page.getByRole('list', { name: 'Hoạt động đang mở' })
    await expect(activities.getByRole('link', { name: /Đêm nhạc Acoustic Mùa Đông 2026/ })).toBeVisible()
    await expect(activities.getByRole('link', { name: /Tuyển thành viên học kỳ 1/ }).first()).toBeVisible()
    await snap(page, testInfo, 'publicActivities')
    await (await openFilters(page)).getByRole('combobox', { name: 'Loại' }).selectOption('RECRUITMENT')
    await closeFilters(page)
    await expect(activities.getByRole('link', { name: /Đêm nhạc Acoustic Mùa Đông 2026/ })).toHaveCount(0)
    await expect(activities.getByRole('link', { name: /Tuyển thành viên học kỳ 1/ }).first()).toBeVisible()

    await openPublicClub(page, 'CLB Guitar Sinh viên')
    await expect(page.getByRole('region', { name: 'Đang diễn ra' })).toContainText('Livestream Guitar Góc Sân Trường')
    const past = page.getByRole('list', { name: 'Hoạt động đã tổ chức' })
    await expect(past.getByRole('listitem')).toHaveCount(2)
    await expect(past.getByRole('listitem').first()).toContainText('Busking Phố đi bộ gây quỹ sách')
    await expect(past).not.toContainText('Dự án Thu âm Album Acoustic Mùa Xuân')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'publicClubActivities')
  })

  test('trong ứng dụng, hoạt động đang mở không gồm CLB mình đang tham gia', async ({ page }) => {
    await loginAs(page, 'tu.chau@demo.test')
    await page.goto('/directory?tab=activities')
    const activities = page.getByRole('list', { name: 'Hoạt động đang mở' })
    await expect(activities.getByRole('link', { name: /Đêm nhạc Acoustic Mùa Đông 2026/ })).toBeVisible()
    await expect(activities).not.toContainText('CLB Tiếng Anh Giao tiếp')
  })

  test('khách đọc tin và mở sự kiện mở cho khách từ trang CLB', async ({ page }, testInfo) => {
    await openPublicClub(page, 'CLB Guitar Sinh viên')
    const events = page.getByRole('region', { name: 'Sự kiện mở cho khách' })
    await expect(events.getByRole('link', { name: /Đêm nhạc Acoustic Mùa Đông 2026/ })).toBeVisible()
    await expect(events).toContainText('Còn')
    const news = page.getByRole('region', { name: 'Tin tức' })
    await expect(news.getByRole('listitem')).toHaveCount(3)
    await expect(news).not.toContainText('Dự thảo kế hoạch trại sáng tác')
    await expect(page.getByText('Chủ nhiệm', { exact: true })).toHaveCount(0)
    await snap(page, testInfo, 'publicClubNews')

    await news.getByRole('link', { name: /Tổng kết Workshop Đệm hát Cơ bản/ }).click()
    await expect(page.getByRole('heading', { name: 'Tổng kết Workshop Đệm hát Cơ bản & kế hoạch sinh hoạt tháng mới', level: 1 })).toBeVisible()
    await expect(page.getByText('Tài liệu sheet nhạc', { exact: false })).toBeVisible()
    await expect(page.getByRole('region', { name: 'Tin khác' })).toContainText('Đêm nhạc Mùa Đông 2026 chính thức mở đăng ký giữ chỗ')
    await snap(page, testInfo, 'publicNews')

    await page.getByRole('link', { name: 'CLB Guitar Sinh viên' }).click()
    await page.getByRole('region', { name: 'Sự kiện mở cho khách' }).getByRole('link', { name: /Đêm nhạc Acoustic Mùa Đông 2026/ }).click()
    await expect(page.getByRole('heading', { name: 'Đêm nhạc Acoustic Mùa Đông 2026', level: 1 })).toBeVisible()
    await expect(page.getByText('Đang nhận đăng ký')).toBeVisible()
    await expect(page.getByText(/Còn \d+\/120 chỗ/)).toBeVisible()
    await expect(page.getByRole('link', { name: 'Mở trong ứng dụng' })).toHaveCount(0)
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'publicEvent')
  })

  test('thành viên CLB mở sự kiện công khai thì được gợi ý đăng ký trong ứng dụng', async ({ page }) => {
    await loginAs(page, 'ha.le@demo.test')
    await openPublicClub(page, 'CLB Guitar Sinh viên')
    await page.getByRole('region', { name: 'Sự kiện mở cho khách' }).getByRole('link', { name: /Đêm nhạc Acoustic Mùa Đông 2026/ }).click()
    await page.getByRole('link', { name: 'Mở trong ứng dụng' }).click()
    await page.waitForURL(/\/clubs\/[0-9a-f-]+\/events\/[0-9a-f-]+$/)
    await expect(page.getByRole('heading', { name: 'Đêm nhạc Acoustic Mùa Đông 2026', level: 1 })).toBeVisible()
  })
})
