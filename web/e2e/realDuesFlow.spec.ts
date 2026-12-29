import { apiWrite, expect, test } from './realFixtures.ts'
import { detailPage, expectNoHorizontalScroll, goBack, openNotification, settleToast, snap, switchUser } from './helpers.ts'

type DuesItem = { member: { id: string; fullName: string }; status: string; amountDue: number; paidAmount: number }

function dueDate(days: number): string {
  const date = new Date(Date.now() + 7 * 3600_000 + days * 86_400_000)
  return `${String(date.getUTCDate()).padStart(2, '0')}/${String(date.getUTCMonth() + 1).padStart(2, '0')}/${date.getUTCFullYear()}`
}

test.describe('Hội phí với API thật', () => {
  test('mở đợt, miễn giảm, báo thành viên và ghi nhận nộp đủ hoặc một phần', async ({ page, club, account, member, secondMember, otherDepartmentMember }, testInfo) => {
    test.slow()
    const path = `/clubs/${club.id}`
    const finance = `${path}/finance`
    const termResponse = await page.request.get(`/api/v1${path}`)
    expect(termResponse.ok()).toBe(true)
    const { currentTerm } = await termResponse.json() as { currentTerm: { startOn: string; endOn: string } | null }
    if (!currentTerm) throw new Error('CLB kiểm thử chưa có nhiệm kỳ hiện hành')
    await apiWrite(page, `${path}/positions`, {
      userId: member.id, role: 'TREASURER', roleId: null, scopeId: club.id,
      startOn: currentTerm.startOn, endOn: currentTerm.endOn,
    })
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`${finance}?view=dues`)
    await page.getByRole('button', { name: 'Mở đợt đóng quỹ' }).click()
    const sheet = page.getByRole('dialog', { name: 'Mở đợt đóng quỹ' })
    const name = 'Quỹ học kỳ kiểm thử'
    await sheet.getByRole('textbox', { name: /Tên kỳ/ }).fill(name)
    await sheet.getByRole('textbox', { name: /Mức đóng/ }).fill('120000')
    await sheet.getByRole('textbox', { name: /Hạn nộp/ }).fill(dueDate(14))
    const search = sheet.getByRole('searchbox', { name: 'Tìm thành viên để miễn giảm' })
    await search.fill(account.fullName)
    await sheet.getByRole('button', { name: `Miễn giảm cho ${account.fullName}` }).click()
    const chosen = sheet.getByRole('list', { name: 'Người được miễn giảm' })
    await chosen.getByRole('listitem').filter({ hasText: account.fullName }).getByRole('textbox', { name: /Lý do/ }).fill('Được miễn theo quyết định của CLB.')
    await search.fill(secondMember.fullName)
    await sheet.getByRole('button', { name: `Miễn giảm cho ${secondMember.fullName}` }).click()
    const reduced = chosen.getByRole('listitem').filter({ hasText: secondMember.fullName })
    await reduced.getByRole('combobox', { name: /Hình thức/ }).selectOption('REDUCED')
    await reduced.getByRole('textbox', { name: /Mức sau giảm/ }).fill('60000')
    await reduced.getByRole('textbox', { name: /Lý do/ }).fill('Tham gia CLB giữa kỳ.')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'realOpenDues', { fullPage: false })
    const opened = page.waitForResponse((response) => response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/v1${path}/dues-campaigns`)
    await sheet.getByRole('button', { name: 'Mở đợt' }).click()
    const response = await opened
    expect(response.ok()).toBe(true)
    const campaign = await response.json() as { id: string; memberCount: number; expectedAmount: number }
    expect(campaign.memberCount).toBe(4)
    expect(campaign.expectedAmount).toBe(300000)
    await settleToast(page, `Đã mở đợt ${name} cho 4 thành viên. Người phải đóng đã được báo.`)
    const summary = page.getByRole('region', { name: `Đợt ${name}` })
    await expect(summary.getByText('1/4 người xong - 0 đ / 300.000 đ')).toBeVisible()
    await expect(page.getByText('60.000 đ (giảm từ 120.000 đ)').filter({ visible: true })).toBeVisible()
    await snap(page, testInfo, 'realDuesCampaign')

    await switchUser(page, member.fullName, secondMember.email, secondMember.password)
    await openNotification(page, /Đóng quỹ: Quỹ học kỳ kiểm thử/)
    await expect(page.getByRole('tab', { name: 'Đóng quỹ' })).toHaveCount(0)
    await expect(page.getByRole('tab', { name: 'Khoản đóng của tôi' })).toHaveAttribute('aria-selected', 'true')
    const myDues = page.getByRole('listitem', { name: `Đợt ${name}` })
    await expect(myDues).toContainText('Bạn được giảm còn 60.000 đ')

    await switchUser(page, secondMember.fullName, member.email, member.password)
    await page.goto(`${finance}?view=dues&dues=${campaign.id}`)
    const confirm = async (fullName: string, amount?: string) => {
      await page.getByRole('button', { name: `Xác nhận đã nộp: ${fullName}` }).filter({ visible: true }).click()
      const dialog = page.getByRole('dialog', { name: 'Xác nhận đã nộp' })
      if (amount) {
        await dialog.getByRole('textbox', { name: /Số tiền nộp/ }).fill(amount)
        await snap(page, testInfo, 'realDuesPartialPayment', { fullPage: false })
      }
      await dialog.getByRole('button', { name: 'Xác nhận' }).click()
      await expect(dialog).toHaveCount(0)
    }
    await confirm(otherDepartmentMember.fullName)
    await settleToast(page, `Đã xác nhận ${otherDepartmentMember.fullName} nộp 120.000 đ. Sổ Quỹ chung có khoản thu mới.`)
    await confirm(secondMember.fullName, '50000')
    await settleToast(page, `Đã xác nhận ${secondMember.fullName} nộp 50.000 đ. Còn thiếu 10.000 đ. Sổ Quỹ chung có khoản thu mới.`)
    await expect(summary.getByText('2/4 người xong - 170.000 đ / 300.000 đ')).toBeVisible()
    await expect(page.getByRole('button', { name: `Xác nhận đã nộp: ${otherDepartmentMember.fullName}` })).toHaveCount(0)
    await expectNoHorizontalScroll(page)
    await page.getByRole('tab', { name: 'Quỹ chung' }).click()
    await expect(page.getByRole('button', { name: `Đóng quỹ ${name}: ${otherDepartmentMember.fullName}` })).toBeVisible()
    await expect(page.getByRole('button', { name: `Đóng quỹ ${name}: ${secondMember.fullName}` })).toBeVisible()
    await expect(page.getByRole('region', { name: 'Số dư Quỹ chung' }).getByText('170.000')).toBeVisible()

    const itemsResponse = await page.request.get(`/api/v1${path}/dues-campaigns/${campaign.id}/items`)
    expect(itemsResponse.ok()).toBe(true)
    const items = (await itemsResponse.json() as { content: DuesItem[] }).content
    expect(items.find((item) => item.member.fullName === account.fullName)).toMatchObject({ status: 'EXEMPT', amountDue: 0 })
    expect(items.find((item) => item.member.id === otherDepartmentMember.id)).toMatchObject({ status: 'PAID', paidAmount: 120000 })
    expect(items.find((item) => item.member.id === secondMember.id)).toMatchObject({ status: 'PARTIAL', amountDue: 60000, paidAmount: 50000 })

    await switchUser(page, member.fullName, secondMember.email, secondMember.password)
    await openNotification(page, /Đã ghi nhận nộp quỹ: Quỹ học kỳ kiểm thử/)
    await expect(myDues).toContainText('Nộp một phần')
    await expect(myDues).toContainText('50.000 đ')
    await expect(myDues).toContainText('10.000 đ')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'realMyDues')
    await myDues.getByRole('link', { name: /^50\.000 đ ngày/ }).click()
    await expect(await detailPage(page, 'Khoản thu')).toContainText(`Đóng quỹ ${name}: ${secondMember.fullName}`)
    await goBack(page)
    await expect(myDues).toBeVisible()
  })
})
