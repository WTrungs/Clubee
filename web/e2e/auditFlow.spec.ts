import { expect, test } from '@playwright/test'
import { closeFilters, expectNoHorizontalScroll, loginAs, openFilters, openNavLink, snap } from './helpers.ts'

test.describe('Nhật ký thao tác (FR-RPT-06)', () => {
  test('ban chủ nhiệm lọc nhật ký theo loại đối tượng, người làm, ngày và mở xem trước → sau', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    await openNavLink(page, 'Báo cáo')
    await page.getByRole('tab', { name: 'Nhật ký' }).click()
    await expect(page).toHaveURL(/tab=audit/)
    const list = page.getByRole('list', { name: 'Nhật ký thao tác' })
    await expect(list.getByRole('listitem').first()).toBeVisible()
    await expect((await openFilters(page)).getByRole('combobox', { name: 'Loại kỳ' })).toHaveCount(0)
    await closeFilters(page)

    await (await openFilters(page)).getByRole('combobox', { name: 'Loại đối tượng' }).selectOption({ label: 'Giao dịch quỹ' })
    await closeFilters(page)
    await expect(page).toHaveURL(/logType=TRANSACTION/)
    const first = list.getByRole('listitem').first()
    await expect(first.getByText('Giao dịch quỹ', { exact: true })).toBeVisible()
    await first.getByRole('button').click()
    await expect(first.getByRole('button')).toHaveAttribute('aria-expanded', 'true')
    await expect(first.getByText('Trạng thái', { exact: true })).toBeVisible()
    await expect(first.getByText(/^Lý do:/)).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'auditLog')

    await (await openFilters(page)).getByRole('combobox', { name: 'Người làm' }).selectOption({ label: 'Võ Ngọc Mai' })
    await closeFilters(page)
    await expect(list.getByRole('listitem').first()).toContainText('Võ Ngọc Mai')

    const dates = await openFilters(page)
    await dates.getByRole('textbox', { name: 'Từ ngày' }).fill('31/02/2026')
    await dates.getByRole('button', { name: 'Lọc theo ngày' }).click()
    await expect(dates.getByText('Nhập ngày dạng dd/mm/yyyy.')).toBeVisible()
    await dates.getByRole('button', { name: 'Xóa bộ lọc' }).click()
    await closeFilters(page)
    await expect(page).not.toHaveURL(/logType=/)
    await expectNoHorizontalScroll(page)
  })

  test('trưởng ban không có tab Nhật ký', async ({ page }) => {
    await loginAs(page, 'linh.dang@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    await openNavLink(page, 'Báo cáo')
    await expect(page.getByRole('tab', { name: 'Báo cáo ban' })).toBeVisible()
    await expect(page.getByRole('tab', { name: 'Nhật ký' })).toHaveCount(0)
  })
})
