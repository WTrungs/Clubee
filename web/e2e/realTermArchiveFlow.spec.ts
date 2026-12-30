import { expect, test } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, snap } from './helpers.ts'

test('thành viên xem cơ cấu, chức vụ, sự kiện và sổ quỹ của nhiệm kỳ cũ', async ({ page }, testInfo) => {
  await loginAs(page, 'ha.le@demo.test')
  await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
  await page.goto(new URL(page.url()).pathname + '/terms')
  const past = page.getByRole('region', { name: 'Nhiệm kỳ đã qua' })
  await past.getByRole('link', { name: 'Xem Nhiệm kỳ 2025–2026' }).click()
  await expect(page.getByRole('heading', { name: 'Nhiệm kỳ 2025–2026' })).toBeVisible()
  await expect(page.getByText('Lịch sử ghi nhận ngày', { exact: false })).toBeVisible()
  await expect(page.getByRole('list', { name: 'Ban chủ nhiệm trong nhiệm kỳ' })).toContainText('Nguyễn Minh Anh')
  await expect(page.getByRole('region', { name: 'Quỹ chung trong nhiệm kỳ' }).getByText('Số dư cuối kỳ')).toBeVisible()
  await snap(page, testInfo, 'termArchiveStructure')
  await page.getByRole('tab', { name: 'Chức vụ' }).click()
  await expect(page.getByRole('list', { name: 'Chức vụ trong nhiệm kỳ' })).toContainText('Phạm Thùy Linh')
  await expect(page.getByRole('list', { name: 'Chức vụ trong nhiệm kỳ' })).toContainText('đã thu hồi')
  await page.getByRole('tab', { name: 'Sự kiện' }).click()
  await expect(page.getByRole('list', { name: 'Sự kiện trong nhiệm kỳ' }).or(
    page.getByText('Không có sự kiện nào trong nhiệm kỳ'),
  )).toBeVisible()
  await page.getByRole('tab', { name: 'Sổ quỹ' }).click()
  await expect(page.getByRole('list', { name: 'Sổ Quỹ chung trong nhiệm kỳ' }).or(
    page.getByText('Không có giao dịch nào trong nhiệm kỳ'),
  )).toBeVisible()
  await expectNoHorizontalScroll(page)
})

test('thiếu snapshot báo lỗi và thử lại không dựng lại lịch sử từ dữ liệu hiện tại', async ({ page }) => {
  await loginAs(page, 'ha.le@demo.test')
  await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
  await page.goto(new URL(page.url()).pathname + '/terms')
  await page.getByRole('link', { name: 'Xem Nhiệm kỳ thiếu snapshot kiểm thử' }).click()
  const error = page.getByText('Nhiệm kỳ này chưa có snapshot lịch sử đáng tin cậy.')
  await expect(error).toBeVisible()
  await expect(page.getByRole('tab', { name: 'Sổ quỹ' })).toHaveCount(0)
  const retry = page.waitForResponse((response) => response.url().endsWith('/overview') && response.status() === 422)
  await page.getByRole('button', { name: 'Thử lại' }).click()
  const response = await retry
  expect((await response.json() as { code: string }).code).toBe('TERM_HISTORY_UNAVAILABLE')
  await expect(error).toBeVisible()
  await expect(page.getByRole('tab', { name: 'Chức vụ' })).toHaveCount(0)
})

test('sự kiện và sổ quỹ tra cứu được trong nhiệm kỳ đã đóng', async ({ page }, testInfo) => {
  await loginAs(page, 'ha.le@demo.test')
  await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
  await page.goto(new URL(page.url()).pathname + '/terms')
  await page.getByRole('link', { name: 'Xem Nhiệm kỳ lưu trữ kiểm thử' }).click()
  await expect(page.getByText('Lịch sử ghi nhận ngày', { exact: false })).toBeVisible()
  await page.getByRole('tab', { name: 'Sự kiện' }).click()
  await expect(page.getByRole('list', { name: 'Sự kiện trong nhiệm kỳ' })).toContainText('Buổi diễn lưu trữ kiểm thử')
  await page.getByRole('tab', { name: 'Sổ quỹ' }).click()
  const ledger = page.getByRole('list', { name: 'Sổ Quỹ chung trong nhiệm kỳ' })
  await expect(ledger).toContainText('Thu quỹ lưu trữ kiểm thử')
  await expect(ledger.getByRole('button')).toHaveCount(0)
  await expect(ledger.getByRole('link')).toHaveCount(0)
  await snap(page, testInfo, 'termArchiveHistoricalLedger')
})

test('nhiệm kỳ đang chạy cũng tra được, có sự kiện và sổ quỹ', async ({ page }, testInfo) => {
  await loginAs(page, 'anh.nguyen@demo.test')
  await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
  const clubUrl = page.url()
  const termsResponse = await page.request.get(`/api/v1/clubs/${clubUrl.split('/').pop()}/terms`)
  expect(termsResponse.ok()).toBe(true)
  const terms = await termsResponse.json() as { id: string; name: string }[]
  const term = terms.find((item) => item.name === 'Nhiệm kỳ 2026–2027')
  if (!term) throw new Error('Không tìm thấy nhiệm kỳ hiện tại trong seed')
  await page.goto(`${clubUrl}/terms/${term.id}?tab=events`)
  await expect(page.getByRole('heading', { name: term.name })).toBeVisible()
  await expect(page.getByRole('list', { name: 'Sự kiện trong nhiệm kỳ' }).getByRole('listitem').first()).toBeVisible()
  await page.getByRole('tab', { name: 'Sổ quỹ' }).click()
  const ledger = page.getByRole('list', { name: 'Sổ Quỹ chung trong nhiệm kỳ' })
  await expect(ledger.getByRole('listitem').first()).toBeVisible()
  await expect(ledger.getByRole('button')).toHaveCount(0)
  await expect(ledger.getByRole('link')).toHaveCount(0)
  await expectNoHorizontalScroll(page)
  await snap(page, testInfo, 'termArchiveCurrentLedger')
  await page.getByRole('tab', { name: 'Cơ cấu', exact: true }).click()
  await expect(page).toHaveURL(`${clubUrl}/terms/${term.id}?tab=structure`)
  await expect(page.getByRole('list', { name: 'Ban chủ nhiệm trong nhiệm kỳ' })).toBeVisible()
})
