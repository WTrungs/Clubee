import { apiWrite, expect, test } from './realFixtures.ts'
import { openClubSettings, openNavLink, settleToast as settle, snap, switchUser } from './helpers.ts'

test.describe('Cài đặt: tư cách ở CLB', () => {
  test('xin tạm nghỉ, ban chủ nhiệm duyệt, rồi tự quay lại; còn việc thì chưa rời được', async ({ page, account, club, member }, testInfo) => {
    await apiWrite(page, `/clubs/${club.id}/tasks`, {
      scopeType: 'CLUB', scopeId: null, title: 'Công việc kiểm thử', description: 'Việc đang thực hiện.',
      ownerId: member.id, collaboratorIds: [], startAt: null,
      dueAt: new Date(Date.now() + 7 * 86_400_000).toISOString(), prerequisiteIds: [], priority: 'MEDIUM',
    })
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    await openClubSettings(page, member.fullName, club.id)
    const card = page.getByRole('region', { name: 'Tư cách thành viên' })
    const danger = page.getByRole('region', { name: 'Vùng nguy hiểm' })
    await expect(card.getByText('Chính thức')).toBeVisible()
    await expect(danger.getByRole('button', { name: 'Xin rời CLB' })).toHaveCSS('background-color', 'rgb(220, 38, 38)')
    await snap(page, testInfo, 'clubSettings')

    await danger.getByRole('button', { name: 'Xin rời CLB' }).click()
    const resign = page.getByRole('dialog', { name: 'Xin rời CLB' })
    await expect(resign.getByText(/^Việc bạn đang làm \(\d+\)$/)).toBeVisible()
    await expect(resign.getByRole('button', { name: 'Rời CLB' })).toHaveCount(0)
    await snap(page, testInfo, 'resignBlocked', { fullPage: false })
    await resign.getByRole('button', { name: 'Đóng' }).first().click()

    await card.getByRole('button', { name: 'Xin tạm nghỉ' }).click()
    const ask = page.getByRole('dialog', { name: 'Xin tạm nghỉ' })
    await ask.getByRole('textbox', { name: 'Lý do' }).fill('Ôn thi cuối kỳ trong một tháng.')
    await ask.getByRole('button', { name: 'Gửi yêu cầu' }).click()
    await settle(page, 'Đã gửi yêu cầu tạm nghỉ. Ban chủ nhiệm sẽ xem xét.')
    await expect(card.getByText('Chờ duyệt')).toBeVisible()
    await expect(card.getByRole('button', { name: 'Rút yêu cầu tạm nghỉ' })).toBeVisible()
    await snap(page, testInfo, 'myMembershipPending')
    await page.getByRole('link', { name: 'Xem quyền của tôi' }).click()
    await expect(page.getByRole('tab', { name: 'Quyền của tôi' })).toHaveAttribute('aria-selected', 'true')

    await switchUser(page, member.fullName, account.email, account.password)
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Thành viên')
    await page.getByRole('tab', { name: /Xin tạm nghỉ/ }).click()
    const request = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: member.fullName }) })
    await expect(request.getByText('Ôn thi cuối kỳ trong một tháng.')).toBeVisible()
    await snap(page, testInfo, 'leaveRequests')
    await request.getByRole('button', { name: 'Duyệt' }).click()
    await page.getByRole('dialog', { name: 'Duyệt tạm nghỉ' }).getByRole('button', { name: 'Duyệt' }).click()
    await settle(page, `${member.fullName} đã chuyển sang Tạm nghỉ.`)
    await expect(request).toHaveCount(0)

    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    await openClubSettings(page, member.fullName, club.id)
    await expect(card.getByText('Tạm nghỉ', { exact: true })).toBeVisible()
    await card.getByRole('button', { name: 'Quay lại sinh hoạt' }).click()
    await page.getByRole('dialog', { name: 'Quay lại sinh hoạt' }).getByRole('button', { name: 'Quay lại' }).click()
    await expect(page.getByText('Chào mừng bạn quay lại sinh hoạt.')).toBeVisible()
    await expect(card.getByText('Chính thức')).toBeVisible()
  })

  test('không còn tồn thì xin rời có hiệu lực ngay và CLB biến khỏi danh sách', async ({ page, account, club, member }, testInfo) => {
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    await page.goto('/settings')
    await page.getByRole('region', { name: 'Vùng nguy hiểm' }).getByRole('button', { name: 'Xin rời CLB' }).click()
    const resign = page.getByRole('dialog', { name: 'Xin rời CLB' })
    await resign.getByRole('button', { name: 'Rời CLB' }).click()
    await expect(resign.getByText('Vui lòng nhập ít nhất 5 ký tự.')).toBeVisible()
    await resign.getByRole('textbox', { name: 'Lý do rời' }).fill('Chuyển trường vào học kỳ sau.')
    await snap(page, testInfo, 'resignDialog', { fullPage: false })
    await resign.getByRole('button', { name: 'Rời CLB' }).click()
    await expect(page.getByText(`Bạn đã rời ${club.name}.`)).toBeVisible()
    await page.waitForURL('**/clubs')
    // Trâm chỉ thuộc CLB Guitar, nên rời xong thì danh sách CLB của tôi rỗng.
    await expect(page.getByRole('heading', { name: 'CLB của tôi' })).toBeVisible()
    await expect(page.getByText('Bạn chưa tham gia CLB nào')).toBeVisible()
    await expect(page.getByRole('button', { name: club.name })).toHaveCount(0)
  })
})
