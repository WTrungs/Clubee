import { expect, test } from '@playwright/test'
import { closeFilters, expectNoHorizontalScroll, loginAs, openFilters, openNavLink, snap, switchUser } from './helpers.ts'

const DAY_MS = 24 * 60 * 60 * 1000
const vnDay = (days: number) =>
  new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(Date.now() + days * DAY_MS))

test.describe('Hoạt động của tôi (FR-ATT-10, FR-RPT-02)', () => {
  test('xem báo cáo cá nhân theo khoảng ngày, lịch sử tham gia, và người đã rời vẫn xem được', async ({ page }, testInfo) => {
    await loginAs(page, 'vy.hoang@demo.test')
    await openNavLink(page, 'Hoạt động của tôi')
    await expect(page.getByRole('heading', { name: 'Hoạt động của tôi', level: 1 })).toBeVisible()
    const filters = await openFilters(page)
    await filters.getByRole('combobox', { name: 'Loại kỳ' }).selectOption('CUSTOM')
    await filters.getByRole('textbox', { name: 'Từ ngày' }).fill(vnDay(-30))
    await filters.getByRole('textbox', { name: 'Đến ngày' }).fill(vnDay(0))
    await filters.getByRole('button', { name: 'Xem' }).click()
    await closeFilters(page)
    await expect(page.getByText('Tỷ lệ chuyên cần').first()).toBeVisible()
    await expect(page.getByText('100%')).toBeVisible()
    await expect(page.getByRole('heading', { name: 'Công việc' })).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'myActivityReport')

    await page.getByRole('tab', { name: 'Lịch sử tham gia' }).click()
    await expect(page.getByText('Sinh hoạt tuần 11 – Ghép ban nhạc Acoustic')).toBeVisible()
    await expect(page.getByText('Vắng có phép', { exact: true }).last()).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'myActivityHistory')

    await switchUser(page, 'Hoàng Thảo Vy', 'dat.ho@demo.test')
    await openNavLink(page, 'Hoạt động của tôi')
    await expect((await openFilters(page)).getByRole('combobox', { name: 'CLB' })).toContainText('(Đã rời)')
    await closeFilters(page)
    await expect(page.getByText('Tỷ lệ chuyên cần').first()).toBeVisible()
  })
})
