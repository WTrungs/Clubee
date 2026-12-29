import type { Page } from '@playwright/test'
import { apiWrite, expect, test, type Account, type Club, type Member } from './realFixtures.ts'
import { closeFilters, expectNoHorizontalScroll, openFilters, openNotification, settleToast, snap, switchUser, useDarkTheme } from './helpers.ts'

async function openRegistrationEvent(page: Page, club: Club): Promise<string> {
  const start = Date.now() + 7 * 86_400_000
  const event = await apiWrite<{ id: string; version: number }>(page, `/clubs/${club.id}/events`, {
    name: 'Sự kiện kiểm thử đăng ký', description: 'Sự kiện dành cho kiểm thử.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 1,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
  })
  await apiWrite(page, `/clubs/${club.id}/events/${event.id}/transitions`, { action: 'OPEN_REGISTRATION', version: event.version })
  return event.id
}

async function submitProposal(page: Page, club: Club, account: Account, member: Member): Promise<void> {
  await switchUser(page, account.fullName, member.email, member.password)
  const start = Date.now() + 7 * 86_400_000
  const event = await apiWrite<{ id: string; version: number }>(page, `/clubs/${club.id}/events`, {
    name: 'Đề xuất sự kiện kiểm thử', description: 'Đề xuất dành cho kiểm thử.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 20,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
  })
  await apiWrite(page, `/clubs/${club.id}/events/${event.id}/transitions`, { action: 'SUBMIT', version: event.version })
  await switchUser(page, member.fullName, account.email, account.password)
  await page.goto(`/clubs/${club.id}/events`)
  await page.getByRole('link', { name: /Đề xuất sự kiện kiểm thử/ }).click()
}

test.describe('Sự kiện với API thật', () => {
  test('hủy sự kiện hiển thị tóm tắt quỹ và giới hạn khoản mới', async ({ page, club }, testInfo) => {
    const id = await openRegistrationEvent(page, club)
    await page.goto(`/clubs/${club.id}/events/${id}`)
    await page.getByRole('button', { name: 'Hủy sự kiện' }).click()
    const dialog = page.getByRole('dialog', { name: 'Hủy sự kiện' })
    const fund = dialog.getByRole('region', { name: 'Quỹ sự kiện' })
    await expect(fund.getByText('Số dư', { exact: true })).toBeVisible()
    await expect(fund.getByText('Tạm ứng đang mở')).toBeVisible()
    await expect(fund.getByText(/trừ khoản Hoàn trả/)).toBeVisible()
    await dialog.getByRole('textbox', { name: /Lý do hủy/ }).fill('Hội trường cần sửa chữa.')
    await snap(page, testInfo, 'cancelEventFund', { fullPage: false })
    await dialog.getByRole('button', { name: 'Hủy sự kiện' }).click()
    await expect(dialog).toHaveCount(0)
    await page.getByRole('tab', { name: 'Quỹ' }).click()
    await expect(page.getByRole('button', { name: 'Đề xuất tạm ứng' })).toHaveCount(0)
    await expect(page.getByText(/quỹ không nhận khoản chi hay tạm ứng mới, trừ khoản Hoàn trả/)).toBeVisible()
  })
  test('danh sách và tổng quan CLB', async ({ page, club }, testInfo) => {
    await openRegistrationEvent(page, club)
    await page.goto(`/clubs/${club.id}`)
    await expect(page.getByText('Việc gần hạn nhất')).toBeVisible()
    await snap(page, testInfo, 'clubDashboard')
    await page.goto(`/clubs/${club.id}/events`)
    await expect(page.getByRole('heading', { name: 'Sự kiện', exact: true })).toBeVisible()
    await expect(page.getByText('Sự kiện kiểm thử đăng ký')).toBeVisible()
    await snap(page, testInfo, 'eventList')
  })
  test('thành viên đăng ký nhận chỗ cuối cùng', async ({ page, club, account, member }, testInfo) => {
    const id = await openRegistrationEvent(page, club)
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/events/${id}?tab=registrations`)
    await expect(page.getByText('Còn 1 chỗ')).toBeVisible()
    await page.getByRole('button', { name: 'Đăng ký tham dự' }).click()
    await expect(page.getByText('Đăng ký thành công, bạn đã có chỗ.')).toBeVisible()
    await expect(page.getByText('Bạn đã đăng ký')).toBeVisible()
    await snap(page, testInfo, 'eventRegistered')
  })

  test('người giữ chỗ hủy đăng ký, người đầu danh sách chờ được nhận chỗ và có thông báo', async ({ page, club, account, member, secondMember }, testInfo) => {
    const id = await openRegistrationEvent(page, club)
    const registrations = `/clubs/${club.id}/events/${id}?tab=registrations`
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(registrations)
    await page.getByRole('button', { name: 'Đăng ký tham dự' }).click()
    await settleToast(page, 'Đăng ký thành công, bạn đã có chỗ.')
    await switchUser(page, member.fullName, secondMember.email, secondMember.password)
    await page.goto(registrations)
    await page.getByRole('button', { name: 'Vào danh sách chờ' }).click()
    await expect(page.getByRole('region', { name: 'Tình hình đăng ký' }).getByText('Danh sách chờ - #1')).toBeVisible()
    await switchUser(page, secondMember.fullName, member.email, member.password)
    await page.goto(registrations)
    await expect(page.getByText(/^Hủy được đến \d{2}:\d{2} \d{2}\/\d{2}\/\d{4}\.$/)).toBeVisible()
    await page.getByRole('button', { name: 'Hủy đăng ký' }).click()
    const confirm = page.getByRole('dialog', { name: 'Hủy đăng ký?' })
    await expect(confirm.getByText(/người đầu danh sách chờ được nhận chỗ thay/)).toBeVisible()
    await snap(page, testInfo, 'eventCancelRegistration', { fullPage: false })
    await confirm.getByRole('button', { name: 'Hủy đăng ký' }).click()
    await settleToast(page, 'Đã hủy đăng ký.')
    await expect(page.getByRole('button', { name: 'Vào danh sách chờ' })).toBeVisible()
    await switchUser(page, member.fullName, secondMember.email, secondMember.password)
    await openNotification(page, /Bạn đã được nhận chỗ: Sự kiện kiểm thử đăng ký/)
    await page.getByRole('tab', { name: 'Đăng ký' }).click()
    await expect(page.getByText(/^Được đôn từ danh sách chờ lúc /)).toBeVisible()
    await expect(page.getByText('Đã đăng xuất.')).toBeHidden({ timeout: 10_000 })
    await page.getByRole('region', { name: 'Tình hình đăng ký' }).scrollIntoViewIfNeeded()
    await snap(page, testInfo, 'eventPromotedFromWaitlist', { fullPage: false })
  })

  test('Trưởng BTC dời giờ, người giữ chỗ nhận thông báo rồi xác nhận lại', async ({ page, club, account, member }, testInfo) => {
    const id = await openRegistrationEvent(page, club)
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/events/${id}?tab=registrations`)
    await page.getByRole('button', { name: 'Đăng ký tham dự' }).click()
    await settleToast(page, 'Đăng ký thành công, bạn đã có chỗ.')
    await switchUser(page, member.fullName, account.email, account.password)
    await page.goto(`/clubs/${club.id}/events/${id}`)
    await page.getByRole('button', { name: 'Dời thời gian' }).click()
    const sheet = page.getByRole('dialog', { name: 'Dời thời gian' })
    await expect(sheet.getByText(/^1 người đang giữ chỗ sẽ chuyển sang Chờ xác nhận lại/)).toBeVisible()
    const inTwoWeeks = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', day: '2-digit', month: '2-digit', year: 'numeric' }).format(Date.now() + 14 * 86_400_000)
    for (const label of ['Bắt đầu mới', 'Kết thúc mới']) await sheet.getByRole('textbox', { name: label, exact: true }).fill(inTwoWeeks)
    await sheet.getByRole('textbox', { name: 'Giờ bắt đầu mới' }).fill('18:00')
    await sheet.getByRole('textbox', { name: 'Giờ kết thúc mới' }).fill('21:00')
    await sheet.getByRole('textbox', { name: 'Lý do' }).fill('Hội trường bận sửa chữa hệ thống điện.')
    await snap(page, testInfo, 'eventReschedule', { fullPage: false })
    await sheet.getByRole('button', { name: 'Dời thời gian' }).click()
    await settleToast(page, 'Đã dời thời gian. 1 người giữ chỗ cần xác nhận lại.')
    const banner = page.getByText(/^Đã dời từ .+ sang 18:00 – 21:00, /)
    await expect(banner).toBeVisible()
    await banner.scrollIntoViewIfNeeded()
    await snap(page, testInfo, 'eventRescheduled', { fullPage: false })
    await switchUser(page, account.fullName, member.email, member.password)
    await openNotification(page, /Sự kiện dời thời gian: Sự kiện kiểm thử đăng ký/)
    await expect(page.getByText('Lý do: Hội trường bận sửa chữa hệ thống điện.')).toBeVisible()
    await page.getByRole('tab', { name: 'Đăng ký' }).click()
    const seat = page.getByRole('region', { name: 'Tình hình đăng ký' })
    await expect(seat.getByText('Chờ xác nhận lại', { exact: true })).toBeVisible()
    await expect(seat.getByText(/^Sự kiện đã dời giờ\. Xác nhận tham dự trước /)).toBeVisible()
    await expect(page.getByText('Đã đăng xuất.')).toBeHidden({ timeout: 10_000 })
    await seat.scrollIntoViewIfNeeded()
    await snap(page, testInfo, 'eventReconfirm', { fullPage: false })
    await seat.getByRole('button', { name: 'Xác nhận tham dự' }).click()
    await settleToast(page, 'Đã xác nhận tham dự theo giờ mới.')
    await expect(seat.getByText('Nhận chỗ', { exact: true })).toBeVisible()
    await expect(seat.getByRole('button', { name: 'Xác nhận tham dự' })).toHaveCount(0)
  })
  test('ban chủ nhiệm duyệt đề xuất, người đề xuất thành Trưởng BTC', async ({ page, club, account, member }, testInfo) => {
    await submitProposal(page, club, account, member)
    await expect(page.getByRole('heading', { name: 'Đề xuất sự kiện kiểm thử' })).toBeVisible()
    await snap(page, testInfo, 'eventPending')
    await page.getByRole('button', { name: 'Duyệt', exact: true }).click()
    const dialog = page.getByRole('dialog', { name: 'Duyệt đề xuất' })
    await expect(dialog.getByRole('combobox', { name: 'Trưởng BTC' })).toHaveValue(member.id)
    await dialog.getByRole('button', { name: 'Duyệt sự kiện' }).click()
    await expect(page.getByText('Đã duyệt sự kiện.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Mở đăng ký' })).toBeVisible()
  })

  test('từ chối bắt buộc lý do', async ({ page, club, account, member }) => {
    await submitProposal(page, club, account, member)
    await page.getByRole('button', { name: 'Từ chối' }).click()
    const dialog = page.getByRole('dialog', { name: 'Từ chối đề xuất' })
    await dialog.getByRole('button', { name: 'Từ chối' }).click()
    await expect(dialog.getByText('Vui lòng nhập ít nhất 5 ký tự.')).toBeVisible()
    await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Thiếu kế hoạch an toàn khi tổ chức sự kiện.')
    await dialog.getByRole('button', { name: 'Từ chối' }).click()
    await expect(page.getByText('Đề xuất bị từ chối:')).toBeVisible()
    await page.getByRole('link', { name: 'Tất cả sự kiện' }).click()
    const filters = await openFilters(page)
    await filters.getByRole('button', { name: 'Dự thảo' }).click()
    await closeFilters(page)
    await expect(page.getByRole('link', { name: /Đề xuất sự kiện kiểm thử/ })).toBeVisible()
  })
  test('xem sự kiện dạng danh sách và mở từ một dòng', async ({ page, club }, testInfo) => {
    const start = Date.now() + 7 * 86_400_000
    await apiWrite(page, `/clubs/${club.id}/events`, {
      name: 'Sự kiện kiểm thử danh sách', description: 'Sự kiện kiểm thử.',
      startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
      format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: null,
      registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
    })
    await page.goto(`/clubs/${club.id}/events`)
    const toggle = page.getByRole('group', { name: 'Kiểu hiển thị' })
    await toggle.getByRole('button', { name: 'Danh sách' }).click()
    await expect(toggle.getByRole('button', { name: 'Danh sách' })).toHaveAttribute('aria-pressed', 'true')
    await expect(page).toHaveURL(/layout=list/)
    if (testInfo.project.name === 'desktop1440') {
      const table = page.getByRole('table')
      await expect(table.getByRole('columnheader', { name: 'Trưởng BTC' })).toBeVisible()
      await expect(table.getByRole('row', { name: /Sự kiện kiểm thử danh sách/ })).toBeVisible()
    }
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'eventListRows')
    await page.getByRole('link', { name: /Sự kiện kiểm thử danh sách/ }).click()
    await expect(page.getByRole('heading', { name: 'Sự kiện kiểm thử danh sách' })).toBeVisible()
    await page.goBack()
    await expect(page.getByRole('group', { name: 'Kiểu hiển thị' }).getByRole('button', { name: 'Danh sách' })).toHaveAttribute('aria-pressed', 'true')
  })
  test('ban chủ nhiệm tạo sự kiện, được duyệt ngay', async ({ page, club, member }, testInfo) => {
    await page.goto(`/clubs/${club.id}/events`)
    await page.getByRole('button', { name: 'Tạo sự kiện' }).click()
    const sheet = page.getByRole('dialog', { name: 'Tạo sự kiện' })
    await sheet.getByRole('textbox', { name: 'Tên sự kiện' }).fill('Buổi tập mở cho tân thành viên')
    await sheet.getByRole('combobox', { name: 'Địa điểm' }).selectOption('Phòng tập nhạc tầng 1')
    await sheet.getByRole('textbox', { name: 'Số chỗ' }).fill('20')
    await sheet.getByRole('combobox', { name: 'Trưởng BTC' }).selectOption({ label: `${member.fullName} - Ban Kiểm thử` })
    await snap(page, testInfo, 'eventForm')
    await sheet.getByRole('button', { name: 'Tạo sự kiện' }).click()
    await expect(page.getByRole('heading', { name: 'Buổi tập mở cho tân thành viên' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Mở đăng ký' })).toBeVisible()
  })

  test('Trưởng BTC lập tiểu ban và mời thành viên', async ({ page, club, member, secondMember }, testInfo) => {
    const id = await openRegistrationEvent(page, club)
    await apiWrite(page, `/clubs/${club.id}/events/${id}/subcommittees`, { name: 'Hậu cần', description: '', quota: 3, leadUserId: null })
    await page.goto(`/clubs/${club.id}/events/${id}?tab=staff`)
    await expect(page.getByRole('heading', { name: 'Tiểu ban Hậu cần' })).toBeVisible()
    await page.getByRole('button', { name: 'Lập tiểu ban' }).click()
    const create = page.getByRole('dialog', { name: 'Lập tiểu ban' })
    await create.getByRole('textbox', { name: 'Tên tiểu ban' }).fill('Lễ tân')
    await create.getByRole('textbox', { name: 'Chỉ tiêu nhân sự' }).fill('2')
    await create.getByRole('combobox', { name: 'Trưởng tiểu ban' }).selectOption({ label: `${member.fullName} - Ban Kiểm thử` })
    await create.getByRole('button', { name: 'Lập tiểu ban' }).click()
    await expect(page.getByText('Đã lập tiểu ban Lễ tân.')).toBeVisible()
    const card = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: 'Tiểu ban Lễ tân' }) })
    await card.getByRole('button', { name: 'Mời' }).click()
    const invite = page.getByRole('dialog', { name: 'Mời vào tiểu ban Lễ tân' })
    await invite.getByRole('searchbox', { name: 'Tìm thành viên' }).fill(secondMember.fullName)
    await invite.getByRole('listitem').filter({ hasText: secondMember.fullName }).getByRole('button', { name: 'Thêm' }).click()
    await expect(page.getByText(`Đã thêm ${secondMember.fullName} vào tiểu ban Lễ tân.`)).toBeVisible()
    await page.keyboard.press('Escape')
    await snap(page, testInfo, 'eventStaff')
  })

  test('thành viên thường đề xuất và không thấy danh sách tham dự', async ({ page, club, account, member }, testInfo) => {
    const start = Date.now() + 7 * 86_400_000
    const event = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/events`, {
      name: 'Sự kiện kiểm thử quyền xem', description: 'Sự kiện kiểm thử.',
      startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
      format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 20,
      registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
    })
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/events`)
    await expect(page.getByRole('button', { name: 'Đề xuất sự kiện' })).toBeVisible()
    await page.goto(`/clubs/${club.id}/events/${event.id}?tab=registrations`)
    await expect(page.getByText('Sự kiện hiện không nhận đăng ký.')).toBeVisible()
    await expect(page.getByText('Danh sách tham dự')).toHaveCount(0)
    await snap(page, testInfo, 'eventMemberView')
  })

  test('giao diện tối', async ({ page, club }, testInfo) => {
    const start = Date.now() + 7 * 86_400_000
    const event = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/events`, {
      name: 'Sự kiện kiểm thử giao diện tối', description: 'Sự kiện kiểm thử.',
      startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
      format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: null,
      registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
    })
    await useDarkTheme(page)
    await page.goto(`/clubs/${club.id}/events/${event.id}`)
    await expect(page.getByRole('heading', { name: 'Sự kiện kiểm thử giao diện tối' })).toBeVisible()
    await snap(page, testInfo, 'eventDetailDark')
  })

  test('người tổ chức đổi ảnh bìa, thành viên thường không thấy nút', async ({ page, club, account, member }, testInfo) => {
    const onePixelPng = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64')
    const start = Date.now() + 7 * 86_400_000
    const event = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/events`, {
      name: 'Sự kiện kiểm thử ảnh bìa', description: 'Sự kiện kiểm thử.',
      startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
      format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: null,
      registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
    })
    await page.goto(`/clubs/${club.id}/events/${event.id}`)
    const cover = page.locator(`img[src^="/api/v1/public/events/${event.id}/cover"]`)
    await expect(cover).toHaveCount(0)
    await page.getByLabel('Chọn ảnh bìa sự kiện').setInputFiles({ name: 'bia-cu.png', mimeType: 'image/png', buffer: onePixelPng })
    await expect(page.getByText('Đã cập nhật ảnh bìa sự kiện.')).toBeVisible()
    await expect(cover).toHaveCount(1)
    const previous = await cover.getAttribute('src')
    await snap(page, testInfo, 'eventCover', { fullPage: false })
    await page.getByLabel('Chọn ảnh bìa sự kiện').setInputFiles({ name: 'bia-moi.png', mimeType: 'image/png', buffer: onePixelPng })
    await expect(cover).not.toHaveAttribute('src', previous ?? '')
    await page.getByLabel('Chọn ảnh bìa sự kiện').setInputFiles({ name: 'bia.gif', mimeType: 'image/gif', buffer: onePixelPng })
    await expect(page.getByText('Ảnh bìa sự kiện chỉ nhận tệp JPG hoặc PNG.')).toBeVisible()
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/events/${event.id}`)
    await expect(page.getByRole('heading', { name: 'Sự kiện kiểm thử ảnh bìa' })).toBeVisible()
    await expect(cover).toHaveCount(1)
    await expect(page.getByRole('button', { name: 'Đổi ảnh bìa' })).toHaveCount(0)
  })
})
