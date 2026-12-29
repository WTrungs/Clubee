import { expect, test } from '@playwright/test'
import { closeFilters, expectNoHorizontalScroll, loginAs, openFilters, snap } from './helpers.ts'

test.describe('Báo cáo thu chi', () => {
  test('chủ nhiệm xem báo cáo tháng, lọc theo hạng mục, đổi sang học kỳ và mở danh sách chưa nộp', async ({ page }, testInfo) => {
    const duplicateKeyErrors: string[] = []
    page.on('console', (message) => {
      if (message.type() === 'error' && message.text().includes('Encountered two children with the same key')) duplicateKeyErrors.push(message.text())
    })
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    const clubUrl = page.url()
    await page.goto(`${clubUrl}/finance`)
    await page.getByRole('tab', { name: 'Báo cáo' }).click()
    await expect(page.getByText('Tổng thu')).toBeVisible()
    await expect((await openFilters(page)).getByRole('combobox', { name: 'Kỳ', exact: true })).toHaveValue(/^\d{4}-\d{2}$/)
    await closeFilters(page)
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'financeReport')

    const day = (offset: number) => new Date(Date.now() + offset * 86_400_000).toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' })
    await page.goto(`${clubUrl}/finance?view=report&period=CUSTOM&from=${day(-60)}&to=${day(0)}`)
    await expect(page.getByText('Tổng thu')).toBeVisible()
    const categories = page.getByRole('region', { name: 'Theo hạng mục' })
    await categories.getByRole('button', { name: /^Lọc theo Tài trợ/ }).click()
    await page.waitForURL((url) => url.searchParams.get('category') === 'SPONSORSHIP')
    await expect(page.getByRole('status').filter({ hasText: 'Đang lọc theo hạng mục Tài trợ' })).toBeVisible()
    await expect(categories.getByRole('button')).toHaveCount(0)
    await snap(page, testInfo, 'financeReportFiltered', { fullPage: false })
    await page.getByRole('button', { name: 'Bỏ lọc', exact: true }).click()
    await page.waitForURL((url) => !url.searchParams.has('category'))

    const periodFilters = await openFilters(page)
    await periodFilters.getByRole('combobox', { name: 'Loại kỳ' }).selectOption({ label: 'Học kỳ' })
    await page.waitForURL((url) => url.searchParams.get('period') === 'SEMESTER')
    await expect(periodFilters.getByRole('combobox', { name: 'Kỳ', exact: true })).toHaveValue(/^\d{4}-(S1|S2|SUMMER)$/)
    await closeFilters(page)
    await expect(page.getByRole('group', { name: 'Bộ lọc đang bật' })).toContainText(/Học kỳ \d/)
    await snap(page, testInfo, 'financeReportSemester', { fullPage: false })

    const unpaid = page.getByRole('region', { name: /Chưa nộp quỹ/ })
    await expect(unpaid.getByRole('link')).toHaveCount(5)
    await expect(unpaid.getByText(/^1 \/ \d+$/)).toBeVisible()
    await unpaid.getByRole('link').first().click()
    await page.waitForURL((url) => url.searchParams.get('view') === 'dues' && /^[0-9a-f-]{36}$/i.test(url.searchParams.get('dues') ?? ''))
    await expect(page.getByRole('region', { name: 'Đợt Quỹ sinh hoạt Học kỳ I năm học 2026–2027' })).toBeVisible()
    expect(duplicateKeyErrors).toEqual([])
  })
})
