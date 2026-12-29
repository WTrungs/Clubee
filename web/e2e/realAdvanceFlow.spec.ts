import type { Page } from '@playwright/test'
import { apiWrite, assignDepartmentHead, expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, goBack, settleToast, snap, switchUser } from './helpers.ts'

async function readJson<T>(page: Page, path: string): Promise<T> {
  const response = await page.request.get(`/api/v1${path}`)
  expect(response.ok(), `Không đọc được ${path}: HTTP ${response.status()}`).toBe(true)
  return await response.json() as T
}

test.describe('Tạm ứng với API thật', () => {
  test('đề xuất, duyệt, ghi đã ứng và quyết toán hai chứng từ với khoản hoàn', async ({ page, club, account, member, secondMember }, testInfo) => {
    test.slow()
    const clubPath = `/clubs/${club.id}`
    const financePath = `${clubPath}/finance`
    const apiClub = `/clubs/${club.id}`
    const detail = await readJson<{ currentTerm: { startOn: string; endOn: string } | null }>(page, apiClub)
    if (!detail.currentTerm) throw new Error('CLB kiểm thử chưa có nhiệm kỳ hiện hành')
    await assignDepartmentHead(page, club, member)
    await apiWrite(page, `${apiClub}/positions`, {
      userId: secondMember.id, role: 'TREASURER', roleId: null, scopeId: club.id,
      startOn: detail.currentTerm.startOn, endOn: detail.currentTerm.endOn,
    })

    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    const funds = await readJson<{ content: { id: string; balance: number }[] }>(page, `${apiClub}/funds?kind=GENERAL`)
    const fund = funds.content[0]
    if (!fund) throw new Error('Không tìm thấy quỹ chung')
    expect(fund.balance).toBe(0)
    await apiWrite(page, `${apiClub}/transactions`, {
      fundId: fund.id, type: 'INCOME', amount: 1000000, category: 'SPONSORSHIP',
      description: 'Khoản tài trợ kiểm thử', occurredOn: new Date(Date.now() - 86400000).toISOString().slice(0, 10),
      attachmentIds: [],
    })
    await switchUser(page, secondMember.fullName, member.email, member.password)
    await page.goto(financePath)
    const balance = page.getByRole('region', { name: 'Số dư Quỹ chung' })
    await expect(balance.getByText('1.000.000')).toBeVisible()
    await balance.getByRole('button', { name: 'Đề xuất tạm ứng' }).click()
    const propose = page.getByRole('dialog', { name: 'Đề xuất tạm ứng' })
    await expect(propose.getByRole('textbox', { name: /Hạn quyết toán/ })).not.toHaveValue('')
    await propose.getByRole('textbox', { name: /Số tiền/ }).fill('350000')
    await propose.getByRole('combobox', { name: /Hạng mục/ }).selectOption('PRINTING')
    await propose.getByRole('textbox', { name: /Mục đích/ }).fill('In băng rôn cho buổi biểu diễn')
    await snap(page, testInfo, 'realProposeAdvance', { fullPage: false })
    const proposed = page.waitForResponse((response) => response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/v1${apiClub}/advances`)
    await propose.getByRole('button', { name: 'Gửi đề xuất' }).click()
    const proposalResponse = await proposed
    expect(proposalResponse.ok()).toBe(true)
    const advance = await proposalResponse.json() as { id: string; status: string }
    expect(advance.status).toBe('PROPOSED')
    await settleToast(page, 'Đã gửi đề xuất tạm ứng 350.000 đ. Ban chủ nhiệm sẽ được báo để duyệt.')
    await page.getByRole('tab', { name: 'Tạm ứng' }).click()
    await expect(page.getByRole('button', { name: /Tạm ứng In băng rôn cho buổi biểu diễn/ })).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'realAdvanceList')

    const advanceUrl = `${financePath}?adv=${advance.id}`
    await switchUser(page, member.fullName, account.email, account.password)
    await page.goto(advanceUrl)
    const sheet = page.getByRole('dialog', { name: 'Tạm ứng' })
    await expect(sheet.getByText('Chờ duyệt')).toBeVisible()
    await sheet.getByRole('button', { name: 'Duyệt' }).click()
    await settleToast(page, 'Đã duyệt tạm ứng. Thủ quỹ sẽ được báo để ghi đã ứng.')
    await expect(sheet.getByText('Chờ ghi đã ứng')).toBeVisible()
    await page.keyboard.press('Escape')
    await expect(sheet).toHaveCount(0)

    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    await page.goto(advanceUrl)
    await sheet.getByRole('button', { name: 'Ghi đã ứng' }).click()
    const disburse = page.getByRole('dialog', { name: 'Ghi đã ứng' })
    await expect(disburse.getByRole('status')).toContainText('sau khi ứng còn')
    await snap(page, testInfo, 'realDisburseAdvance', { fullPage: false })
    await disburse.getByRole('button', { name: 'Ghi đã ứng' }).click()
    await settleToast(page, 'Đã ghi đã ứng 350.000 đ.')
    await expect(sheet.getByText('Đã ứng', { exact: true }).first()).toBeVisible()
    await sheet.getByRole('button', { name: 'Xem khoản chi đã ghi sổ' }).click()
    await page.waitForURL((url) => url.pathname.startsWith(`${financePath}/transactions/`))
    await expect(page.locator('main').getByText('Tạm ứng: In băng rôn cho buổi biểu diễn', { exact: false }).first()).toBeVisible()
    await goBack(page)
    await expect(sheet).toBeVisible()
    await page.keyboard.press('Escape')
    await expect(balance.getByText('650.000')).toBeVisible()

    await switchUser(page, secondMember.fullName, member.email, member.password)
    await page.goto(advanceUrl)
    const lines = [
      { amount: '200000', text: 'In băng rôn khổ lớn' },
      { amount: '100000', text: 'In tờ rơi' },
    ]
    for (const line of lines) {
      await sheet.getByRole('button', { name: 'Nộp chứng từ' }).click()
      const form = page.getByRole('dialog', { name: 'Nộp chứng từ quyết toán' })
      await form.getByRole('textbox', { name: /Số tiền đã chi/ }).fill(line.amount)
      await form.getByRole('textbox', { name: /Nội dung/ }).fill(line.text)
      await form.locator('input[type="file"]').setInputFiles({
        name: `hoa-don-${line.amount}.pdf`, mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 tong hop'),
      })
      if (line.amount === '200000') await snap(page, testInfo, 'realSubmitSettlement', { fullPage: false })
      await form.getByRole('button', { name: 'Nộp chứng từ' }).click()
      await expect(form).toHaveCount(0)
    }
    await expect(sheet.getByRole('list', { name: 'Các lần nộp chứng từ' }).getByText('Chờ xác nhận')).toHaveCount(2)
    await page.keyboard.press('Escape')
    await expect(sheet).toHaveCount(0)

    await switchUser(page, member.fullName, secondMember.email, secondMember.password)
    await page.goto(advanceUrl)
    for (const line of lines) {
      const confirm = sheet.getByRole('button', { name: `Xác nhận ${line.text}` })
      await confirm.click()
      await expect(confirm).toHaveCount(0)
    }
    await expect(sheet.getByRole('progressbar', { name: 'Tiến độ quyết toán' })).toBeVisible()
    await sheet.getByRole('button', { name: 'Chốt quyết toán' }).click()
    const close = page.getByRole('dialog', { name: 'Chốt quyết toán' })
    await expect(close.getByRole('status')).toContainText('Người ứng hoàn lại 50.000 đ')
    await snap(page, testInfo, 'realCloseAdvance', { fullPage: false })
    await close.getByRole('button', { name: 'Chốt quyết toán' }).click()
    await expect(sheet.getByText(/Đã nhận lại 50.000 đ tiền thừa/)).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'realAdvanceSettled', { fullPage: false })
    await sheet.getByRole('button', { name: 'Xem khoản hoàn' }).click()
    await page.waitForURL((url) => url.pathname.startsWith(`${financePath}/transactions/`))
    await expect(page.locator('main').getByText('Hoàn tạm ứng: In băng rôn cho buổi biểu diễn', { exact: false }).first()).toBeVisible()
    await goBack(page)
    await expect(sheet).toBeVisible()
    await page.keyboard.press('Escape')
    await expect(page.getByRole('button', { name: /Hoàn tạm ứng: In băng rôn cho buổi biểu diễn/ })).toBeVisible()
    await expect(balance.getByText('700.000')).toBeVisible()
    const settled = await readJson<{ status: string; confirmedAmount: number; closure: { kind: string; amount: number } }>(page, `${apiClub}/advances/${advance.id}`)
    expect(settled.status).toBe('SETTLED')
    expect(settled.confirmedAmount).toBe(300000)
    expect(settled.closure).toMatchObject({ kind: 'REFUND', amount: 50000 })
  })
})
