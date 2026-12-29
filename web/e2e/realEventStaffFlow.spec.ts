import type { Page } from '@playwright/test'
import { apiWrite, createClub, createVerifiedAccount, expect, test, type Club } from './realFixtures.ts'
import { expectNoHorizontalScroll, loginAs, settleToast } from './helpers.ts'

async function createStaffEvent(page: Page, club: Club) {
  const start = Date.now() + 7 * 86_400_000
  const event = await apiWrite<{ id: string; version: number }>(page, `/clubs/${club.id}/events`, {
    name: 'Sự kiện nhân sự kiểm thử', description: 'Sự kiện dành cho kiểm thử nhân sự.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 20,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
  })
  await apiWrite(page, `/clubs/${club.id}/events/${event.id}/transitions`, { action: 'OPEN_REGISTRATION', version: event.version })
  const path = `/clubs/${club.id}/events/${event.id}`
  const sub = await apiWrite<{ id: string }>(page, `${path}/subcommittees`, {
    name: 'Hậu cần', description: 'Chuẩn bị địa điểm.', quota: 1, leadUserId: null,
  })
  return { path, sub }
}

test('thêm cộng tác viên ngoài CLB và giới hạn quyền xem sự kiện', async ({ page, club, member, browser, baseURL, playwright }) => {
  const { path } = await createStaffEvent(page, club)
  const guest = await createVerifiedAccount(browser, baseURL, playwright)
  await page.goto(`${path}?tab=staff`)
  const card = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: 'Tiểu ban Hậu cần' }) })
  await card.getByRole('button', { name: 'Thêm CTV vào tiểu ban Hậu cần' }).click()
  const dialog = page.getByRole('dialog', { name: 'Thêm cộng tác viên vào tiểu ban Hậu cần' })
  await dialog.getByRole('textbox', { name: 'Email tài khoản' }).fill(member.email)
  await dialog.getByRole('button', { name: 'Thêm cộng tác viên' }).click()
  await expect(dialog.getByText(/đã là thành viên của CLB/)).toBeVisible()
  await dialog.getByRole('textbox', { name: 'Email tài khoản' }).fill(guest.email)
  await dialog.getByRole('button', { name: 'Thêm cộng tác viên' }).click()
  await settleToast(page, 'Đã thêm cộng tác viên vào tiểu ban Hậu cần.')
  await expect(card).toContainText(guest.fullName)
  await expect(card.getByText('CTV', { exact: true })).toBeVisible()

  const context = await browser.newContext({ baseURL })
  try {
    const guestPage = await context.newPage()
    await loginAs(guestPage, guest.email, guest.password)
    await guestPage.goto(path)
    await expect(guestPage.getByRole('heading', { name: 'Sự kiện nhân sự kiểm thử', level: 1 })).toBeVisible()
    await expect(guestPage.getByRole('tab', { name: 'Ban tổ chức' })).toBeVisible()
    await expectNoHorizontalScroll(guestPage)
    await guestPage.goto(`/clubs/${club.id}/members`)
    await expect(guestPage.getByText(/Bạn là khách ban tổ chức của/)).toBeVisible()
    const response = await guestPage.request.get(`/api/v1${path}/subcommittees`)
    expect(response.ok()).toBe(true)
  } finally {
    await context.close()
  }
})

test('CLB nhận lời đồng tổ chức, xem giới hạn và bị gỡ cùng nhân sự', async ({ page, club, browser, baseURL, playwright }) => {
  const { path } = await createStaffEvent(page, club)
  const host = await createVerifiedAccount(browser, baseURL, playwright)
  const context = await browser.newContext({ baseURL })
  try {
    const hostPage = await context.newPage()
    await loginAs(hostPage, host.email, host.password)
    const coClub = await createClub(hostPage)
    await apiWrite(page, `${path}/co-hosts`, { clubId: coClub.id, message: 'Cùng tổ chức sự kiện nhé.' })
    await hostPage.goto(`/clubs/${coClub.id}/events?tab=shared`)
    const pending = hostPage.getByRole('region', { name: 'Chờ trả lời (1)' })
    await expect(pending).toContainText(club.name)
    await pending.getByRole('button', { name: 'Chấp nhận đồng tổ chức Sự kiện nhân sự kiểm thử' }).click()
    await expect(hostPage.getByRole('region', { name: 'Đang đồng tổ chức (1)' })).toBeVisible()
    const sharedLink = hostPage.getByRole('link', { name: 'Xem sự kiện Sự kiện nhân sự kiểm thử' })
    await sharedLink.click()
    await expect(hostPage.getByRole('note')).toContainText(coClub.name)
    const tabs = hostPage.getByRole('tablist', { name: 'Nội dung sự kiện' })
    await expect(tabs.getByRole('tab', { name: 'Điểm danh' })).toHaveCount(0)
    await tabs.getByRole('tab', { name: 'Báo cáo' }).click()
    await expect(hostPage.getByRole('region', { name: 'Tiến độ chung' })).toBeVisible()
    await expect(hostPage.getByRole('region', { name: 'Theo người' })).toHaveCount(0)
    await tabs.getByRole('tab', { name: 'Ban tổ chức' }).click()
    await expect(hostPage.getByRole('heading', { name: 'Tiểu ban Hậu cần' })).toBeVisible()
    await expect(hostPage.getByRole('button', { name: 'Lập tiểu ban' })).toHaveCount(0)
    await expect(hostPage.getByRole('button', { name: 'Mời CLB' })).toHaveCount(0)
    await tabs.getByRole('tab', { name: 'Quỹ' }).click()
    await expect(hostPage.getByRole('button', { name: 'Ghi khoản thu' })).toHaveCount(0)
    await expectNoHorizontalScroll(hostPage)

    await page.goto(`${path}?tab=staff`)
    const section = page.getByRole('heading', { name: 'CLB đồng tổ chức' }).locator('..').locator('..')
    await expect(section).toContainText(coClub.name)
    const card = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: 'Tiểu ban Hậu cần' }) })
    await card.getByRole('button', { name: 'Mời thành viên vào tiểu ban Hậu cần' }).click()
    const dialog = page.getByRole('dialog', { name: 'Mời vào tiểu ban Hậu cần' })
    await dialog.getByRole('combobox', { name: 'Nguồn nhân sự' }).selectOption({ label: `${coClub.name} (đồng tổ chức)` })
    await dialog.getByRole('listitem').filter({ hasText: host.fullName }).getByRole('button', { name: 'Thêm' }).click()
    await expect(card).toContainText(coClub.name)
    await page.keyboard.press('Escape')
    await expect(section).toContainText('1 nhân sự trong BTC')
    await section.getByRole('button', { name: `Gỡ ${coClub.name} khỏi ban tổ chức` }).click()
    const removal = page.getByRole('dialog', { name: `Gỡ ${coClub.name}` })
    await removal.getByRole('textbox', { name: /Lý do/ }).fill('Đổi kế hoạch chương trình.')
    await removal.getByRole('button', { name: 'Gỡ CLB' }).click()
    await expect(section).toContainText('Lý do gỡ: Đổi kế hoạch chương trình.')
    await expect(card.getByText(host.fullName)).toHaveCount(0)
  } finally {
    await context.close()
  }
})

test('mở đăng ký tiểu ban, xin và duyệt vượt chỉ tiêu', async ({ page, club, member, secondMember, browser, baseURL }) => {
  const { path } = await createStaffEvent(page, club)
  await page.goto(`${path}?tab=staff`)
  await page.getByRole('switch', { name: 'Mở cho thành viên tự đăng ký' }).click()
  await settleToast(page, 'Đã mở cho thành viên tự đăng ký.')
  await expect(page.getByRole('switch', { name: 'Mở cho thành viên tự đăng ký' })).toBeChecked()
  const memberContext = await browser.newContext({ baseURL })
  const secondContext = await browser.newContext({ baseURL })
  try {
    const memberPage = await memberContext.newPage()
    const secondPage = await secondContext.newPage()
    await loginAs(memberPage, member.email, member.password)
    await memberPage.goto(path)
    const signup = memberPage.getByRole('region', { name: 'Tham gia ban tổ chức' })
    await signup.getByRole('radio', { name: /Tiểu ban Hậu cần/ }).check()
    await signup.getByRole('button', { name: 'Đăng ký vào tiểu ban' }).click()
    await expect(signup).toContainText('Bạn đang ở tiểu ban Hậu cần.')

    await loginAs(secondPage, secondMember.email, secondMember.password)
    await secondPage.goto(path)
    const request = secondPage.getByRole('region', { name: 'Tham gia ban tổ chức' })
    await request.getByRole('radio', { name: /Tiểu ban Hậu cần/ }).check()
    await expect(request).toContainText('Đủ chỉ tiêu 1/1')
    await request.getByRole('textbox', { name: 'Lời nhắn gửi Trưởng BTC' }).fill('Mình có thể hỗ trợ vận chuyển.')
    await request.getByRole('button', { name: 'Gửi yêu cầu vượt chỉ tiêu' }).click()
    await expect(request).toContainText('đang chờ Trưởng BTC duyệt')
    await page.reload()
    const requests = page.getByRole('region', { name: 'Yêu cầu vượt chỉ tiêu (1)' })
    await expect(requests).toContainText('Mình có thể hỗ trợ vận chuyển.')
    await requests.getByRole('button', { name: `Duyệt ${secondMember.fullName}` }).click()
    const card = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: 'Tiểu ban Hậu cần' }) })
    await expect(card).toContainText(member.fullName)
    await expect(card.getByRole('listitem').filter({ hasText: secondMember.fullName })).toContainText('Vượt chỉ tiêu')
    await expectNoHorizontalScroll(page)
    await expectNoHorizontalScroll(secondPage)
  } finally {
    await Promise.all([memberContext.close(), secondContext.close()])
  }
})
