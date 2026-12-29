import { expect, test } from '@playwright/test'
import { admit, foundClub, inSeconds, sampleClub, signIn, uniqueName, visitor, vnDay, type Member, type TestClub } from './client.ts'

const event = (name: string, start: number, end: number, extra: Partial<{ capacity: number; openToGuests: boolean; publicActivity: boolean; leadUserId: string }> = {}) => ({
  name,
  description: 'Sự kiện kiểm tra luồng.',
  startAt: inSeconds(start),
  endAt: inSeconds(end),
  format: 'OFFLINE' as const,
  location: 'Hội trường A',
  onlineUrl: null,
  capacity: extra.capacity ?? null,
  registrationDeadline: null,
  openToGuests: extra.openToGuests ?? false,
  publicActivity: extra.publicActivity ?? false,
  leadUserId: extra.leadUserId ?? null,
})

async function open(actor: Member, club: TestClub, id: string) {
  const current = await actor.do('eventRepository', 'get', club.id, id)
  return actor.do('eventRepository', 'transition', club.id, id, { action: 'OPEN_REGISTRATION', version: current.version })
}

test('đề xuất, từ chối, duyệt, lập BTC, CTV, CLB đồng tổ chức, tự đăng ký vào tiểu ban', async ({ browser }) => {
  const [president, lead, member, partner, collaborator] = await Promise.all(['tam.duong', 'kiet.ly', 'vy.hoang', 'hieu.luong', 'son.ta'].map((name) => signIn(browser, name)))
  if (!president || !lead || !member || !partner || !collaborator) throw new Error('Thiếu tài khoản')
  const club = await foundClub(president)
  const other = await foundClub(partner, 'CLB Đối tác')
  await admit(club, [lead, member])

  const day = 86_400
  let proposal = await lead.do('eventRepository', 'create', club.id, event('Đêm nhạc', 6 * day, 6 * day + 7200))
  expect(proposal.status).toBe('DRAFT')
  proposal = await lead.do('eventRepository', 'transition', club.id, proposal.id, { action: 'SUBMIT', version: proposal.version })
  await member.refused('EVENT_NOT_FOUND', 'eventRepository', 'get', club.id, proposal.id)
  proposal = await president.do('eventRepository', 'transition', club.id, proposal.id, { action: 'REJECT', version: proposal.version, reason: 'Chưa rõ kinh phí.' })
  proposal = await lead.do('eventRepository', 'transition', club.id, proposal.id, { action: 'SUBMIT', version: proposal.version })
  const approved = await president.do('eventRepository', 'transition', club.id, proposal.id, { action: 'APPROVE', version: proposal.version, leadUserId: lead.id })
  expect(approved).toMatchObject({ status: 'APPROVED', lead: { id: lead.id } })
  expect(approved.fundId).not.toBeNull()

  const stage = await lead.do('eventRepository', 'createSubcommittee', club.id, approved.id, { name: 'Sân khấu', description: '', quota: 1, leadUserId: null })
  const candidates = await lead.do('eventRepository', 'staffCandidates', club.id, approved.id, '')
  expect(candidates.find((candidate) => candidate.id === member.id)?.conflicts).toBeInstanceOf(Array)
  await lead.do('eventRepository', 'addStaff', club.id, approved.id, stage.id, member.id)
  await lead.do('eventRepository', 'setSubcommitteeLead', club.id, approved.id, stage.id, { userId: member.id, reason: null })

  await collaborator.refused('EVENT_NOT_FOUND', 'eventRepository', 'get', club.id, approved.id)
  await lead.do('eventRepository', 'addCollaborator', club.id, approved.id, stage.id, collaborator.email)
  expect((await collaborator.do('eventRepository', 'get', club.id, approved.id)).name).toBe('Đêm nhạc')
  expect((await collaborator.do('clubRepository', 'getClub', club.id)).viewerRole).toBe('EVENT_GUEST')
  await collaborator.refused('NOT_A_MEMBER', 'memberRepository', 'list', club.id, {})
  const task = await member.do('taskRepository', 'create', club.id, {
    title: 'Dựng sân khấu', description: '', scopeType: 'SUBCOMMITTEE', scopeId: stage.id, ownerId: collaborator.id, collaboratorIds: [], startAt: inSeconds(0), dueAt: inSeconds(2 * day), prerequisiteIds: [], priority: 'HIGH',
  })
  await collaborator.do('taskRepository', 'transition', club.id, task.id, { action: 'START', version: task.version })

  const invited = await lead.do('eventRepository', 'inviteCoHost', club.id, approved.id, { clubId: other.id, message: 'Mời CLB cùng tổ chức.' })
  const waiting = await partner.do('eventRepository', 'coHostInvitations', other.id)
  const invitation = waiting.find((item) => item.id === invited.id)
  if (!invitation) throw new Error('CLB đối tác không thấy lời mời')
  await partner.do('eventRepository', 'decideCoHost', other.id, invitation.id, { decision: 'ACCEPT', note: null, version: invitation.version })
  const shared = await partner.do('eventRepository', 'get', club.id, approved.id)
  expect(shared.viewingAsCoHost?.id).toBe(other.id)
  expect(shared.allowedActions).not.toContain('OPEN_REGISTRATION')
  expect((await partner.do('eventRepository', 'subcommittees', club.id, approved.id)).length).toBe(1)

  const sound = await lead.do('eventRepository', 'createSubcommittee', club.id, approved.id, { name: 'Âm thanh', description: '', quota: 1, leadUserId: null })
  await lead.do('eventRepository', 'setStaffSignup', club.id, approved.id, { open: true, version: (await lead.do('eventRepository', 'get', club.id, approved.id)).version })
  const signup = await member.do('eventRepository', 'signUpStaff', club.id, approved.id, { subcommitteeId: sound.id })
  expect(signup.mySubcommitteeName).toContain('Âm thanh')
  await president.do('eventRepository', 'signUpStaff', club.id, approved.id, { subcommitteeId: sound.id, note: 'Mình muốn hỗ trợ thêm.' })
  const pending = await lead.do('eventRepository', 'staffSignupRequests', club.id, approved.id)
  await lead.do('eventRepository', 'approveStaffSignup', club.id, approved.id, pending[0]?.id ?? '')
})

test('đăng ký, danh sách chờ, dời giờ, xác nhận lại, hủy', async ({ browser }) => {
  const [president, first, second] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly'), signIn(browser, 'vy.hoang')])
  const club = await foundClub(president)
  await admit(club, [first, second])
  const day = 86_400
  const created = await president.do('eventRepository', 'create', club.id, event('Workshop', 8 * day, 8 * day + 7200, { capacity: 1, leadUserId: president.id }))
  await open(president, club, created.id)
  const seat = await first.do('eventRepository', 'register', club.id, created.id)
  expect(seat.status).toBe('CONFIRMED')
  expect((await second.do('eventRepository', 'register', club.id, created.id)).status).toBe('WAITLISTED')
  await first.refused('ALREADY_REGISTERED', 'eventRepository', 'register', club.id, created.id)

  const current = await president.do('eventRepository', 'get', club.id, created.id)
  const moved = await president.do('eventRepository', 'reschedule', club.id, created.id, { startAt: inSeconds(9 * day), endAt: inSeconds(9 * day + 7200), registrationDeadline: null, reason: 'Trùng lịch phòng.', version: current.version })
  expect(moved.lastScheduleChange?.reason).toBe('Trùng lịch phòng.')
  expect((await first.do('eventRepository', 'get', club.id, created.id)).myRegistration?.status).toBe('RECONFIRM_PENDING')
  expect((await first.do('eventRepository', 'reconfirmRegistration', club.id, created.id, seat.id)).status).toBe('CONFIRMED')
  await first.do('eventRepository', 'cancelRegistration', club.id, created.id, seat.id)
  expect((await second.do('eventRepository', 'get', club.id, created.id)).myRegistration?.status).toBe('CONFIRMED')

  const latest = await president.do('eventRepository', 'get', club.id, created.id)
  const cancelled = await president.do('eventRepository', 'transition', club.id, created.id, { action: 'CANCEL', version: latest.version, reason: 'Không thuê được phòng.' })
  expect(cancelled.status).toBe('CANCELLED')
  await second.refused('REGISTRATION_CLOSED', 'eventRepository', 'register', club.id, created.id)
})

test('khách mời, điểm danh, quỹ sự kiện, tạm ứng, quyết toán, đóng sự kiện, báo cáo', async ({ browser }) => {
  const [president, treasurer, member, guest] = await Promise.all([signIn(browser, 'anh.nguyen'), signIn(browser, 'mai.vo'), signIn(browser, 'ha.le'), visitor(browser)])
  const club = await sampleClub(president)

  const name = uniqueName('Ngày hội')
  const created = await president.do('eventRepository', 'create', club.id, event(name, 25, 40, { capacity: 20, openToGuests: true, publicActivity: true, leadUserId: president.id }))
  await open(president, club, created.id)
  const publicEvent = await guest.do('publicEventRepository', 'get', created.id)
  expect(publicEvent.name).toBe(name)
  expect(publicEvent).not.toHaveProperty('onlineUrl')
  const pass = await guest.do('publicEventRepository', 'registerGuest', created.id, { fullName: 'Khách Thử', email: `${uniqueName('khach').replace(/\s/g, '')}@example.com` })
  expect((await guest.do('publicEventRepository', 'pass', pass.code)).status).toBe('CONFIRMED')
  await member.do('eventRepository', 'register', club.id, created.id)

  const fundId = created.fundId ?? (await president.do('eventRepository', 'get', club.id, created.id)).fundId ?? ''
  let income = await treasurer.do('financeRepository', 'create', club.id, { fundId, type: 'INCOME', amount: 2_000_000, category: 'SPONSORSHIP', description: 'Nhà tài trợ', occurredOn: vnDay(), attachmentIds: [] })
  if (income.allowedActions.includes('POST')) income = await treasurer.do('financeRepository', 'transition', club.id, income.id, { action: 'POST', version: income.version })
  expect(income.status).toBe('POSTED')
  const advance = await member.refused('FORBIDDEN', 'advanceRepository', 'propose', club.id, { fundId, amount: 500_000, purpose: 'Mua nước', category: 'FOOD', settleBy: vnDay(5) })
  expect(advance.status).toBe(403)

  await expect.poll(async () => (await president.do('eventRepository', 'get', club.id, created.id)).status, { timeout: 40_000, intervals: [2000] }).toBe('ONGOING')
  const activity = { type: 'EVENT' as const, clubId: club.id, id: created.id }
  const shown = await president.do('attendanceRepository', 'code', activity, vnDay())
  const code = new URL(shown.payload).searchParams.get('code') ?? ''
  expect((await member.do('attendanceRepository', 'checkIn', activity, { code, day: vnDay() })).alreadyRecorded).toBe(false)
  const guests = await president.do('eventRepository', 'guestRegistrations', club.id, created.id, { day: vnDay() })
  await president.do('eventRepository', 'checkInGuest', club.id, created.id, guests[0]?.id ?? '', vnDay())

  await expect.poll(async () => (await president.do('eventRepository', 'get', club.id, created.id)).status, { timeout: 40_000, intervals: [2000] }).toBe('ENDED')
  const sheet = await president.do('attendanceRepository', 'sheet', activity, { day: vnDay() })
  expect(sheet.counts.present + sheet.counts.late).toBeGreaterThanOrEqual(1)
  await president.do('attendanceRepository', 'close', activity, { action: 'CLOSE', day: vnDay(), version: sheet.version })
  let ended = await president.do('eventRepository', 'get', club.id, created.id)
  await president.refused('FUND_NOT_SETTLED', 'eventRepository', 'transition', club.id, created.id, { action: 'CLOSE', version: ended.version })
  const report = await president.do('eventRepository', 'report', club.id, created.id)
  expect(report).toBeTruthy()
  for (const format of ['xlsx', 'pdf'] as const) expect((await president.do('eventRepository', 'exportReport', club.id, created.id, format)).blob.size).toBeGreaterThan(500)

  const fund = await treasurer.do('financeRepository', 'fund', club.id, fundId)
  const settled = await treasurer.do('financeRepository', 'settle', club.id, fundId, fund.version)
  expect(settled.status).toBe('SETTLED')
  ended = await president.do('eventRepository', 'get', club.id, created.id)
  const closed = await president.do('eventRepository', 'transition', club.id, created.id, { action: 'CLOSE', version: ended.version })
  expect(closed.status).toBe('CLOSED')
  expect((await treasurer.do('financeRepository', 'fund', club.id, fundId)).balance).toBe(0)
  const moved = await member.do('financeRepository', 'transactions', club.id, { fundId: club.generalFundId, type: ['TRANSFER'], q: name })
  expect(moved.content[0]?.amount).toBe(fund.balance)
})
