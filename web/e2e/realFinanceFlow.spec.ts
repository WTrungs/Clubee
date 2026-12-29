import type { Page } from '@playwright/test'
import { apiWrite, assignDepartmentHead, createClub, expect, test, type Account, type Club, type Member } from './realFixtures.ts'
import { closeFilters, detailPage, openFilters, openNotification, settleToast, snap, switchUser } from './helpers.ts'

type Transaction = { id: string; version: number; status: string; amount: number; allowedActions: string[] }
type Fund = { id: string; version: number; balance: number; status: string; event: { id: string } | null }
type Actors = { account: Account; member: Member; secondMember: Member; club: Club }

async function read<T>(page: Page, path: string): Promise<T> {
  const response = await page.request.get(`/api/v1${path}`)
  expect(response.ok(), `Không đọc được ${path}: HTTP ${response.status()}`).toBe(true)
  return await response.json() as T
}

async function setup(page: Page, { account, member, secondMember, club }: Actors): Promise<Fund> {
  await assignDepartmentHead(page, club, member)
  const detail = await read<{ currentTerm: { startOn: string; endOn: string } | null }>(page, `/clubs/${club.id}`)
  if (!detail.currentTerm) throw new Error('CLB kiểm thử chưa có nhiệm kỳ hiện hành')
  await apiWrite(page, `/clubs/${club.id}/positions`, {
    userId: secondMember.id, role: 'TREASURER', roleId: null, scopeId: club.id,
    startOn: detail.currentTerm.startOn, endOn: detail.currentTerm.endOn,
  })
  await switchUser(page, account.fullName, secondMember.email, secondMember.password)
  const funds = await read<{ content: Fund[] }>(page, `/clubs/${club.id}/funds?kind=GENERAL`)
  const fund = funds.content[0]
  if (!fund) throw new Error('Không tìm thấy quỹ chung')
  expect(fund.balance).toBe(0)
  return fund
}

async function fundIncome(page: Page, club: Club, fundId: string, amount = 1000000): Promise<Transaction> {
  return apiWrite<Transaction>(page, `/clubs/${club.id}/transactions`, {
    fundId, type: 'INCOME', amount, category: 'SPONSORSHIP', description: 'Tài trợ kiểm thử',
    occurredOn: new Date(Date.now() - 86400000).toISOString().slice(0, 10), attachmentIds: [],
  })
}

async function createEvent(page: Page, club: Club, leadUserId: string, name: string, short = false): Promise<string> {
  const start = Date.now() + (short ? 90000 : 7 * 86400000)
  const event = await apiWrite<{ id: string; version: number; status: string }>(page, `/clubs/${club.id}/events`, {
    name, description: 'Sự kiện dành cho kiểm thử.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + (short ? 15000 : 3600000)).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 20,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId,
  })
  expect(event.status).toBe('APPROVED')
  return event.id
}

async function eventFund(page: Page, club: Club, eventId: string): Promise<Fund> {
  const funds = await read<{ content: Fund[] }>(page, `/clubs/${club.id}/funds?kind=EVENT&size=100`)
  const fund = funds.content.find((item) => item.event?.id === eventId)
  if (!fund) throw new Error('Không tìm thấy quỹ sự kiện')
  return fund
}

async function cancelEvent(page: Page, club: Club, eventId: string): Promise<void> {
  const path = `/clubs/${club.id}/events/${eventId}`
  const event = await read<{ version: number }>(page, path)
  await apiWrite(page, `${path}/transitions`, { action: 'CANCEL', version: event.version, reason: 'Hủy sự kiện kiểm thử' })
}

test.describe('Tài chính với API thật', () => {
  test('ghi khoản thu kèm chứng từ, cập nhật số dư và mở chi tiết', async ({ page, club, account, member, secondMember }, testInfo) => {
    await setup(page, { club, account, member, secondMember })
    await page.goto(`/clubs/${club.id}/finance`)
    const balance = page.getByRole('region', { name: 'Số dư Quỹ chung' })
    await expect(balance.getByText('0', { exact: true })).toBeVisible()
    await balance.getByRole('button', { name: 'Ghi khoản thu' }).click()
    const sheet = page.getByRole('dialog', { name: 'Ghi khoản thu' })
    await sheet.getByRole('button', { name: 'Ghi khoản thu' }).click()
    await expect(sheet.getByText('Nhập số tiền.')).toBeVisible()
    await expect(sheet.getByText('Chọn hạng mục thu.')).toBeVisible()
    await sheet.getByRole('textbox', { name: 'Số tiền' }).fill('750000')
    await sheet.getByRole('combobox', { name: 'Hạng mục' }).selectOption('SPONSORSHIP')
    await sheet.getByRole('textbox', { name: 'Nội dung' }).fill('Tài trợ kiểm thử')
    await sheet.locator('input[type="file"]').setInputFiles({ name: 'bien-nhan.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 tong hop') })
    await expect(sheet.getByText('bien-nhan.pdf')).toBeVisible()
    await snap(page, testInfo, 'realRecordIncome', { fullPage: false })
    await sheet.getByRole('button', { name: 'Ghi khoản thu' }).click()
    await settleToast(page, 'Đã ghi khoản thu 750.000 đ vào Quỹ chung.')
    await expect(balance.getByText('750.000')).toBeVisible()
    await page.getByRole('button', { name: /Tài trợ kiểm thử/ }).click()
    const detail = await detailPage(page, 'Khoản thu')
    await expect(detail.getByText('Đã ghi sổ', { exact: true })).toBeVisible()
    await expect(detail.getByText('+750.000 đ')).toBeVisible()
    await expect(detail.getByText('bien-nhan.pdf')).toBeVisible()
  })

  test('đề xuất, duyệt và ghi chi vượt dự toán kèm chứng từ', async ({ page, club, account, member, secondMember }, testInfo) => {
    const fund = await setup(page, { club, account, member, secondMember })
    await fundIncome(page, club, fund.id)
    await switchUser(page, secondMember.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/finance`)
    await page.getByRole('button', { name: 'Đề xuất chi' }).click()
    const sheet = page.getByRole('dialog', { name: 'Đề xuất chi' })
    await sheet.getByRole('textbox', { name: 'Số tiền dự kiến' }).fill('350000')
    await sheet.getByRole('combobox', { name: 'Hạng mục' }).selectOption('PRINTING')
    await sheet.getByRole('textbox', { name: 'Nội dung' }).fill('In banner kiểm thử')
    await sheet.locator('input[type="file"]').setInputFiles({ name: 'bao-gia.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 tong hop') })
    await sheet.getByRole('button', { name: 'Gửi đề xuất' }).click()
    await settleToast(page, 'Đã gửi đề xuất chi 350.000 đ. Ban chủ nhiệm sẽ được báo để duyệt.')
    await page.getByRole('tab', { name: /Khoản chi/ }).click()
    await expect(page.getByRole('button', { name: /In banner kiểm thử/ }).getByText('Chờ duyệt')).toBeVisible()
    const list = await read<{ content: Transaction[] }>(page, `/clubs/${club.id}/transactions?type=EXPENSE`)
    const tx = list.content[0]
    if (!tx) throw new Error('Không tìm thấy khoản chi vừa đề xuất')
    await switchUser(page, member.fullName, account.email, account.password)
    await openNotification(page, /Khoản chi cần duyệt: In banner kiểm thử/)
    const detail = await detailPage(page, 'Khoản chi')
    await expect(detail.getByText('bao-gia.pdf')).toBeVisible()
    await detail.getByRole('button', { name: 'Duyệt' }).click()
    await settleToast(page, 'Đã duyệt khoản chi.')
    await expect(detail.getByText('Đã duyệt, chờ ghi sổ')).toBeVisible()
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    await openNotification(page, /Khoản chi chờ ghi sổ: In banner kiểm thử/)
    await detail.getByRole('button', { name: 'Ghi sổ' }).click()
    const confirm = page.getByRole('dialog', { name: 'Ghi sổ khoản chi' })
    await expect(confirm.getByRole('textbox', { name: 'Số thực chi' })).toHaveValue('350.000')
    await confirm.getByRole('textbox', { name: 'Số thực chi' }).fill('380000')
    await expect(confirm.getByText(/Chi vượt 30.000 đ so với số đã duyệt/)).toBeVisible()
    await confirm.getByRole('button', { name: 'Ghi sổ' }).click()
    await expect(confirm.getByText('Số thực chi trên 200.000 đ phải có hóa đơn, chứng từ.', { exact: true }).last()).toBeVisible()
    await confirm.locator('input[type="file"]').setInputFiles({ name: 'hoa-don.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 tong hop') })
    await confirm.getByRole('textbox', { name: 'Ghi chú' }).fill('Thêm khung treo banner.')
    await snap(page, testInfo, 'realPostExpense', { fullPage: false })
    await confirm.getByRole('button', { name: 'Ghi sổ' }).click()
    await settleToast(page, 'Đã ghi sổ 350.000 đ; phần vượt 30.000 đ chờ duyệt bổ sung.')
    await expect(detail.getByRole('region', { name: 'Hóa đơn, chứng từ chi' }).getByText('hoa-don.pdf')).toBeVisible()
    await expect(detail.getByRole('region', { name: 'Báo giá, dự toán' }).getByText('bao-gia.pdf')).toBeVisible()
    await detail.getByRole('region', { name: 'Khoản chi bổ sung' }).getByRole('button', { name: /Chi vượt/ }).click()
    await expect((await detailPage(page, 'Khoản chi')).getByText('−30.000 đ')).toBeVisible()
    const saved = await read<Transaction>(page, `/clubs/${club.id}/transactions/${tx.id}`)
    expect(saved.status).toBe('POSTED')
    expect(saved.amount).toBe(350000)
    await page.goto(`/clubs/${club.id}/finance`)
    await expect(page.getByRole('region', { name: 'Số dư Quỹ chung' }).getByText('650.000')).toBeVisible()
    await switchUser(page, secondMember.fullName, member.email, member.password)
    await openNotification(page, /Khoản chi của bạn vượt số đã duyệt: In banner kiểm thử/)
    await expect((await detailPage(page, 'Khoản chi')).getByText('−30.000 đ')).toBeVisible()
  })

  test('người đề xuất hủy khoản chi đã duyệt với lý do', async ({ page, club, account, member, secondMember }) => {
    const fund = await setup(page, { club, account, member, secondMember })
    await fundIncome(page, club, fund.id)
    await switchUser(page, secondMember.fullName, member.email, member.password)
    const path = `/clubs/${club.id}`
    const tx = await apiWrite<Transaction>(page, `${path}/transactions`, {
      fundId: fund.id, type: 'EXPENSE', amount: 150000, category: 'EQUIPMENT', description: 'Mua capo kiểm thử', attachmentIds: [],
    })
    await switchUser(page, member.fullName, account.email, account.password)
    await apiWrite(page, `${path}/transactions/${tx.id}/transitions`, { action: 'APPROVE', version: tx.version })
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/finance/transactions/${tx.id}`)
    const detail = await detailPage(page, 'Khoản chi')
    await detail.getByRole('button', { name: 'Hủy khoản chi' }).click()
    const reason = page.getByRole('dialog', { name: 'Hủy khoản chi' })
    await reason.getByRole('textbox').fill('Không cần mua capo nữa.')
    await reason.getByRole('button', { name: 'Hủy khoản chi' }).click()
    await settleToast(page, 'Đã hủy khoản chi.')
    await expect(detail.getByText('Đã hủy', { exact: true })).toBeVisible()
    await expect(detail.getByText('Không cần mua capo nữa.')).toBeVisible()
    await expect(detail.getByText('Không chi (đã hủy)')).toBeVisible()
    await switchUser(page, member.fullName, secondMember.email, secondMember.password)
    await openNotification(page, /Khoản chi đã bị hủy: Mua capo kiểm thử/)
    await expect((await detailPage(page, 'Khoản chi')).getByRole('button', { name: 'Ghi sổ' })).toHaveCount(0)
  })

  test('điều chỉnh giảm quỹ cần người khác duyệt và ghi sổ', async ({ page, club, account, member, secondMember }, testInfo) => {
    const fund = await setup(page, { club, account, member, secondMember })
    const original = await fundIncome(page, club, fund.id)
    await page.goto(`/clubs/${club.id}/finance/transactions/${original.id}`)
    const detail = await detailPage(page, 'Khoản thu')
    await detail.getByRole('button', { name: 'Tạo điều chỉnh' }).click()
    const sheet = page.getByRole('dialog', { name: 'Tạo điều chỉnh' })
    await sheet.getByRole('radio', { name: /Giảm quỹ/ }).check()
    await sheet.getByRole('textbox', { name: 'Số tiền điều chỉnh' }).fill('50000')
    await sheet.getByRole('textbox', { name: 'Lý do' }).fill('Điều chỉnh tài trợ ghi thừa')
    await snap(page, testInfo, 'realAdjustment', { fullPage: false })
    await sheet.getByRole('button', { name: 'Gửi duyệt' }).click()
    await expect(sheet).toHaveCount(0)
    const list = await read<{ content: Transaction[] }>(page, `/clubs/${club.id}/transactions?type=ADJUSTMENT`)
    const adjustment = list.content[0]
    if (!adjustment) throw new Error('Không tìm thấy điều chỉnh')
    await switchUser(page, secondMember.fullName, account.email, account.password)
    await page.goto(`/clubs/${club.id}/finance/transactions/${adjustment.id}`)
    const toApprove = await detailPage(page, 'Điều chỉnh')
    await toApprove.getByRole('button', { name: 'Duyệt' }).click()
    const confirm = page.getByRole('dialog', { name: 'Duyệt điều chỉnh giảm quỹ' })
    await expect(confirm.getByText('1.000.000 đ')).toBeVisible()
    await expect(confirm.getByText('950.000 đ')).toBeVisible()
    await confirm.getByRole('button', { name: 'Duyệt' }).click()
    await settleToast(page, 'Đã duyệt điều chỉnh, giao dịch đã được ghi sổ.')
    await expect(toApprove.getByText('Đã ghi sổ', { exact: true }).first()).toBeVisible()
    const updated = await read<Fund>(page, `/clubs/${club.id}/funds/${fund.id}`)
    expect(updated.balance).toBe(950000)
  })

  test('thành viên chỉ xem và lọc sổ quỹ chung', async ({ page, club, account, member, secondMember, otherDepartmentMember }) => {
    const fund = await setup(page, { club, account, member, secondMember })
    await fundIncome(page, club, fund.id)
    await apiWrite(page, `/clubs/${club.id}/transactions`, {
      fundId: fund.id, type: 'INCOME', amount: 100000, category: 'OTHER_INCOME', description: 'Khoản thu khác kiểm thử',
      occurredOn: new Date(Date.now() - 86400000).toISOString().slice(0, 10), attachmentIds: [],
    })
    await switchUser(page, secondMember.fullName, otherDepartmentMember.email, otherDepartmentMember.password)
    await page.goto(`/clubs/${club.id}/finance`)
    await expect(page.getByRole('region', { name: 'Số dư Quỹ chung' }).getByText('1.100.000')).toBeVisible()
    await expect(page.getByRole('button', { name: /Khoản thu khác kiểm thử/ })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Ghi khoản thu' })).toHaveCount(0)
    await expect(page.getByRole('button', { name: 'Đề xuất chi' })).toHaveCount(0)
    await expect(page.getByRole('tab', { name: /Khoản chi/ })).toHaveCount(0)
    await (await openFilters(page, page.getByRole('region', { name: 'Sổ quỹ' }))).getByRole('combobox', { name: 'Hạng mục' }).selectOption('SPONSORSHIP')
    await closeFilters(page)
    await expect(page.getByRole('button', { name: /Tài trợ kiểm thử/ })).toBeVisible()
    await expect(page.getByRole('button', { name: /Khoản thu khác kiểm thử/ })).toHaveCount(0)
  })

  test('quyết toán quỹ sự kiện đã kết thúc rồi đóng sự kiện', async ({ page, club, account, member, secondMember }, testInfo) => {
    test.slow()
    await setup(page, { club, account, member, secondMember })
    await switchUser(page, secondMember.fullName, account.email, account.password)
    const eventId = await createEvent(page, club, member.id, 'Giao lưu kiểm thử', true)
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    const fund = await eventFund(page, club, eventId)
    await fundIncome(page, club, fund.id, 750000)
    const eventPath = `/clubs/${club.id}/events/${eventId}`
    await expect.poll(async () => (await read<{ status: string }>(page, eventPath)).status, { timeout: 180000, intervals: [5000] }).toBe('ENDED')
    await page.goto(`${eventPath}?tab=fund`)
    const card = page.getByRole('region', { name: 'Số dư Quỹ Giao lưu kiểm thử' })
    await expect(card.getByText('750.000')).toBeVisible()
    await expect(page.getByText('Cần quyết toán quỹ sự kiện trước khi đóng sự kiện.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Đóng sự kiện' })).toHaveCount(0)
    await card.getByRole('button', { name: 'Quyết toán quỹ' }).click()
    const confirm = page.getByRole('dialog', { name: 'Quyết toán quỹ sự kiện' })
    await expect(confirm.getByText('750.000 đ')).toBeVisible()
    await snap(page, testInfo, 'realSettleEventFund', { fullPage: false })
    await confirm.getByRole('button', { name: 'Quyết toán' }).click()
    await expect(card.getByText(/Đã quyết toán ngày/)).toBeVisible()
    expect((await read<Fund>(page, `/clubs/${club.id}/funds/${fund.id}`)).balance).toBe(0)
    await page.goto(`/clubs/${club.id}/finance`)
    await expect(page.getByRole('region', { name: 'Số dư Quỹ chung' }).getByText('750.000')).toBeVisible()
    await page.getByRole('button', { name: /Quyết toán Quỹ Giao lưu kiểm thử/ }).click()
    await expect((await detailPage(page, 'Chuyển quỹ')).getByText('+750.000 đ')).toBeVisible()
    await switchUser(page, secondMember.fullName, account.email, account.password)
    await page.goto(`${eventPath}?tab=fund`)
    await page.getByRole('button', { name: 'Đóng sự kiện' }).click()
    const close = page.getByRole('dialog', { name: 'Đóng sự kiện' })
    await expect(close.getByText(/không mở lại được/)).toBeVisible()
    await close.getByRole('button', { name: 'Đóng sự kiện' }).click()
    await settleToast(page, 'Đã đóng sự kiện. Hồ sơ sự kiện chuyển sang chỉ đọc.')
    await expect(page.getByText('Đã đóng').first()).toBeVisible()
  })

  test('chặn quyết toán và đóng sự kiện khi còn tạm ứng mở', async ({ page, club, account, member, secondMember }) => {
    test.slow()
    await setup(page, { club, account, member, secondMember })
    await switchUser(page, secondMember.fullName, account.email, account.password)
    const eventId = await createEvent(page, club, member.id, 'Sự kiện còn tạm ứng', true)
    const fund = await eventFund(page, club, eventId)
    await switchUser(page, account.fullName, member.email, member.password)
    const advance = await apiWrite<{ status: string }>(page, `/clubs/${club.id}/advances`, {
      fundId: fund.id, amount: 300000, purpose: 'Mua quà khách mời', category: 'OTHER_EXPENSE',
      settleBy: new Date(Date.now() + 7 * 86400000).toISOString().slice(0, 10),
    })
    expect(advance.status).toBe('PROPOSED')
    await switchUser(page, member.fullName, account.email, account.password)
    await expect.poll(async () => (await read<{ status: string }>(page, `/clubs/${club.id}/events/${eventId}`)).status, { timeout: 180000, intervals: [5000] }).toBe('ENDED')
    await page.goto(`/clubs/${club.id}/events/${eventId}?tab=fund`)
    await expect(page.getByText('Cần quyết toán các tạm ứng và quỹ sự kiện trước khi đóng sự kiện.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Đóng sự kiện' })).toHaveCount(0)
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    await page.goto(`/clubs/${club.id}/events/${eventId}?tab=fund`)
    const card = page.getByRole('region', { name: 'Số dư Quỹ Sự kiện còn tạm ứng' })
    await expect(card.getByText('Còn 1 tạm ứng chưa quyết toán xong. Chốt hết tạm ứng mới quyết toán được quỹ này.')).toBeVisible()
    await expect(card.getByRole('button', { name: 'Quyết toán quỹ' })).toHaveCount(0)
  })

  test('chia số dư quỹ sự kiện cho CLB đồng tổ chức khi quyết toán', async ({ page, club, account, member, secondMember }) => {
    test.slow()
    await setup(page, { club, account, member, secondMember })
    await switchUser(page, secondMember.fullName, account.email, account.password)
    const coHost = await createClub(page)
    const eventId = await createEvent(page, club, member.id, 'Giao lưu đồng tổ chức', true)
    const invite = await apiWrite<{ id: string; version: number }>(page, `/clubs/${club.id}/events/${eventId}/co-hosts`, {
      clubId: coHost.id, message: 'Mời đồng tổ chức kiểm thử',
    })
    await apiWrite(page, `/clubs/${coHost.id}/co-host-invitations/${invite.id}/decision`, { decision: 'ACCEPT', version: invite.version })
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    const fund = await eventFund(page, club, eventId)
    await fundIncome(page, club, fund.id, 750000)
    await expect.poll(async () => (await read<{ status: string }>(page, `/clubs/${club.id}/events/${eventId}`)).status, { timeout: 180000, intervals: [5000] }).toBe('ENDED')
    await page.goto(`/clubs/${club.id}/events/${eventId}?tab=fund`)
    await page.getByRole('region', { name: 'Số dư Quỹ Giao lưu đồng tổ chức' }).getByRole('button', { name: 'Quyết toán quỹ' }).click()
    const confirm = page.getByRole('dialog', { name: 'Quyết toán quỹ sự kiện' })
    await confirm.getByRole('textbox', { name: `Số tiền chia cho ${coHost.name}` }).fill('900000')
    await expect(confirm.getByText(/Tổng khoản chia 900.000 đ vượt số dư 750.000 đ/)).toBeVisible()
    await confirm.getByRole('textbox', { name: `Số tiền chia cho ${coHost.name}` }).fill('300000')
    await confirm.getByRole('textbox', { name: `Ghi chú cho ${coHost.name}` }).fill('Phần giao lưu')
    await expect(confirm.getByRole('status')).toContainText('450.000 đ')
    await confirm.getByRole('button', { name: 'Quyết toán' }).click()
    await expect(page.getByRole('button', { name: new RegExp(`Chia cho ${coHost.name} khi quyết toán`) })).toBeVisible()
    expect((await read<Fund>(page, `/clubs/${club.id}/funds/${fund.id}`)).status).toBe('SETTLED')
    await page.goto(`/clubs/${club.id}/finance`)
    await expect(page.getByRole('region', { name: 'Số dư Quỹ chung' }).getByText('450.000')).toBeVisible()
  })

  test('hoàn trả quỹ sự kiện đã hủy rồi quyết toán khi hết khoản chờ', async ({ page, club, account, member, secondMember }) => {
    const fund = await setup(page, { club, account, member, secondMember })
    await switchUser(page, secondMember.fullName, account.email, account.password)
    const eventId = await createEvent(page, club, member.id, 'Sự kiện đã hủy')
    await cancelEvent(page, club, eventId)
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    const event = await eventFund(page, club, eventId)
    await fundIncome(page, club, event.id, 200000)
    const url = `/clubs/${club.id}/events/${eventId}?tab=fund`
    await page.goto(url)
    const checklist = page.getByRole('region', { name: 'Việc cần xong trước khi quyết toán' })
    await expect(checklist.getByText('Không còn khoản chờ duyệt hay chờ ghi sổ.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Đề xuất tạm ứng' })).toHaveCount(0)
    await checklist.getByRole('button', { name: 'Ghi hoàn trả' }).click()
    const sheet = page.getByRole('dialog', { name: 'Ghi hoàn trả' })
    await expect(sheet.getByRole('combobox', { name: 'Hạng mục' })).toHaveValue('REFUND')
    await sheet.getByRole('textbox', { name: 'Số tiền dự kiến' }).fill('200000')
    await sheet.getByRole('textbox', { name: 'Nội dung' }).fill('Hoàn tài trợ kiểm thử')
    await sheet.getByRole('button', { name: 'Gửi đề xuất' }).click()
    await expect(checklist.getByText(/Còn 1 khoản chờ duyệt hoặc chờ ghi sổ/)).toBeVisible()
    await expect(checklist.getByRole('button', { name: 'Quyết toán quỹ' })).toHaveCount(0)
    await switchUser(page, secondMember.fullName, account.email, account.password)
    await openNotification(page, /Khoản chi cần duyệt: Hoàn tài trợ kiểm thử/)
    const detail = await detailPage(page, 'Khoản chi')
    await expect(detail.getByText('Hoàn trả')).toBeVisible()
    await detail.getByRole('button', { name: 'Duyệt' }).click()
    await settleToast(page, 'Đã duyệt khoản chi.')
    await switchUser(page, account.fullName, secondMember.email, secondMember.password)
    await openNotification(page, /Khoản chi chờ ghi sổ: Hoàn tài trợ kiểm thử/)
    await detail.getByRole('button', { name: 'Ghi sổ' }).click()
    await page.getByRole('dialog', { name: 'Ghi sổ khoản chi' }).getByRole('button', { name: 'Ghi sổ' }).click()
    await settleToast(page, 'Đã ghi sổ khoản chi.')
    await page.goto(url)
    await checklist.getByRole('button', { name: 'Quyết toán quỹ' }).click()
    const confirm = page.getByRole('dialog', { name: 'Quyết toán quỹ sự kiện' })
    await expect(confirm.getByText('Quỹ không còn số dư nên không có giao dịch chuyển quỹ.')).toBeVisible()
    await confirm.getByRole('button', { name: 'Quyết toán' }).click()
    await expect(checklist).toHaveCount(0)
    expect((await read<Fund>(page, `/clubs/${club.id}/funds/${event.id}`)).status).toBe('SETTLED')
    expect((await read<Fund>(page, `/clubs/${club.id}/funds/${fund.id}`)).balance).toBe(0)
  })
})
