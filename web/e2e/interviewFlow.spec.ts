import { expect, test } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, openNavLink, settleToast, snap, switchUser } from './helpers.ts'

/** Ngày dd/mm/yyyy cách hôm nay `days` ngày theo giờ Việt Nam. */
function vnDateText(days: number): string {
  const date = new Date(Date.now() + 7 * 3600_000 + days * 86_400_000)
  return `${String(date.getUTCDate()).padStart(2, '0')}/${String(date.getUTCMonth() + 1).padStart(2, '0')}/${date.getUTCFullYear()}`
}

test.describe('Ca phỏng vấn (FR-REC-05)', () => {
  test('ban chủ nhiệm thêm ca cho vòng Phỏng vấn, thấy ca đủ chỗ và người đã chọn', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/recruitments/rec-guitar-k1?tab=interviews')
    const slots = page.getByRole('list', { name: 'Ca phỏng vấn' })
    await expect(slots.getByRole('listitem').filter({ hasText: 'Đủ chỗ (1/1)' })).toContainText('Châu Minh Tú')

    await page.getByRole('button', { name: 'Thêm ca' }).click()
    const sheet = page.getByRole('dialog', { name: 'Thêm ca phỏng vấn' })
    await sheet.getByRole('textbox', { name: 'Ngày' }).fill(vnDateText(14))
    await sheet.getByRole('textbox', { name: 'Bắt đầu' }).fill('19:00')
    await sheet.getByRole('textbox', { name: 'Kết thúc' }).fill('18:00')
    await sheet.getByRole('textbox', { name: 'Nơi phỏng vấn' }).fill('Phòng họp C3')
    await sheet.getByRole('textbox', { name: 'Sức chứa' }).fill('4')
    await sheet.getByRole('checkbox', { name: 'Đặng Khánh Linh' }).check()
    await sheet.getByRole('button', { name: 'Thêm ca' }).click()
    await expect(sheet.getByText('Giờ kết thúc phải sau giờ bắt đầu.')).toBeVisible()
    await sheet.getByRole('textbox', { name: 'Kết thúc' }).fill('20:30')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'interviewSlotForm', { fullPage: false })
    await sheet.getByRole('button', { name: 'Thêm ca' }).click()
    await settleToast(page, 'Đã thêm ca và báo ứng viên đang ở vòng này.')
    await expect(slots.getByRole('listitem').filter({ hasText: 'Phòng họp C3' })).toContainText('Đã chọn 0/4')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'interviewSlots')
  })

  test('ứng viên vừa qua vòng lọc chọn ca, ca đủ chỗ bị khóa; ban chủ nhiệm thấy giờ ca khi xét vòng', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/recruitments/rec-guitar-k1?tab=rounds')
    await page.getByRole('list', { name: 'Đơn theo vòng' }).getByRole('button', { name: 'Đạt: Hồ Tấn Đạt' }).click()
    const dialog = page.getByRole('dialog', { name: 'Xét vòng: Hồ Tấn Đạt' })
    await dialog.getByRole('textbox', { name: /^Điểm/ }).fill('80')
    await dialog.getByRole('button', { name: 'Ghi Đạt' }).click()
    await settleToast(page, 'Hồ Tấn Đạt đạt vòng này.')

    // Đi trong app (không tải lại trang) để giữ kết quả vòng vừa ghi ở mock.
    await switchUser(page, 'Nguyễn Minh Anh', 'dat.ho@demo.test')
    await openNavLink(page, 'Tìm CLB')
    await page.getByRole('tab', { name: 'Đơn của tôi' }).click()
    await page.getByRole('list', { name: 'Đơn của tôi' }).getByRole('listitem').filter({ hasText: '2026–2027' }).getByRole('link', { name: 'Xem đợt tuyển' }).click()
    const section = page.getByRole('region', { name: 'Ca phỏng vấn' })
    const options = section.getByRole('list', { name: 'Các ca' })
    const fullSlot = options.getByRole('listitem').filter({ hasText: 'Đủ chỗ' })
    await expect(fullSlot.getByRole('button', { name: /^Chọn ca/ })).toBeDisabled()
    await options.getByRole('listitem').filter({ hasText: 'Còn 3 chỗ' }).getByRole('button', { name: /^Chọn ca/ }).click()
    await expect(page.getByText(/^Đã chọn ca /)).toBeVisible()
    await expect(section).toContainText('Ca đã chọn:')
    await expect(options.getByRole('listitem').filter({ hasText: 'Ca của bạn' })).toContainText('Phòng tập A2.101')
    await expect(page.getByRole('region', { name: 'Đơn của bạn' })).toContainText('Ca phỏng vấn:')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'interviewBooking')

    // Đăng nhập lại thì về trang đang xem, nên về CLB của tôi trước khi đổi người.
    await openNavLink(page, 'CLB của tôi')
    await switchUser(page, 'Hồ Tấn Đạt', 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    await openNavLink(page, 'Tuyển thành viên')
    await page.getByRole('link', { name: /Tuyển thành viên học kỳ 1 năm học 2026–2027/ }).click()
    await page.getByRole('tab', { name: 'Lọc theo vòng' }).click()
    await page.getByRole('group', { name: 'Chọn vòng' }).getByRole('button', { name: /Vòng 2: Phỏng vấn/ }).click()
    await expect(page.getByRole('list', { name: 'Đơn theo vòng' }).getByRole('listitem').filter({ hasText: 'Hồ Tấn Đạt' })).toContainText('Ca phỏng vấn:')
  })
})
