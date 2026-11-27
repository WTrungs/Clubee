import { expect, test } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, openNavLink, settleToast, snap, switchUser } from './helpers.ts'

test.describe('Điểm đóng góp (FR-KPI-01..05)', () => {
  test('chủ nhiệm sửa quy tắc điểm, bộ cũ vào lịch sử; thành viên chỉ xem', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await openNavLink(page, 'Điểm đóng góp')
    await page.getByRole('tab', { name: 'Quy tắc điểm' }).click()
    const form = page.getByRole('form', { name: 'Quy tắc điểm' })
    await page.getByRole('button', { name: 'Sửa quy tắc' }).click()
    await form.getByRole('textbox', { name: 'Có mặt' }).fill('3')
    await form.getByRole('textbox', { name: 'Vắng không phép' }).fill('abc')
    await form.getByRole('button', { name: 'Lưu quy tắc' }).click()
    await expect(form.getByText('Số nguyên từ −100 đến 100.')).toBeVisible()
    await form.getByRole('textbox', { name: 'Vắng không phép' }).fill('-3')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'contributionRulesEdit')
    await form.getByRole('button', { name: 'Lưu quy tắc' }).click()
    await settleToast(page, 'Đã lưu quy tắc điểm. Quy tắc mới áp dụng từ bây giờ, điểm đã ghi giữ nguyên.')
    await expect(form.getByText('−3')).toBeVisible()
    await expect(page.getByRole('list', { name: 'Các bộ quy tắc trước' }).getByRole('listitem')).toHaveCount(1)

    await switchUser(page, 'Nguyễn Minh Anh', 'ha.le@demo.test')
    await openNavLink(page, 'Điểm đóng góp')
    await page.getByRole('tab', { name: 'Quy tắc điểm' }).click()
    await expect(page.getByRole('form', { name: 'Quy tắc điểm' }).getByText('−3')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Sửa quy tắc' })).toHaveCount(0)
  })
})
