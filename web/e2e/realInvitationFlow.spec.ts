import { apiWrite, expect, mailLink, newAccount, registerAccount, test } from './realFixtures.ts'
import { closeFilters, loginAs, openFilters, settleToast, snap } from './helpers.ts'

test.describe('Lời mời gia nhập với API thật', () => {
  test('mở lời mời đã hết hạn thấy lý do và lối sang Tìm CLB', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    const clubId = new URL(page.url()).pathname.split('/').pop()
    if (!clubId) throw new Error('Không tìm thấy CLB kiểm thử')
    await page.goto(`/invite/${clubId}`)
    await expect(page.getByText('Lời mời đã hết hạn')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Xin gia nhập' })).toHaveCount(0)
    await snap(page, testInfo, 'invitationExpired')
    await page.getByRole('link', { name: 'Tìm CLB' }).filter({ visible: true }).last().click()
    await expect(page.getByRole('heading', { name: 'Tìm CLB', level: 1 })).toBeVisible()
  })

  test('chủ nhiệm tạo liên kết, mời qua email và thu hồi một lời mời', async ({ page, club, member }, testInfo) => {
    await page.goto(`/clubs/${club.id}/members`)
    await page.getByRole('button', { name: 'Mời thành viên' }).click()
    const sheet = page.getByRole('dialog', { name: 'Mời thành viên' })
    const list = sheet.getByRole('region', { name: 'Lời mời đã tạo' })
    await expect(list.getByRole('listitem')).toHaveCount(0)

    await sheet.getByRole('button', { name: 'Tạo liên kết' }).click()
    await settleToast(page, 'Đã tạo liên kết mời.')
    await expect(sheet.getByText('Liên kết mới', { exact: false })).toBeVisible()
    await expect(list.getByRole('listitem')).toHaveCount(1)

    await sheet.getByRole('textbox', { name: 'Email người được mời' }).fill(member.email)
    await sheet.getByRole('button', { name: 'Gửi lời mời' }).click()
    await expect(sheet.getByText('Người này đã là thành viên.')).toBeVisible()
    const invitedEmail = newAccount().email
    await sheet.getByRole('textbox', { name: 'Email người được mời' }).fill(invitedEmail)
    await sheet.getByRole('button', { name: 'Gửi lời mời' }).click()
    await settleToast(page, `Đã mời ${invitedEmail}.`)
    await snap(page, testInfo, 'invitationsSheet', { fullPage: false })

    const fresh = list.getByRole('listitem').filter({ hasText: 'Chưa ai dùng' })
    await fresh.getByRole('button', { name: 'Thu hồi' }).click()
    await page.getByRole('dialog', { name: 'Thu hồi lời mời' }).getByRole('button', { name: 'Thu hồi' }).click()
    await settleToast(page, 'Đã thu hồi lời mời.')
    await expect(list.getByRole('listitem').filter({ hasText: 'Đã thu hồi' })).toHaveCount(1)
    await (await openFilters(page, sheet)).getByRole('button', { name: 'Đã thu hồi' }).click()
    await closeFilters(page)
    await expect(list.getByRole('listitem')).toHaveCount(1)
  })

  test('người ngoài CLB mở liên kết mời khi chưa đăng nhập, đăng nhập rồi gửi yêu cầu', async ({ page, browser, baseURL, playwright, club, account }, testInfo) => {
    const context = await browser.newContext({ baseURL })
    const outsider = newAccount()
    try {
      const otherPage = await context.newPage()
      await registerAccount(otherPage, outsider)
      await otherPage.goto(await mailLink(playwright, outsider.email, 'verify-email'))
      await otherPage.getByRole('button', { name: 'Xác thực email' }).click()
      await expect(otherPage.getByRole('heading', { name: 'Đã xác thực email' })).toBeVisible()
    } finally {
      await context.close()
    }

    const invitation = await apiWrite<{ token: string }>(page, `/clubs/${club.id}/invitations`, { kind: 'LINK', email: null })
    await page.getByRole('button', { name: `Tài khoản: ${account.fullName}` }).click()
    await page.getByRole('menuitem', { name: 'Đăng xuất' }).click()
    await page.waitForURL('**/login')
    await page.goto(`/invite/${invitation.token}`)
    await page.waitForURL('**/login')
    await page.getByRole('textbox', { name: 'Email' }).fill(outsider.email)
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(outsider.password)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await page.waitForURL(`**/invite/${invitation.token}`)

    await expect(page.getByRole('heading', { name: club.name })).toBeVisible()
    await expect(page.getByText(account.fullName)).toBeVisible()
    await snap(page, testInfo, 'invitationPage')
    await page.getByRole('button', { name: 'Xin gia nhập' }).click()
    const dialog = page.getByRole('dialog', { name: `Xin gia nhập ${club.name}` })
    await dialog.getByRole('textbox', { name: 'Lời giới thiệu' }).fill('Mình muốn tham gia và đóng góp cho câu lạc bộ.')
    await dialog.getByRole('button', { name: 'Gửi yêu cầu' }).click()
    await settleToast(page, `Đã gửi yêu cầu gia nhập ${club.name}. Ban chủ nhiệm sẽ xem xét.`)
    await expect(page.getByText('Yêu cầu của bạn đang chờ duyệt')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Xin gia nhập' })).toHaveCount(0)
  })
})
