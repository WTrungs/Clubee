import { assignDepartmentHead, expect, test } from './realFixtures.ts'
import { closeSessionAttendance, createSession } from './realAttendanceFixtures.ts'
import { expectNoHorizontalScroll, loginAs, openNotification, settleToast, snap, switchUser } from './helpers.ts'

test('quá hạn thì trưởng ban chỉ xem, ban chủ nhiệm được sửa', async ({ page }) => {
  await loginAs(page, 'anh.nguyen@demo.test')
  await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
  const clubPath = new URL(page.url()).pathname
  const response = await page.request.get('/api/v1' + clubPath + '/sessions', {
    params: { when: 'PAST', q: 'Họp Ban Truyền thông – Kế hoạch truyền thông Mùa Đông' },
  })
  expect(response.ok()).toBe(true)
  const rows = await response.json() as { content: { id: string }[] }
  const id = rows.content[0]?.id
  if (!id) throw new Error('Không tìm thấy buổi điểm danh quá hạn')
  await switchUser(page, 'Nguyễn Minh Anh', 'linh.dang@demo.test')
  await page.goto(clubPath + '/sessions/' + id + '?tab=attendance')
  await expect(page.getByText(/Đã quá hạn sửa .+; chỉ ban chủ nhiệm sửa được/)).toBeVisible()
  await expect(page.getByRole('button', { name: /^Sửa điểm danh của/ })).toHaveCount(0)
  await switchUser(page, 'Đặng Khánh Linh', 'anh.nguyen@demo.test')
  await page.goto(clubPath + '/sessions/' + id + '?tab=attendance')
  await expect(page.getByText(/ban chủ nhiệm vẫn sửa được, mỗi lần sửa cần lý do/)).toBeVisible()
  await expect(page.getByRole('button', { name: /^Sửa điểm danh của/ }).first()).toBeVisible()
})

test('ban chủ nhiệm sửa điểm danh đã chốt, thêm người và báo cho thành viên', async ({ page, club, account, member, otherDepartmentMember }, testInfo) => {
  await assignDepartmentHead(page, club, member)
  const id = await createSession(page, club, member.departmentId, 'Buổi sửa điểm danh kiểm thử')
  await closeSessionAttendance(page, club, id)
  await page.goto(`/clubs/${club.id}/sessions/${id}?tab=attendance`)
  await page.getByRole('button', { name: `Sửa điểm danh của ${member.fullName}` }).click()
  const dialog = page.getByRole('dialog', { name: `Sửa điểm danh: ${member.fullName}` })
  await dialog.getByRole('radio', { name: 'Vắng có phép' }).click()
  await dialog.getByRole('textbox', { name: 'Lý do sửa' }).fill('Thành viên đã báo ốm trước buổi.')
  await snap(page, testInfo, 'attendanceEdit', { fullPage: false })
  await dialog.getByRole('button', { name: 'Lưu thay đổi' }).click()
  await settleToast(page, `Đã sửa thành Vắng có phép cho ${member.fullName}.`)
  await page.getByRole('button', { name: `Xem lịch sử sửa của ${member.fullName}` }).click()
  const history = page.getByRole('dialog', { name: `Lịch sử sửa: ${member.fullName}` })
  await expect(history.getByText('Thành viên đã báo ốm trước buổi.')).toBeVisible()
  await snap(page, testInfo, 'attendanceHistory', { fullPage: false })
  await page.keyboard.press('Escape')
  await expect(history).toBeHidden()
  await page.getByRole('button', { name: 'Thêm người phát sinh' }).click()
  await page.getByRole('dialog', { name: 'Thêm người phát sinh' }).getByRole('button', { name: `Thêm ${otherDepartmentMember.fullName}` }).click()
  const added = page.getByRole('dialog', { name: `Sửa điểm danh: ${otherDepartmentMember.fullName}` })
  await added.getByRole('radio', { name: 'Có mặt' }).click()
  await added.getByRole('textbox', { name: 'Lý do sửa' }).fill('Nhập lại từ danh sách ký tên giấy.')
  await added.getByRole('button', { name: 'Lưu thay đổi' }).click()
  await settleToast(page, `Đã sửa thành Có mặt cho ${otherDepartmentMember.fullName}.`)
  await expect(page.getByRole('button', { name: `Xem lịch sử sửa của ${otherDepartmentMember.fullName}` })).toBeVisible()
  await expectNoHorizontalScroll(page)
  await snap(page, testInfo, 'attendanceEdited')
  await switchUser(page, account.fullName, member.email, member.password)
  await openNotification(page, /Điểm danh của bạn được sửa:/)
  await page.waitForURL(new RegExp(`/clubs/${club.id}/sessions/${id}`))
})
