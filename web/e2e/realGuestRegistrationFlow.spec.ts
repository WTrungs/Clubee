import { apiWrite, expect, test } from './realFixtures.ts'
import { settleToast, snap } from './helpers.ts'

test('khách đăng ký bằng email, nhận mã QR, mở vé rồi tự hủy (FR-EVT-12)', async ({ page, browser, baseURL, club }, testInfo) => {
  const start = Date.now() + 7 * 86_400_000
  const event = await apiWrite<{ id: string; version: number }>(page, `/clubs/${club.id}/events`, {
    name: 'Sự kiện khách mời kiểm thử', description: 'Sự kiện dành cho khách mời.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 20,
    registrationDeadline: null, openToGuests: true, publicActivity: true, leadUserId: null,
  })
  await apiWrite(page, `/clubs/${club.id}/events/${event.id}/transitions`, {
    action: 'OPEN_REGISTRATION', version: event.version, leadUserId: null, reason: null,
  })
  const context = await browser.newContext({ baseURL, viewport: page.viewportSize() ?? undefined })
  try {
    const guest = await context.newPage()
    await guest.goto(`/explore/events/${event.id}`)
    await expect(guest.getByRole('heading', { name: 'Sự kiện khách mời kiểm thử', level: 1 })).toBeVisible()
    const form = guest.getByRole('region', { name: 'Đăng ký tham dự' })
    await form.getByRole('textbox', { name: 'Họ tên' }).fill('Bạn Khách Kiểm Thử')
    await form.getByRole('button', { name: 'Đăng ký tham dự' }).click()
    await expect(form.getByRole('alert').filter({ hasText: 'Nhập email hoặc số điện thoại để nhận mã tham dự.' })).toBeVisible()
    await form.getByRole('textbox', { name: 'Email' }).fill(`guest.${crypto.randomUUID()}@demo.test`)
    await snap(guest, testInfo, 'guestForm')
    await form.getByRole('button', { name: 'Đăng ký tham dự' }).click()
    const done = guest.getByRole('region', { name: 'Đăng ký thành công' })
    await expect(done.getByText('Đã nhận chỗ')).toBeVisible()
    await expect(done.getByRole('img', { name: /Mã QR tham dự/ })).toBeVisible()
    await expect(done.getByText('Mã tham dự Sự kiện khách mời kiểm thử')).toBeVisible()
    await expect(done.getByText('Mã tham dự đã gửi tới g***@demo.test', { exact: false })).toBeVisible()
    await snap(guest, testInfo, 'guestRegistered')
    await done.getByRole('link', { name: 'Mở vé của tôi' }).click()
    await expect(guest.getByRole('heading', { name: 'Vé tham dự', level: 1 })).toBeVisible()
    await expect(guest.getByText('Đã nhận chỗ')).toBeVisible()
    await snap(guest, testInfo, 'guestPass')
    await guest.getByRole('button', { name: 'Hủy đăng ký' }).click()
    await guest.getByRole('dialog', { name: 'Hủy đăng ký?' }).getByRole('button', { name: 'Hủy đăng ký' }).click()
    await settleToast(guest, 'Đã hủy đăng ký.')
    await expect(guest.getByText('Đã hủy đăng ký', { exact: true })).toBeVisible()
    await expect(guest.getByRole('button', { name: 'Hủy đăng ký' })).toHaveCount(0)
  } finally {
    await context.close()
  }
})

test('người tổ chức tra khách theo mã và ghi có mặt', async ({ page, club }, testInfo) => {
  const start = Date.now() + 5 * 60_000
  const event = await apiWrite<{ id: string; version: number }>(page, `/clubs/${club.id}/events`, {
    name: 'Sự kiện điểm danh khách', description: 'Sự kiện dành cho kiểm thử điểm danh khách.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 20,
    registrationDeadline: null, openToGuests: true, publicActivity: true, leadUserId: null,
  })
  await apiWrite(page, `/clubs/${club.id}/events/${event.id}/transitions`, {
    action: 'OPEN_REGISTRATION', version: event.version, leadUserId: null, reason: null,
  })
  const guest = await apiWrite<{ code: string }>(page, `/public/events/${event.id}/guest-registrations`, {
    fullName: 'Bạn Khách Kiểm Thử', email: `guest.${crypto.randomUUID()}@demo.test`, phone: null,
  })
  await page.goto(`/clubs/${club.id}/events/${event.id}?tab=attendance`)
  const guests = page.getByRole('region', { name: 'Khách mời' })
  await guests.getByRole('searchbox', { name: 'Tra khách mời' }).fill(guest.code)
  const list = guests.getByRole('list', { name: 'Danh sách khách mời' })
  await expect(list.getByRole('listitem')).toHaveCount(1)
  await expect(list).toContainText('g***@demo.test')
  await list.getByRole('button', { name: 'Ghi có mặt: Bạn Khách Kiểm Thử' }).click()
  await settleToast(page, 'Đã ghi có mặt: Bạn Khách Kiểm Thử.')
  await expect(list.getByText(/Có mặt/)).toBeVisible()
  await snap(page, testInfo, 'guestCheckIn')
  await page.getByRole('tab', { name: 'Đăng ký' }).click()
  await expect(page.getByText('Khách mời', { exact: true }).first()).toBeVisible()
})
