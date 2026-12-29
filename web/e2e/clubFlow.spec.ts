import type { Page } from '@playwright/test'
import { apiWrite, createClub, expect, test } from './realFixtures.ts'
import { loginAs, openNavLink, settleToast, snap } from './helpers.ts'

/** Hồ sơ và tham số CLB nằm chung menu Quản lý CLB ở Tổng quan. */
async function openClubMenu(page: Page, item: 'Sửa hồ sơ CLB' | 'Tham số CLB' | 'Đổi trạng thái CLB'): Promise<void> {
  await page.getByRole('button', { name: 'Quản lý CLB' }).click()
  await page.getByRole('menuitem', { name: item }).click()
}

const PNG_1PX = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==', 'base64')

test.describe('CLB', () => {
  test('tạo CLB mới rồi vào thẳng Tổng quan với chức Chủ nhiệm', async ({ page, account }, testInfo) => {
    await loginAs(page, account.email, account.password)
    const name = `CLB Nhiếp ảnh ${crypto.randomUUID().slice(0, 8)}`
    const shortName = `N${crypto.randomUUID().slice(0, 8)}`
    await page.getByRole('button', { name: 'Tạo CLB' }).click()
    const sheet = page.getByRole('dialog', { name: 'Tạo CLB' })
    await sheet.getByRole('button', { name: 'Tạo CLB' }).click()
    await expect(sheet.getByText('Tên CLB cần ít nhất 3 ký tự.')).toBeVisible()
    await sheet.getByRole('textbox', { name: 'Tên CLB' }).fill(name)
    await sheet.getByRole('textbox', { name: 'Tên viết tắt' }).fill(shortName)
    await sheet.getByRole('combobox', { name: 'Lĩnh vực' }).selectOption('Nghệ thuật')
    await sheet.getByRole('textbox', { name: 'Mô tả' }).fill('Chụp ảnh, triển lãm và dạy nhiếp ảnh cơ bản cho tân sinh viên.')
    await snap(page, testInfo, 'createClub', { fullPage: false })
    await sheet.getByRole('button', { name: 'Tạo CLB' }).click()

    await expect(page.getByText(`Đã tạo ${name}.`, { exact: false })).toBeVisible()
    await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible()
    await expect(page.getByText('Chụp ảnh, triển lãm và dạy nhiếp ảnh cơ bản cho tân sinh viên.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Quản lý CLB' })).toBeVisible()
    await snap(page, testInfo, 'newClubOverview')
  })

  test('ban chủ nhiệm sửa logo, liên hệ và chặn liên kết không phải http', async ({ page, club, account }, testInfo) => {
    await openClubMenu(page, 'Sửa hồ sơ CLB')
    const sheet = page.getByRole('dialog', { name: 'Sửa hồ sơ CLB' })

    await sheet.getByLabel('Chọn logo CLB').setInputFiles({ name: 'logo.png', mimeType: 'image/png', buffer: PNG_1PX })
    await expect(page.getByText('Đã cập nhật logo CLB.')).toBeVisible()
    await sheet.getByLabel('Chọn ảnh bìa CLB').setInputFiles({ name: 'bia.png', mimeType: 'image/png', buffer: PNG_1PX })
    await expect(page.getByText('Đã cập nhật ảnh bìa CLB.')).toBeVisible()

    await sheet.getByRole('textbox', { name: 'Số điện thoại' }).fill('0283 725 2002')
    await sheet.getByRole('textbox', { name: 'Trang web hoặc fanpage' }).fill('javascript:alert(1)')
    await sheet.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(sheet.getByText('Liên kết phải bắt đầu bằng http:// hoặc https://.')).toBeVisible()
    await sheet.getByRole('textbox', { name: 'Trang web hoặc fanpage' }).fill('https://example.com/gsv')
    await snap(page, testInfo, 'clubProfileSheet', { fullPage: false })
    await sheet.getByRole('button', { name: 'Lưu thay đổi' }).click()

    await expect(page.getByText('Đã lưu hồ sơ CLB.')).toBeVisible()
    await expect(page.getByRole('link', { name: 'https://example.com/gsv' })).toHaveAttribute('rel', 'noopener noreferrer')
    await expect(page.getByRole('link', { name: '02837252002' })).toBeVisible()
    await snap(page, testInfo, 'clubAbout')

    await page.getByRole('button', { name: `Tài khoản: ${account.fullName}` }).click()
    await page.getByRole('menuitem', { name: 'Đăng xuất' }).click()
    await page.waitForURL('**/login')
    await loginAs(page, 'ha.le@demo.test')
    await openNavLink(page, 'Tìm CLB')
    await page.getByRole('searchbox', { name: 'Tìm CLB', exact: true }).fill(club.name)
    const card = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: club.name }) })
    await expect(card.getByRole('link', { name: '02837252002' })).toBeVisible()
    await expect(card.getByRole('link', { name: 'https://example.com/gsv' })).toHaveAttribute('rel', 'noopener noreferrer')
    await snap(page, testInfo, 'clubDirectoryContacts')
  })

  test('Tổng quan có sự kiện sắp tới và đã tổ chức kèm số người có mặt', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    await expect(page.getByRole('list', { name: 'Sự kiện sắp tới' })).toContainText('Đêm nhạc Acoustic Mùa Đông 2026')
    await page.getByRole('tab', { name: 'Đã tổ chức' }).click()
    const past = page.getByRole('list', { name: 'Sự kiện đã tổ chức' })
    await expect(past.getByRole('listitem')).toHaveCount(2)
    await expect(past.getByRole('listitem').first()).toContainText('Busking Phố đi bộ gây quỹ sách')
    await expect(past.getByRole('listitem').first()).toContainText('3 người có mặt')
    await snap(page, testInfo, 'clubOverviewPastEvents')
  })

  test('thành viên thường xem liên hệ, nội quy nhưng không có nút sửa', async ({ page }) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    await expect(page.getByRole('heading', { name: 'Nội quy' })).toBeVisible()
    await expect(page.getByText('Giữ gìn nhạc cụ chung, mượn và trả đúng hẹn.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Quản lý CLB' })).toHaveCount(0)
  })

  test('chủ nhiệm đổi ngưỡng chứng từ, form đề xuất chi dùng ngưỡng mới', async ({ page, club }, testInfo) => {
    await expect(page.getByRole('heading', { name: club.name, level: 1 })).toBeVisible()
    await snap(page, testInfo, 'clubOverviewMenu', { fullPage: false })
    await openClubMenu(page, 'Tham số CLB')
    const sheet = page.getByRole('dialog', { name: 'Tham số CLB' })
    const threshold = sheet.getByRole('textbox', { name: 'Ngưỡng bắt buộc chứng từ' })
    await expect(threshold).toHaveValue('200.000')

    await sheet.getByRole('textbox', { name: 'Chu kỳ đổi mã QR' }).fill('5')
    await threshold.fill('500000')
    await expect(threshold).toHaveValue('500.000')
    await sheet.getByRole('button', { name: 'Lưu tham số' }).click()
    await expect(sheet.getByText('Chu kỳ đổi mã từ 10 đến 300 giây.')).toBeVisible()
    await snap(page, testInfo, 'clubSettingsSheet', { fullPage: false })
    await sheet.getByRole('textbox', { name: 'Chu kỳ đổi mã QR' }).fill('30')
    await sheet.getByRole('button', { name: 'Lưu tham số' }).click()
    await settleToast(page, 'Đã lưu tham số CLB.')
    await expect(sheet).toHaveCount(0)

    await openNavLink(page, 'Tài chính')
    await page.getByRole('region', { name: 'Số dư Quỹ chung' }).getByRole('button', { name: 'Đề xuất chi' }).click()
    await expect(page.getByRole('dialog', { name: 'Đề xuất chi' }).getByText(/số thực chi trên 500.000 đ phải có hóa đơn/)).toBeVisible()
  })

  test('chủ nhiệm đổi hạn hủy đăng ký và mốc học kỳ, mở lại thấy giá trị mới', async ({ page, club }, testInfo) => {
    await expect(page.getByRole('heading', { name: club.name, level: 1 })).toBeVisible()
    await openClubMenu(page, 'Tham số CLB')
    const sheet = page.getByRole('dialog', { name: 'Tham số CLB' })
    await sheet.getByRole('textbox', { name: 'Hạn hủy đăng ký' }).fill('12')
    await sheet.getByRole('textbox', { name: 'Học kỳ 1 bắt đầu' }).fill('15/08')
    await sheet.getByRole('switch', { name: /Tách kỳ hè/ }).click()
    await sheet.getByRole('textbox', { name: 'Kỳ hè bắt đầu' }).fill('1/12')
    await sheet.getByRole('button', { name: 'Lưu tham số' }).click()
    await expect(sheet.getByText('Kỳ hè phải bắt đầu sau học kỳ 2 và trước học kỳ 1 năm sau.')).toBeVisible()
    await sheet.getByRole('textbox', { name: 'Kỳ hè bắt đầu' }).fill('20/06')
    await snap(page, testInfo, 'clubSettingsGroups', { fullPage: false })
    await sheet.getByRole('button', { name: 'Lưu tham số' }).click()
    await settleToast(page, 'Đã lưu tham số CLB.')
    await expect(sheet).toHaveCount(0)

    await openClubMenu(page, 'Tham số CLB')
    await expect(sheet.getByRole('textbox', { name: 'Hạn hủy đăng ký' })).toHaveValue('12')
    await expect(sheet.getByRole('textbox', { name: 'Học kỳ 1 bắt đầu' })).toHaveValue('15/08')
    await expect(sheet.getByRole('textbox', { name: 'Kỳ hè bắt đầu' })).toHaveValue('20/06')
  })

  test('tạm ngừng CLB thì mất nút tạo sự kiện, hoạt động lại thì có lại (FR-CLB-04)', async ({ page, club }, testInfo) => {
    await expect(page.getByRole('heading', { name: club.name, level: 1 })).toBeVisible()
    await openClubMenu(page, 'Đổi trạng thái CLB')
    const dialog = page.getByRole('dialog', { name: 'Đổi trạng thái CLB' })
    await dialog.getByRole('radio', { name: /Tạm ngừng/ }).check()
    await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Nghỉ hè hai tháng')
    await snap(page, testInfo, 'clubStatusDialog', { fullPage: false })
    await dialog.getByRole('button', { name: 'Tạm ngừng CLB' }).click()
    await settleToast(page, 'Đã tạm ngừng CLB.')
    await expect(page.getByText('CLB đang tạm ngừng', { exact: false })).toBeVisible()
    await expect(page.getByText('Lý do: Nghỉ hè hai tháng')).toBeVisible()
    await snap(page, testInfo, 'clubSuspended')

    await openNavLink(page, 'Sự kiện')
    await expect(page.getByRole('heading', { name: 'Sự kiện', level: 1 })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Tạo sự kiện' })).toHaveCount(0)

    await openNavLink(page, 'Tổng quan')
    await openClubMenu(page, 'Đổi trạng thái CLB')
    await dialog.getByRole('radio', { name: /Hoạt động lại/ }).check()
    await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Vào năm học mới')
    await dialog.getByRole('button', { name: 'Cho hoạt động lại' }).click()
    await settleToast(page, 'CLB đã hoạt động trở lại.')
    await expect(page.getByText('CLB đang tạm ngừng', { exact: false })).toHaveCount(0)
    await openNavLink(page, 'Sự kiện')
    await expect(page.getByRole('button', { name: 'Tạo sự kiện' })).toBeVisible()
  })

  test('giải thể bị chặn khi còn sự kiện mở; CLB không còn sự kiện thì giải thể thành chỉ đọc', async ({ page, club }, testInfo) => {
    const start = Date.now() + 7 * 24 * 60 * 60 * 1000
    await apiWrite(page, `/clubs/${club.id}/events`, {
      name: 'Sự kiện kiểm thử', description: 'Sự kiện dành cho kiểm thử.',
      startAt: new Date(start).toISOString(), endAt: new Date(start + 3600_000).toISOString(),
      format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: null,
      registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
    })
    await page.reload()
    await openClubMenu(page, 'Đổi trạng thái CLB')
    const dialog = page.getByRole('dialog', { name: 'Đổi trạng thái CLB' })
    await dialog.getByRole('radio', { name: /Giải thể/ }).check()
    await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Không còn thành viên')
    await dialog.getByRole('textbox', { name: new RegExp(`Gõ ${club.shortName}`) }).fill(club.shortName)
    await dialog.getByRole('button', { name: 'Giải thể CLB' }).click()
    await expect(dialog.getByText(/sự kiện chưa đóng nên chưa giải thể được CLB/)).toBeVisible()
    await expect(dialog.getByRole('link', { name: 'Xem danh sách sự kiện' })).toBeVisible()
    await snap(page, testInfo, 'clubDissolveBlocked', { fullPage: false })
    await dialog.getByRole('button', { name: 'Hủy bỏ' }).click()
    await expect(dialog).toHaveCount(0)

    const emptyClub = await createClub(page)
    await page.goto(`/clubs/${emptyClub.id}`)
    await expect(page.getByRole('button', { name: 'Quản lý CLB' })).toBeVisible()
    await openClubMenu(page, 'Đổi trạng thái CLB')
    await dialog.getByRole('radio', { name: /Giải thể/ }).check()
    await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Sáp nhập vào CLB khác')
    await dialog.getByRole('button', { name: 'Giải thể CLB' }).click()
    await expect(dialog.getByText(`Gõ đúng tên viết tắt ${emptyClub.shortName} để xác nhận.`)).toBeVisible()
    await dialog.getByRole('textbox', { name: new RegExp(`Gõ ${emptyClub.shortName}`) }).fill(emptyClub.shortName.toLowerCase())
    await dialog.getByRole('button', { name: 'Giải thể CLB' }).click()
    await settleToast(page, 'Đã giải thể CLB.')
    await expect(page.getByText('CLB đã giải thể', { exact: false }).first()).toBeVisible()
    await expect(page.getByRole('button', { name: 'Quản lý CLB' })).toHaveCount(0)
    await expect(page.getByRole('button', { name: 'Gửi thông báo' })).toHaveCount(0)
    await snap(page, testInfo, 'clubDissolved')
  })
})
