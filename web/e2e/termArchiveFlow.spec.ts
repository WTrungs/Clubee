import { expect, test } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, openNavLink, snap } from './helpers.ts'

test.describe('Tra cứu nhiệm kỳ đã qua', () => {
  test('thành viên xem cơ cấu, chức vụ, sự kiện và sổ quỹ của nhiệm kỳ cũ', async ({ page }, testInfo) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/clubs/c-guitar')
    await openNavLink(page, 'Nhiệm kỳ')
    await page.getByRole('region', { name: 'Nhiệm kỳ đã qua' }).getByRole('link', { name: 'Xem Nhiệm kỳ 2025–2026' }).click()
    await expect(page.getByRole('heading', { name: 'Nhiệm kỳ 2025–2026' })).toBeVisible()

    // Cơ cấu theo tên ban lúc nhiệm kỳ đóng, có người đã rời và chức bị thu hồi sớm.
    const board = page.getByRole('list', { name: 'Ban chủ nhiệm trong nhiệm kỳ' })
    await expect(board.getByRole('listitem')).toHaveCount(3)
    await expect(board).toContainText('Nguyễn Minh Anh')
    const media = page.getByRole('list', { name: 'Trưởng, phó ban Truyền thông và Sự kiện' })
    await expect(media).toContainText('Phạm Thùy Linh')
    await expect(media).toContainText('đã thu hồi')
    await expect(page.getByRole('region', { name: 'Quỹ chung trong nhiệm kỳ' }).getByText('Số dư cuối kỳ')).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'termArchiveStructure')

    await page.getByRole('tab', { name: 'Chức vụ' }).click()
    const positions = page.getByRole('list', { name: 'Chức vụ trong nhiệm kỳ' })
    await expect(positions.getByRole('listitem')).toHaveCount(5)
    await expect(positions).toContainText('Phạm Thùy Linh')
    await expect(page.getByText('Lịch sử ghi nhận ngày', { exact: false })).toBeVisible()

    await page.getByRole('tab', { name: 'Sự kiện' }).click()
    const events = page.getByRole('list', { name: 'Sự kiện trong nhiệm kỳ' })
    await expect(events).toContainText('Đêm nhạc Xuân')
    await expect(events).toContainText('Ngày hội chào tân sinh viên')

    await page.getByRole('tab', { name: 'Sổ quỹ' }).click()
    // Dữ liệu mẫu chỉ có giao dịch từ 60 ngày trước, sau khi nhiệm kỳ cũ đóng; số liệu kỳ cũ được kiểm ở test đơn vị.
    const ledger = page.getByRole('list', { name: 'Sổ Quỹ chung trong nhiệm kỳ' })
    await expect(ledger).toContainText('Thu quỹ nhiệm kỳ trước')
    await expect(ledger.getByRole('button')).toHaveCount(0)
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'termArchiveLedger')
  })

  test('nhiệm kỳ đang chạy cũng tra được, có sự kiện và sổ quỹ', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/terms/t-guitar-2026?tab=events')
    await expect(page.getByRole('heading', { name: 'Nhiệm kỳ 2026–2027' })).toBeVisible()
    await expect(page.getByRole('list', { name: 'Sự kiện trong nhiệm kỳ' }).getByRole('listitem').first()).toBeVisible()
    await page.getByRole('tab', { name: 'Sổ quỹ' }).click()
    const ledger = page.getByRole('list', { name: 'Sổ Quỹ chung trong nhiệm kỳ' })
    await expect(ledger.getByRole('listitem').first()).toBeVisible()
    await expect(ledger.getByRole('button')).toHaveCount(0)
    await expect(ledger.getByRole('link')).toHaveCount(0)
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'termArchiveCurrentLedger')
    await page.getByRole('tab', { name: 'Cơ cấu', exact: true }).click()
    await expect(page).toHaveURL(/\/clubs\/c-guitar\/terms\/t-guitar-2026\?tab=structure$/)
    await expect(page.getByRole('list', { name: 'Ban chủ nhiệm trong nhiệm kỳ' })).toBeVisible()
  })

  test('thiếu snapshot báo lỗi và thử lại được, không dựng lại lịch sử từ dữ liệu hiện tại', async ({ page }) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/clubs/c-guitar/terms')
    await expect(page.getByRole('link', { name: 'Xem Nhiệm kỳ 2025–2026' })).toBeVisible()
    const capturedAt = await page.evaluate(async () => {
      const path = '/src/api/mocks/db.ts'
      const { db }: typeof import('../src/api/mocks/db.ts') = await import(path)
      const term = db.terms.find((row) => row.id === 't-guitar-2025')
      if (!term?.history) throw new Error('Thiếu lịch sử thử nghiệm')
      const capturedAt = term.history.overview.capturedAt
      delete term.history
      return capturedAt
    })
    await page.getByRole('link', { name: 'Xem Nhiệm kỳ 2025–2026' }).click()
    await expect(page.getByText('Nhiệm kỳ này chưa có snapshot lịch sử đáng tin cậy.')).toBeVisible()
    await expect(page.getByRole('tab', { name: 'Sổ quỹ' })).toHaveCount(0)
    await page.evaluate(async (at) => {
      const path = '/src/api/mocks/db.ts'
      const seedPath = '/src/api/mocks/seed/orgSeed.ts'
      const { db }: typeof import('../src/api/mocks/db.ts') = await import(path)
      const seed: typeof import('../src/api/mocks/seed/orgSeed.ts') = await import(seedPath)
      const term = db.terms.find((row) => row.id === 't-guitar-2025')
      const history = seed.createTermSeed().find((row) => row.id === 't-guitar-2025')?.history
      if (!term || !history) throw new Error('Thiếu lịch sử thử nghiệm')
      term.history = { ...history, overview: { ...history.overview, capturedAt: at } }
    }, capturedAt)
    await page.getByRole('button', { name: 'Thử lại' }).click()
    await expect(page.getByText('Lịch sử ghi nhận ngày', { exact: false })).toBeVisible()
    await expectNoHorizontalScroll(page)
  })
})
