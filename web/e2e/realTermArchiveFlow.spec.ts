import { expect, test } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, snap } from './helpers.ts'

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
