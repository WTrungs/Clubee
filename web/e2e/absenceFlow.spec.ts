import { apiWrite, expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, openNotification, settleToast, snap, switchUser } from './helpers.ts'

const TITLE = 'Buổi sinh hoạt kiểm thử xin phép'

test.describe('Xin phép vắng (FR-ATT-04)', () => {
  test('thành viên gửi đơn, người phụ trách duyệt một đơn và từ chối một đơn kèm lý do, người gửi được báo', async ({ page, account, club, member, secondMember }, testInfo) => {
    test.slow()
    const start = Date.now() + 7 * 86_400_000
    const session = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/sessions`, {
      scopeType: 'CLUB', departmentId: null, title: TITLE, description: 'Buổi sinh hoạt cho kiểm thử.',
      startAt: new Date(start).toISOString(), endAt: new Date(start + 3600_000).toISOString(),
      location: 'Phòng sinh hoạt CLB', capacity: null, registrationDeadline: null,
    })
    const sessionPath = `/clubs/${club.id}/sessions/${session.id}`
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    await apiWrite(page, `${sessionPath}/absence-requests`, { reason: 'Trùng lịch học ở trường.' })
    await switchUser(page, secondMember.fullName, member.email, member.password)
    await page.goto(sessionPath)
    await expect(page.getByRole('heading', { name: TITLE, level: 1 })).toBeVisible()
    const card = page.getByRole('region', { name: 'Xin phép vắng' })
    await card.getByRole('button', { name: 'Xin phép vắng' }).click()
    const dialog = page.getByRole('dialog', { name: 'Xin phép vắng buổi này?' })
    await dialog.getByRole('textbox').fill('Trùng lịch thực tập ở công ty.')
    await snap(page, testInfo, 'absenceRequest', { fullPage: false })
    await dialog.getByRole('button', { name: 'Gửi đơn' }).click()
    await settleToast(page, 'Đã gửi đơn xin phép. Bạn sẽ được báo khi có kết quả.')
    await expect(card.getByText('Chờ duyệt')).toBeVisible()
    await expect(card.getByRole('button', { name: 'Rút đơn' })).toBeVisible()
    await expectNoHorizontalScroll(page)

    await switchUser(page, member.fullName, account.email, account.password)
    await openNotification(page, new RegExp(`Đơn xin phép vắng: ${TITLE}`))
    await expect(page.getByRole('heading', { name: TITLE, level: 1 })).toBeVisible()
    await expect(page.getByRole('tab', { name: /^Xin phép/ })).toHaveText(/^Xin phép\s*2$/)
    await page.getByRole('tab', { name: /^Xin phép/ }).click()
    await page.getByRole('button', { name: `Duyệt đơn của ${secondMember.fullName}` }).click()
    await settleToast(page, `Đã duyệt đơn của ${secondMember.fullName}.`)
    await page.getByRole('button', { name: `Từ chối đơn của ${member.fullName}` }).click()
    const reject = page.getByRole('dialog', { name: 'Từ chối đơn xin phép?' })
    await reject.getByRole('textbox').fill('Buổi này chạy thử toàn bộ tiết mục.')
    await reject.getByRole('button', { name: 'Từ chối' }).click()
    await settleToast(page, `Đã từ chối đơn của ${member.fullName}.`)
    await expect(page.getByRole('tab', { name: 'Xin phép', exact: true })).toBeVisible()
    await expect(page.getByText('Bị từ chối')).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'absenceRequests')

    await page.getByRole('tab', { name: 'Điểm danh' }).click()
    await expect(page.getByText('Có đơn đã duyệt')).toBeVisible()

    await switchUser(page, account.fullName, member.email, member.password)
    await openNotification(page, new RegExp(`Đơn xin phép bị từ chối: ${TITLE}`))
    const mine = page.getByRole('region', { name: 'Xin phép vắng' })
    await expect(mine.getByText('Bị từ chối')).toBeVisible()
    await expect(mine.getByText(/Lý do: Buổi này chạy thử toàn bộ tiết mục\./)).toBeVisible()
    await expect(mine.getByRole('button', { name: 'Gửi đơn mới' })).toBeVisible()
    await snap(page, testInfo, 'absenceRejected')
  })
})
