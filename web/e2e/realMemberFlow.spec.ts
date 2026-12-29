import { apiWrite, assignDepartmentHead, createJoinRequest, createVerifiedAccount, expect, test, type Club, type Member } from './realFixtures.ts'
import type { Page } from '@playwright/test'
import { addTaskCollaborator } from './realTaskFixtures.ts'
import { closeFilters, detailPage, goBack, openFilters, openNavLink, snap, switchUser, useDarkTheme } from './helpers.ts'

async function prepareRemoval(page: Page, club: Club, member: Member): Promise<string> {
  await assignDepartmentHead(page, club, member)
  await apiWrite(page, `/clubs/${club.id}/tasks`, {
    scopeType: 'CLUB', scopeId: null, title: 'Việc cần giao lại',
    description: 'Việc kiểm thử tồn đọng.', ownerId: member.id, collaboratorIds: [], startAt: null,
    dueAt: new Date(Date.now() + 7 * 86_400_000).toISOString(), prerequisiteIds: [], priority: 'MEDIUM',
  })
  const start = Date.now() + 7 * 86_400_000
  const event = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/events`, {
    name: 'Sự kiện bàn giao', description: 'Sự kiện kiểm thử tồn đọng.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: null,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: member.id,
  })
  return event.id
}

async function removeMember(page: Page, club: Club, member: Member) {
  await page.goto(`/clubs/${club.id}/members`)
  await page.getByRole('button', { name: new RegExp(member.fullName) }).click()
  const sheet = await detailPage(page, member.fullName)
  await sheet.getByRole('button', { name: 'Đưa ra khỏi CLB' }).click()
  const dialog = page.getByRole('dialog', { name: 'Đưa ra khỏi CLB' })
  await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Điều chỉnh thành viên kiểm thử.')
  await dialog.getByRole('button', { name: 'Đưa ra khỏi CLB' }).click()
  await expect(sheet.getByText(/mục tồn đọng/)).toBeVisible()
  return sheet
}

test.describe('Thành viên với API thật', () => {
  test('thành viên gửi yêu cầu gia nhập, CLB dùng MSSV từ hồ sơ', async ({ page, browser, baseURL, playwright, club, account }, testInfo) => {
    test.slow()
    const applicant = await createVerifiedAccount(browser, baseURL, playwright)
    await switchUser(page, account.fullName, applicant.email, applicant.password)
    await page.goto('/directory')
    await page.getByRole('searchbox', { name: 'Tìm CLB' }).fill(club.name)
    const card = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: club.name }) })
    await card.getByRole('button', { name: 'Xin gia nhập' }).click()
    const dialog = page.getByRole('dialog', { name: `Xin gia nhập ${club.name}` })
    await dialog.getByRole('textbox', { name: 'Lời giới thiệu' }).fill('Mình muốn tham gia các hoạt động của CLB.')
    await expect(dialog.getByText(`CLB dùng MSSV ${applicant.studentId}`, { exact: false })).toBeVisible()
    await snap(page, testInfo, 'joinRequestForm')
    await dialog.getByRole('button', { name: 'Gửi yêu cầu' }).click()
    await expect(card.getByText('Đang chờ ban chủ nhiệm duyệt')).toBeVisible()
    await openNavLink(page, 'CLB của tôi')
    await expect(page.getByText('Đang chờ ban chủ nhiệm duyệt')).toBeVisible()
  })

  test('ban chủ nhiệm duyệt kèm ban chính và từ chối kèm lý do', async ({ page, browser, baseURL, playwright, club }, testInfo) => {
    test.slow()
    const accepted = await createJoinRequest(browser, baseURL, playwright, club)
    const rejected = await createJoinRequest(browser, baseURL, playwright, club)
    await apiWrite(page, `/clubs/${club.id}/departments`, { name: 'Kiểm thử', description: 'Ban nhận thành viên.' })
    await page.goto(`/clubs/${club.id}/members?tab=requests`)
    const row = (name: string) => page.getByRole('listitem').filter({ has: page.getByRole('heading', { name }) })
    await expect(row(accepted.fullName)).toBeVisible()
    await snap(page, testInfo, 'joinRequests')
    await row(accepted.fullName).getByRole('button', { name: 'Duyệt' }).click()
    const approve = page.getByRole('dialog', { name: 'Duyệt yêu cầu gia nhập' })
    await approve.getByRole('button', { name: 'Duyệt', exact: true }).click()
    await expect(approve.getByText('Chọn ban chính cho thành viên.')).toBeVisible()
    await approve.getByRole('combobox', { name: 'Ban chính' }).selectOption({ label: 'Kiểm thử' })
    await expect(approve.getByRole('radio', { name: 'Thử việc' })).toBeChecked()
    await approve.getByRole('button', { name: 'Duyệt', exact: true }).click()
    await expect(page.getByText(`Đã duyệt ${accepted.fullName} vào CLB (Thử việc).`)).toBeVisible()
    await row(rejected.fullName).getByRole('button', { name: 'Từ chối' }).click()
    const reject = page.getByRole('dialog', { name: 'Từ chối yêu cầu gia nhập' })
    await reject.getByRole('button', { name: 'Từ chối' }).click()
    await expect(reject.getByText('Vui lòng nhập ít nhất 5 ký tự.')).toBeVisible()
    await reject.getByRole('textbox', { name: 'Lý do' }).fill('Đợt này CLB đã đủ người.')
    await reject.getByRole('button', { name: 'Từ chối' }).click()
    await expect(page.getByText(`Đã từ chối yêu cầu của ${rejected.fullName}.`)).toBeVisible()
    await expect(page.getByText('Không có yêu cầu nào đang chờ')).toBeVisible()
    await page.getByRole('tab', { name: 'Thành viên', exact: true }).click()
    await expect(page.getByRole('button', { name: new RegExp(accepted.fullName) })).toBeVisible()
  })

  test('link cũ ?member= chuyển sang chi tiết và giữ bộ lọc khi quay lại', async ({ page, club, member }) => {
    await page.goto(`/clubs/${club.id}/members?status=ACTIVE&member=${member.membershipId}`)
    await detailPage(page, member.fullName)
    await expect(page).toHaveURL(new RegExp(`/clubs/${club.id}/members/${member.membershipId}$`))
    await goBack(page)
    await expect(page).toHaveURL(/members\?status=ACTIVE$/)
    await page.getByRole('button', { name: new RegExp(member.fullName) }).click()
    await detailPage(page, member.fullName)
    await goBack(page)
    await expect(page).toHaveURL(/members\?status=ACTIVE$/)
  })

  test('giao diện tối', async ({ page, club, member }, testInfo) => {
    await useDarkTheme(page)
    await page.goto(`/clubs/${club.id}/members`)
    await expect(page.getByRole('heading', { name: 'Thành viên', exact: true })).toBeVisible()
    await snap(page, testInfo, 'membersDark')
    await page.getByRole('button', { name: new RegExp(member.fullName) }).click()
    await expect(await detailPage(page, member.fullName)).toBeVisible()
    await snap(page, testInfo, 'memberDetailDark')
  })

  test('đưa ra khỏi CLB thu hồi chức vụ ngay ở Sự kiện và Công việc', async ({ page, club, member, account }, testInfo) => {
    test.slow()
    const event = await prepareRemoval(page, club, member)
    await removeMember(page, club, member)
    await snap(page, testInfo, 'memberRemoved')
    await page.goto(`/clubs/${club.id}/events/${event}?tab=staff`)
    await expect(page.getByText(member.fullName)).toHaveCount(0)
    await page.goto(`/clubs/${club.id}/tasks`)
    await page.getByRole('button', { name: 'Giao việc' }).click()
    const assign = page.getByRole('dialog', { name: 'Giao việc' })
    await expect(assign.getByRole('combobox', { name: 'Người chính' }).locator('option', { hasText: member.fullName })).toHaveCount(0)
    expect(account.fullName).toBeTruthy()
  })

  test('ban chủ nhiệm xử lý hết tồn đọng của người bị đưa ra', async ({ page, club, account, member, secondMember }, testInfo) => {
    test.slow()
    const eventId = await prepareRemoval(page, club, member)
    await addTaskCollaborator(page, club, eventId, member, secondMember)
    await switchUser(page, account.fullName, member.email, member.password)
    await apiWrite(page, `/clubs/${club.id}/tasks`, {
      scopeType: 'EVENT', scopeId: eventId, title: 'Việc chờ nghiệm thu',
      description: 'Việc kiểm thử bàn giao người nghiệm thu.', ownerId: secondMember.id,
      collaboratorIds: [], startAt: null, dueAt: new Date(Date.now() + 7 * 86_400_000).toISOString(),
      prerequisiteIds: [], priority: 'MEDIUM',
    })
    await switchUser(page, member.fullName, account.email, account.password)
    const sheet = await removeMember(page, club, member)
    await sheet.getByRole('button', { name: 'Xử lý tồn đọng' }).click()
    const group = page.getByRole('list', { name: `Tồn đọng của ${member.fullName}` })
    await expect(group.getByRole('listitem').first()).toBeVisible()
    await snap(page, testInfo, 'backlogPanel')
    await group.getByRole('button', { name: /^Chỉ định người thay: Trưởng ban/ }).click()
    const appoint = page.getByRole('dialog', { name: 'Chỉ định người thay' })
    await appoint.getByRole('radio', { name: new RegExp(secondMember.fullName) }).check()
    await appoint.getByRole('button', { name: 'Chỉ định', exact: true }).click()
    await expect(appoint).toBeHidden()
    await group.getByRole('button', { name: 'Giao lại: Việc cần giao lại' }).click()
    const reassign = page.getByRole('dialog', { name: 'Giao lại việc' })
    await reassign.getByRole('radio', { name: new RegExp(secondMember.fullName) }).check()
    await reassign.getByRole('button', { name: 'Giao lại', exact: true }).click()
    await expect(reassign).toBeHidden()
    await group.getByRole('button', { name: 'Đổi người nghiệm thu: Việc chờ nghiệm thu' }).click()
    const review = page.getByRole('dialog', { name: 'Đổi người nghiệm thu' })
    await review.getByRole('radio', { name: new RegExp(account.fullName) }).check()
    await review.getByRole('button', { name: 'Đổi người nghiệm thu' }).click()
    await expect(review).toBeHidden()
    const dismiss = group.getByRole('button', { name: /^Không cần thay:/ }).first()
    await dismiss.click()
    const dialog = page.getByRole('dialog', { name: 'Không cần người thay' })
    await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Chức vụ sự kiện đã bàn giao cho ban chủ nhiệm.')
    await dialog.getByRole('button', { name: 'Ghi nhận' }).click()
    await expect(page.getByText('Không còn tồn đọng chờ xử lý')).toBeVisible()
    await (await openFilters(page)).getByRole('button', { name: 'Đã xử lý', exact: true }).click()
    await closeFilters(page)
    await expect(group.getByText(/Đã giao lại cho/)).toBeVisible()
    await expect(group.getByText(/Không cần thay:/)).toBeVisible()
  })
  test('ban chủ nhiệm xuất danh sách thành viên theo bộ lọc ra Excel (FR-MEM-11)', async ({ page, club, member, secondMember }, testInfo) => {
    const response = await page.request.get('/api/v1/clubs/' + club.id + '/members/' + secondMember.membershipId)
    expect(response.ok()).toBe(true)
    const detail = await response.json() as { version: number }
    await apiWrite(page, '/clubs/' + club.id + '/members/' + secondMember.membershipId + '/transitions', {
      action: 'PUT_ON_LEAVE', version: detail.version, reason: 'Tạm nghỉ để ôn thi.', departmentId: null,
    })
    await page.goto(`/clubs/${club.id}/members`)
    await expect(page.getByRole('heading', { name: 'Thành viên', level: 1 })).toBeVisible()
    await (await openFilters(page)).getByRole('button', { name: 'Tạm nghỉ', exact: true }).click()
    await closeFilters(page)
    await expect(page.getByRole('button', { name: new RegExp(secondMember.fullName) })).toBeVisible()
    await expect(page.getByRole('button', { name: new RegExp(member.fullName) })).toHaveCount(0)
    await snap(page, testInfo, 'membersExport', { fullPage: false })
    const download = page.waitForEvent('download')
    const request = page.waitForRequest((request) => new URL(request.url()).pathname.endsWith('/members/export'))
    await page.getByRole('button', { name: 'Xuất Excel' }).click()
    const file = await download
    expect(new URL((await request).url()).searchParams.get('status')).toBe('ON_LEAVE')
    expect(file.suggestedFilename()).toMatch(new RegExp(`^thanh-vien-${club.shortName.toLowerCase()}-\\d{4}-\\d{2}-\\d{2}\\.xlsx$`))
    await expect(page.getByText('Đã tạo tệp, trình duyệt đang tải về.')).toBeVisible()
  })

  test('thành viên thường không có nút xuất danh sách', async ({ page, account, club, member }) => {
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/members`)
    await expect(page.getByRole('heading', { name: 'Thành viên', level: 1 })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Xuất Excel' })).toHaveCount(0)
  })

  test('thành viên thường lọc danh sách và không thấy liên hệ', async ({ page, account, club, member, secondMember }, testInfo) => {
    const response = await page.request.get(`/api/v1/clubs/${club.id}/members/${secondMember.membershipId}`)
    expect(response.ok()).toBe(true)
    const detail = await response.json() as { version: number }
    await apiWrite(page, `/clubs/${club.id}/members/${secondMember.membershipId}/transitions`, {
      action: 'PUT_ON_LEAVE', version: detail.version, reason: 'Tạm nghỉ để ôn thi.', departmentId: null,
    })
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/members`)
    await expect(page.getByRole('heading', { name: 'Thành viên', exact: true })).toBeVisible()
    await expect(page.getByRole('button', { name: new RegExp(member.fullName) })).toBeVisible()
    await expect(page.getByRole('tab', { name: /Yêu cầu gia nhập/ })).toHaveCount(0)
    await expect(page.getByText('@demo.test')).toHaveCount(0)
    const filters = await openFilters(page)
    await filters.getByRole('button', { name: 'Tạm nghỉ', exact: true }).click()
    await snap(page, testInfo, 'membersFilterMenu')
    await closeFilters(page)
    await expect(page.getByRole('group', { name: 'Bộ lọc đang bật' }).getByText('Tạm nghỉ')).toBeVisible()
    await expect(page.getByRole('button', { name: new RegExp(secondMember.fullName) })).toBeVisible()
    await expect(page.getByRole('button', { name: new RegExp(member.fullName) })).toHaveCount(0)
    await snap(page, testInfo, 'membersFiltered')
  })

  test('ban chủ nhiệm xem liên hệ; cho tạm nghỉ người giữ chức bị chặn kèm lý do', async ({ page, club, member }, testInfo) => {
    await assignDepartmentHead(page, club, member)
    await page.goto(`/clubs/${club.id}/members`)
    await expect(page.getByText(member.email)).toBeVisible()
    await snap(page, testInfo, 'members')
    await page.getByRole('button', { name: new RegExp(member.fullName) }).click()
    const sheet = await detailPage(page, member.fullName)
    await expect(sheet.getByText('Lịch sử trạng thái')).toBeVisible()
    await snap(page, testInfo, 'memberDetail')
    await sheet.getByRole('button', { name: 'Cho tạm nghỉ' }).click()
    const dialog = page.getByRole('dialog', { name: 'Cho tạm nghỉ' })
    await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Bận thi cuối kỳ hai tuần.')
    await dialog.getByRole('button', { name: 'Cho tạm nghỉ' }).click()
    await expect(page.getByText(/đang giữ chức vụ thường trực \(Trưởng ban Kiểm thử\)/)).toBeVisible()
  })

  test('ban chủ nhiệm chuyển ban chính của một thành viên', async ({ page, club, member }, testInfo) => {
    await apiWrite(page, `/clubs/${club.id}/departments`, { name: 'Hậu cần', description: 'Ban nhận thành viên.' })
    await page.goto(`/clubs/${club.id}/members`)
    await page.getByRole('button', { name: new RegExp(member.fullName) }).click()
    const sheet = await detailPage(page, member.fullName)
    await sheet.getByRole('button', { name: 'Chuyển ban' }).click()
    const move = page.getByRole('dialog', { name: 'Chuyển ban chính' })
    await expect(move.getByRole('combobox', { name: 'Ban mới' }).locator('option', { hasText: 'Kiểm thử' })).toHaveCount(0)
    await move.getByRole('combobox', { name: 'Ban mới' }).selectOption({ label: 'Hậu cần' })
    await snap(page, testInfo, 'transferDepartment', { fullPage: false })
    await move.getByRole('button', { name: 'Chuyển ban' }).click()
    await expect(page.getByText(`Đã chuyển ${member.fullName} sang Ban Hậu cần.`)).toBeVisible()
    await expect(move).toBeHidden()
    await expect(sheet.getByText(/Ban Hậu cần - Chính thức/)).toBeVisible()
    await expect(sheet.getByText('Lịch sử ban chính')).toBeVisible()
    await expect(sheet.getByText('Ban Kiểm thử', { exact: true })).toBeVisible()
    await snap(page, testInfo, 'memberDepartmentHistory')
  })

  test('ban chủ nhiệm sửa chức danh, ghi chú; thành viên thường chỉ thấy chức danh', async ({ page, club, account, member, secondMember }, testInfo) => {
    await page.goto(`/clubs/${club.id}/members`)
    await page.getByRole('button', { name: new RegExp(member.fullName) }).click()
    const sheet = await detailPage(page, member.fullName)
    await expect(sheet.getByText('Chưa có ghi chú.')).toBeVisible()
    await sheet.getByRole('button', { name: 'Sửa thông tin' }).click()
    const form = page.getByRole('dialog', { name: 'Sửa thông tin thành viên' })
    await form.getByRole('textbox', { name: 'Chức danh hiển thị' }).fill('Trưởng nhóm nội dung')
    await form.getByRole('textbox', { name: 'Ghi chú nội bộ' }).fill('Đang kèm hai bạn thử việc viết bài.')
    const joinedOn = form.getByRole('textbox', { name: 'Ngày gia nhập' })
    const validDate = await joinedOn.inputValue()
    await joinedOn.fill('01/01/2010')
    await form.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(form.getByText(/Ngày gia nhập không được trước ngày thành lập CLB/)).toBeVisible()
    await joinedOn.fill(validDate)
    await snap(page, testInfo, 'memberInfoForm', { fullPage: false })
    await form.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(page.getByText(`Đã lưu thông tin của ${member.fullName}.`)).toBeVisible()
    await expect(form).toBeHidden()
    await expect(sheet.getByText('Trưởng nhóm nội dung - Ban Kiểm thử - Chính thức')).toBeVisible()
    await expect(sheet.getByText('Đang kèm hai bạn thử việc viết bài.')).toHaveCount(2)
    const history = sheet.getByRole('list').filter({ hasText: 'Chức danh hiển thị' })
    await expect(history.getByRole('listitem')).toHaveCount(2)
    await snap(page, testInfo, 'memberInfoSaved')
    await goBack(page)
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    await page.goto(`/clubs/${club.id}/members`)
    await expect(page.getByRole('button', { name: new RegExp(member.fullName) })).toContainText('Trưởng nhóm nội dung')
    await page.getByRole('button', { name: new RegExp(member.fullName) }).click()
    const seen = await detailPage(page, member.fullName)
    await expect(seen.getByText('Trưởng nhóm nội dung - Ban Kiểm thử - Chính thức')).toBeVisible()
    await expect(seen.getByText('Đang kèm hai bạn thử việc viết bài.')).toHaveCount(0)
    await expect(seen.getByRole('button', { name: 'Sửa thông tin' })).toHaveCount(0)
  })
})
