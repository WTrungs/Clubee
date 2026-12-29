import { apiWrite, expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, openNotification, settleToast, snap, switchUser } from './helpers.ts'

const TITLE = 'Buổi sinh hoạt giới hạn chỗ'

test.describe('Đăng ký buổi giới hạn chỗ (FR-ATT-03)', () => {
  test('buổi đã kín thì vào danh sách chờ, có người hủy thì được đôn và được báo', async ({ page, account, club, member, secondMember }, testInfo) => {
    test.slow()
    const start = Date.now() + 7 * 86_400_000
    const session = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/sessions`, {
      scopeType: 'DEPARTMENT', departmentId: member.departmentId, title: TITLE,
      description: 'Buổi sinh hoạt dành cho kiểm thử.', startAt: new Date(start).toISOString(),
      endAt: new Date(start + 3600_000).toISOString(), location: 'Phòng sinh hoạt CLB',
      capacity: 1, registrationDeadline: new Date(start - 86_400_000).toISOString(),
    })
    const sessionPath = `/clubs/${club.id}/sessions/${session.id}`
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    await apiWrite(page, `${sessionPath}/registrations`, {})
    await switchUser(page, secondMember.fullName, member.email, member.password)
    await page.goto(sessionPath)
    await expect(page.getByRole('heading', { name: TITLE, level: 1 })).toBeVisible()
    const seats = page.getByRole('region', { name: 'Đăng ký chỗ' })
    await expect(seats.getByText('Đã hết chỗ, đăng ký mới vào danh sách chờ')).toBeVisible()
    await seats.getByRole('button', { name: 'Vào danh sách chờ' }).click()
    await settleToast(page, 'Đã vào danh sách chờ, vị trí 1.')
    await expect(seats.getByText('Danh sách chờ - #1')).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'sessionWaitlisted')

    await switchUser(page, member.fullName, secondMember.email, secondMember.password)
    await page.goto(sessionPath)
    await page.getByRole('region', { name: 'Đăng ký chỗ' }).getByRole('button', { name: 'Hủy đăng ký' }).click()
    const confirm = page.getByRole('dialog', { name: 'Hủy đăng ký?' })
    await expect(confirm.getByText(/người đầu danh sách chờ được nhận chỗ thay/)).toBeVisible()
    await confirm.getByRole('button', { name: 'Hủy đăng ký' }).click()
    await settleToast(page, 'Đã hủy đăng ký.')

    await switchUser(page, secondMember.fullName, account.email, account.password)
    await page.goto(sessionPath)
    await page.getByRole('tab', { name: 'Đăng ký' }).click()
    const list = page.getByRole('region', { name: 'Danh sách đăng ký' })
    await expect(list.getByText(member.fullName)).toBeVisible()
    await expect(list.getByText(/được đôn lúc/)).toBeVisible()
    await expect(list.getByText(secondMember.fullName)).toHaveCount(0)
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'sessionRegistrations')

    await switchUser(page, account.fullName, member.email, member.password)
    await openNotification(page, new RegExp(`Bạn đã được nhận chỗ: ${TITLE}`))
    await expect(page.getByRole('heading', { name: TITLE, level: 1 })).toBeVisible()
    await expect(page.getByRole('region', { name: 'Đăng ký chỗ' }).getByText('Nhận chỗ', { exact: true })).toBeVisible()
    await snap(page, testInfo, 'sessionSeatTaken')
  })
})
