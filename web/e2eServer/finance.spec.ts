import { expect, test } from '@playwright/test'
import { pdfFile, sampleClub, signIn, uniqueName, vnDay } from './client.ts'

test.describe.configure({ mode: 'serial' })

test('thu chi: đề xuất, tự duyệt bị chặn, duyệt, ghi sổ, vượt số dư, điều chỉnh, hủy', async ({ browser }) => {
  const [president, treasurer, member] = await Promise.all([signIn(browser, 'anh.nguyen'), signIn(browser, 'mai.vo'), signIn(browser, 'linh.dang')])
  const club = await sampleClub(president)
  const fundId = club.generalFundId
  const start = (await treasurer.do('financeRepository', 'fund', club.id, fundId)).balance

  let income = await treasurer.do('financeRepository', 'create', club.id, { fundId, type: 'INCOME', amount: 1_000_000, category: 'SPONSORSHIP', description: uniqueName('Tài trợ'), occurredOn: vnDay(), attachmentIds: [] })
  if (income.allowedActions.includes('POST')) income = await treasurer.do('financeRepository', 'transition', club.id, income.id, { action: 'POST', version: income.version })
  expect(income.status).toBe('POSTED')
  expect((await treasurer.do('financeRepository', 'fund', club.id, fundId)).balance).toBe(start + 1_000_000)

  for (const amount of [0, -5000, 0.5]) await member.refused('VALIDATION', 'financeRepository', 'create', club.id, { fundId, type: 'EXPENSE', amount, category: 'FOOD', description: 'Số tiền sai', attachmentIds: [] })
  const invoice = await member.do('financeRepository', 'uploadAttachment', club.id, pdfFile('báo giá.pdf'))
  let expense = await member.do('financeRepository', 'create', club.id, { fundId, type: 'EXPENSE', amount: 300_000, category: 'FOOD', description: uniqueName('Nước uống'), attachmentIds: [invoice.id] })
  expect(expense.status).toBe('PROPOSED')
  await member.refused('FORBIDDEN', 'financeRepository', 'transition', club.id, expense.id, { action: 'APPROVE', version: expense.version })
  const own = await president.do('financeRepository', 'create', club.id, { fundId, type: 'EXPENSE', amount: 50_000, category: 'PRINTING', description: uniqueName('In ấn'), attachmentIds: [] })
  expect(own.allowedActions).not.toContain('APPROVE')
  await president.refused('SELF_APPROVAL', 'financeRepository', 'transition', club.id, own.id, { action: 'APPROVE', version: own.version })
  await president.do('financeRepository', 'transition', club.id, own.id, { action: 'WITHDRAW', version: own.version })

  expense = await president.do('financeRepository', 'transition', club.id, expense.id, { action: 'APPROVE', version: expense.version })
  const receipt = await treasurer.do('financeRepository', 'uploadAttachment', club.id, pdfFile('hóa đơn.pdf'))
  await treasurer.refused('VALIDATION', 'financeRepository', 'transition', club.id, expense.id, { action: 'POST', version: expense.version, actualAmount: 280_000, spentOn: vnDay(), receiptIds: [] })
  expense = await treasurer.do('financeRepository', 'transition', club.id, expense.id, { action: 'POST', version: expense.version, actualAmount: 280_000, spentOn: vnDay(), receiptIds: [receipt.id] })
  expect(expense).toMatchObject({ status: 'POSTED', amount: 280_000 })
  expect((await treasurer.do('financeRepository', 'fund', club.id, fundId)).balance).toBe(start + 720_000)

  const balance = start + 720_000
  let tooMuch = await member.do('financeRepository', 'create', club.id, { fundId, type: 'EXPENSE', amount: balance + 1, category: 'OTHER_EXPENSE', description: uniqueName('Quá số dư'), attachmentIds: [] })
  tooMuch = await president.do('financeRepository', 'transition', club.id, tooMuch.id, { action: 'APPROVE', version: tooMuch.version })
  const bigReceipt = await treasurer.do('financeRepository', 'uploadAttachment', club.id, pdfFile('hóa đơn lớn.pdf'))
  await treasurer.refused('INSUFFICIENT_FUNDS', 'financeRepository', 'transition', club.id, tooMuch.id, { action: 'POST', version: tooMuch.version, actualAmount: balance + 1, spentOn: vnDay(), receiptIds: [bigReceipt.id] })
  await treasurer.do('financeRepository', 'transition', club.id, tooMuch.id, { action: 'CANCEL', version: tooMuch.version, reason: 'Không đủ quỹ.' })

  const report = await treasurer.do('financeReportRepository', 'get', club.id, { period: 'CUSTOM', from: vnDay(-1), to: vnDay() })
  expect(report).toBeTruthy()
  for (const format of ['xlsx', 'pdf'] as const) expect((await treasurer.do('financeReportRepository', 'export', club.id, { period: 'CUSTOM', from: vnDay(-1), to: vnDay() }, format)).blob.size).toBeGreaterThan(500)
})

test('tạm ứng: đề xuất, duyệt, giải ngân, quyết toán hoàn lại', async ({ browser }) => {
  const [president, treasurer, member] = await Promise.all([signIn(browser, 'anh.nguyen'), signIn(browser, 'mai.vo'), signIn(browser, 'long.bui')])
  const club = await sampleClub(president)
  const fundId = club.generalFundId
  const start = (await treasurer.do('financeRepository', 'fund', club.id, fundId)).balance
  let advance = await member.do('advanceRepository', 'propose', club.id, { fundId, amount: 500_000, purpose: uniqueName('Mua dụng cụ'), category: 'EQUIPMENT', settleBy: vnDay(7) })
  advance = await president.do('advanceRepository', 'transition', club.id, advance.id, { action: 'APPROVE', version: advance.version })
  advance = await treasurer.do('advanceRepository', 'transition', club.id, advance.id, { action: 'DISBURSE', version: advance.version, disbursedOn: vnDay() })
  expect((await treasurer.do('financeRepository', 'fund', club.id, fundId)).balance).toBe(start - 500_000)
  const bill = await member.do('financeRepository', 'uploadAttachment', club.id, pdfFile('hóa đơn dụng cụ.pdf'))
  advance = await member.do('advanceRepository', 'submitLine', club.id, advance.id, { amount: 420_000, description: 'Dây đàn, phím gảy', spentOn: vnDay(), attachmentIds: [bill.id], version: advance.version })
  advance = await treasurer.do('advanceRepository', 'decideLine', club.id, advance.id, advance.lines[0]?.id ?? '', { action: 'CONFIRM', version: advance.version })
  advance = await treasurer.do('advanceRepository', 'close', club.id, advance.id, { refundOn: vnDay(), version: advance.version })
  expect(advance.closure?.kind).toBe('REFUND')
  expect((await treasurer.do('financeRepository', 'fund', club.id, fundId)).balance).toBe(start - 420_000)
})

test('đóng quỹ: mở đợt, miễn giảm, nộp từng phần, nộp thừa bị chặn, đóng đợt', async ({ browser }) => {
  const [president, treasurer, member] = await Promise.all([signIn(browser, 'anh.nguyen'), signIn(browser, 'mai.vo'), signIn(browser, 'ha.le')])
  const club = await sampleClub(president)
  const people = await treasurer.do('duesRepository', 'candidates', club.id, '')
  expect(people.some((person) => person.departmentName !== null)).toBe(true)
  const spared = people.find((person) => person.id !== member.id)
  if (!spared) throw new Error('Thiếu thành viên')
  const campaign = await treasurer.do('duesRepository', 'open', club.id, { name: uniqueName('Quỹ học kỳ'), amount: 100_000, dueOn: vnDay(10), exemptions: [{ userId: spared.id, kind: 'EXEMPT', reason: 'Hoàn cảnh khó khăn.' }] })
  const items = await treasurer.do('duesRepository', 'items', club.id, campaign.id, { size: 100 })
  const item = items.content.find((row) => row.member.id === member.id)
  if (!item) throw new Error('Thiếu khoản của thành viên')
  await treasurer.do('duesRepository', 'recordPayment', club.id, campaign.id, item.id, { amount: 60_000, paidOn: vnDay(), version: item.version })
  const partial = (await treasurer.do('duesRepository', 'items', club.id, campaign.id, { size: 100 })).content.find((row) => row.member.id === member.id)
  expect(partial).toMatchObject({ paidAmount: 60_000, status: 'PARTIAL' })
  await treasurer.refused('VALIDATION', 'duesRepository', 'recordPayment', club.id, campaign.id, item.id, { amount: 60_000, paidOn: vnDay(), version: partial?.version ?? 0 })
  await treasurer.do('duesRepository', 'recordPayment', club.id, campaign.id, item.id, { amount: 40_000, paidOn: vnDay(), version: partial?.version ?? 0 })
  expect((await member.do('duesRepository', 'mine', club.id)).find((row) => row.campaign.id === campaign.id)?.status).toBe('PAID')
  const open = await treasurer.do('duesRepository', 'get', club.id, campaign.id)
  expect((await treasurer.do('duesRepository', 'close', club.id, campaign.id, open.version)).status).toBe('CLOSED')
})
