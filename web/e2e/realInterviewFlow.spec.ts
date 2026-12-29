import type { Page } from '@playwright/test'
import { apiWrite, createVerifiedAccount, expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, loginAs, settleToast } from './helpers.ts'

async function readApi<T>(page: Page, path: string): Promise<T> {
  const response = await page.request.get(`/api/v1${path}`)
  expect(response.ok(), `Không đọc được dữ liệu tại ${path}: HTTP ${response.status()}`).toBe(true)
  return await response.json() as T
}

function dateText(days: number): string {
  const date = new Date(Date.now() + 7 * 3600_000 + days * 86_400_000)
  return `${String(date.getUTCDate()).padStart(2, '0')}/${String(date.getUTCMonth() + 1).padStart(2, '0')}/${date.getUTCFullYear()}`
}

test('tạo ca, chọn ca và khai quan hệ, chấm phiếu theo quyền', async ({ page, browser, baseURL, playwright, club, member, secondMember }) => {
  const now = Date.now()
  const recruitment = await apiWrite<{ id: string; rounds: Array<{ id: string }> }>(page, `/clubs/${club.id}/recruitments`, {
    name: 'Đợt tuyển kiểm thử phỏng vấn', description: 'Dữ liệu kiểm thử phỏng vấn.',
    opensAt: new Date(now + 3_000).toISOString(), closesAt: new Date(now + 7 * 86_400_000).toISOString(),
    quotas: [{ departmentId: member.departmentId, quota: 4 }],
    rounds: [{ name: 'Lọc hồ sơ' }, { name: 'Phỏng vấn' }], questions: [],
    judgeIds: [member.id, secondMember.id],
    criteria: [{ name: 'Đánh giá chung', maxScore: 100 }], version: null,
  })
  const path = `/clubs/${club.id}/recruitments/${recruitment.id}`
  const roundId = recruitment.rounds[1].id
  await expect.poll(async () => (await readApi<{ status: string }>(page, path)).status, { timeout: 15_000 }).toBe('OPEN')

  const applicant = await createVerifiedAccount(browser, baseURL, playwright)
  const other = await createVerifiedAccount(browser, baseURL, playwright)
  const applicantContext = await browser.newContext({ baseURL })
  const otherContext = await browser.newContext({ baseURL })
  const judgeContext = await browser.newContext({ baseURL })
  const relatedContext = await browser.newContext({ baseURL })
  try {
    const applicantPage = await applicantContext.newPage()
    const otherPage = await otherContext.newPage()
    const judgePage = await judgeContext.newPage()
    const relatedPage = await relatedContext.newPage()
    await loginAs(applicantPage, applicant.email, applicant.password)
    await loginAs(otherPage, other.email, other.password)
    const submit = (target: Page) => apiWrite<{ id: string; version: number }>(target, `/recruitments/${recruitment.id}/applications`, {
      choices: [member.departmentId], answers: [],
    })
    const application = await submit(applicantPage)
    const otherApplication = await submit(otherPage)
    const detail = await readApi<{ currentRoundId: string; version: number }>(page, `${path}/applications/${application.id}`)
    const firstRound = detail.currentRoundId
    await apiWrite(page, `${path}/applications/${application.id}/rounds/${firstRound}`, {
      result: 'PASS', score: 80, note: '', version: detail.version,
    }, 'PUT')
    const otherDetail = await readApi<{ version: number }>(page, `${path}/applications/${otherApplication.id}`)
    await apiWrite(page, `${path}/applications/${otherApplication.id}/rounds/${firstRound}`, {
      result: 'PASS', score: 80, note: '', version: otherDetail.version,
    }, 'PUT')
    const fullSlot = await apiWrite<{ id: string }>(page, `${path}/interview-slots`, {
      roundId, startsAt: new Date(now + 10 * 86_400_000).toISOString(),
      endsAt: new Date(now + 10 * 86_400_000 + 3_600_000).toISOString(),
      location: 'Phòng đầy chỗ', capacity: 1, judgeIds: [member.id], version: null,
    })
    await apiWrite(otherPage, `/me/applications/${otherApplication.id}/interview-booking`, { slotId: fullSlot.id }, 'PUT')

    const detailUrl = `${path.replace('/api/v1', '')}`
    await page.goto(`${detailUrl}?tab=interviews`)
    await page.getByRole('button', { name: /Vòng 2: Phỏng vấn/ }).click()
    const slots = page.getByRole('list', { name: 'Ca phỏng vấn' })
    await expect(slots.getByRole('listitem').filter({ hasText: 'Phòng đầy chỗ' })).toContainText('Đủ chỗ (1/1)')
    await expect(slots).toContainText(other.fullName)
    await page.getByRole('button', { name: 'Thêm ca' }).click()
    const sheet = page.getByRole('dialog', { name: 'Thêm ca phỏng vấn' })
    await sheet.getByRole('textbox', { name: 'Ngày' }).fill(dateText(14))
    await sheet.getByRole('textbox', { name: 'Bắt đầu' }).fill('19:00')
    await sheet.getByRole('textbox', { name: 'Kết thúc' }).fill('18:00')
    await sheet.getByRole('combobox', { name: 'Nơi phỏng vấn' }).selectOption('Địa điểm khác')
    await sheet.getByRole('textbox', { name: 'Địa điểm khác' }).fill('Phòng họp C3')
    await sheet.getByRole('textbox', { name: 'Sức chứa' }).fill('4')
    await sheet.getByRole('checkbox', { name: member.fullName }).check()
    await sheet.getByRole('button', { name: 'Thêm ca' }).click()
    await expect(sheet.getByText('Giờ kết thúc phải sau giờ bắt đầu.')).toBeVisible()
    await sheet.getByRole('textbox', { name: 'Kết thúc' }).fill('20:30')
    await expectNoHorizontalScroll(page)
    await sheet.getByRole('button', { name: 'Thêm ca' }).click()
    await settleToast(page, 'Đã thêm ca và báo ứng viên đang ở vòng này.')
    await expect(slots.getByRole('listitem').filter({ hasText: 'Phòng họp C3' })).toContainText('Đã chọn 0/4')

    await applicantPage.goto(`/recruitments/${recruitment.id}`)
    const section = applicantPage.getByRole('region', { name: 'Ca phỏng vấn' })
    const options = section.getByRole('list', { name: 'Các ca' })
    await expect(options.getByRole('listitem').filter({ hasText: 'Phòng đầy chỗ' }).getByRole('button', { name: /^Chọn ca/ })).toBeDisabled()
    await options.getByRole('listitem').filter({ hasText: 'Phòng họp C3' }).getByRole('button', { name: /^Chọn ca/ }).click()
    await expect(section).toContainText('Ca đã chọn:')
    await expect(options.getByRole('listitem').filter({ hasText: 'Ca của bạn' })).toContainText('Phòng họp C3')
    await expectNoHorizontalScroll(applicantPage)
    await page.reload()
    await page.getByRole('button', { name: /Vòng 2: Phỏng vấn/ }).click()
    await expect(slots.getByRole('listitem').filter({ hasText: 'Phòng họp C3' })).toContainText(applicant.fullName)

    await loginAs(judgePage, member.email, member.password)
    await judgePage.goto(`${detailUrl}?tab=judging`)
    const rows = judgePage.getByRole('list', { name: 'Đơn cần chấm' })
    await rows.getByRole('button', { name: `Khai quan hệ: ${applicant.fullName}` }).click()
    const card = judgePage.getByRole('dialog', { name: `Phiếu chấm: ${applicant.fullName}` })
    await card.getByRole('radio', { name: 'Không có quan hệ' }).click()
    await card.getByRole('button', { name: 'Gửi khai báo' }).click()
    await card.getByRole('textbox', { name: /Đánh giá chung/ }).fill('90')
    await expect(card).toContainText('Tổng quy ra thang 100: 90')
    await card.getByRole('radio', { name: 'Đạt' }).click()
    await card.getByRole('button', { name: 'Nộp phiếu' }).click()
    await expect(rows.getByRole('listitem').filter({ hasText: applicant.fullName })).toContainText('Đã chấm 90/100')
    await expectNoHorizontalScroll(judgePage)

    await loginAs(relatedPage, secondMember.email, secondMember.password)
    await relatedPage.goto(`${detailUrl}?tab=judging`)
    await relatedPage.getByRole('button', { name: `Khai quan hệ: ${applicant.fullName}` }).click()
    const declaration = relatedPage.getByRole('dialog', { name: `Phiếu chấm: ${applicant.fullName}` })
    await declaration.getByRole('radio', { name: 'Có quan hệ' }).click()
    await declaration.getByRole('textbox', { name: 'Quan hệ thế nào' }).fill('Bạn cùng lớp')
    await declaration.getByRole('button', { name: 'Gửi khai báo' }).click()
    const relatedRow = relatedPage.getByRole('list', { name: 'Đơn cần chấm' }).getByRole('listitem').filter({ hasText: applicant.fullName })
    await expect(relatedRow).toContainText('Có quan hệ, không chấm')
    await expect(relatedRow.getByRole('button')).toHaveCount(0)

    await page.goto(`${detailUrl}?tab=rounds`)
    await page.getByRole('group', { name: 'Chọn vòng' }).getByRole('button', { name: /Vòng 2: Phỏng vấn/ }).click()
    await page.getByRole('list', { name: 'Đơn theo vòng' }).getByRole('button', { name: `Đạt: ${applicant.fullName}` }).click()
    const review = page.getByRole('dialog', { name: `Xét vòng: ${applicant.fullName}` })
    await expect(review.getByRole('region', { name: 'Phiếu chấm' })).toContainText('trung bình 90/100')
    await expect(review.getByRole('textbox', { name: /^Điểm/ })).toHaveValue('90')
    await expectNoHorizontalScroll(page)
  } finally {
    await Promise.all([applicantContext.close(), otherContext.close(), judgeContext.close(), relatedContext.close()])
  }
})
