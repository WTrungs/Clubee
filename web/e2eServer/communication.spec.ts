import { expect, test } from '@playwright/test'
import { admit, foundClub, sampleClub, signIn, uniqueName, vnDay } from './client.ts'

test('thông báo, tin tức, đọc và ghim, điểm đóng góp, nhật ký', async ({ browser }) => {
  const [president, member] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly')])
  const club = await foundClub(president)
  await admit(club, [member])
  const title = uniqueName('Họp gấp')
  const sent = await president.do('notificationRepository', 'sendAnnouncement', club.id, { audience: { kind: 'CLUB', scopeId: club.id }, title, body: 'Tối nay 19 giờ.', sendEmail: false })
  await member.refused('FORBIDDEN', 'notificationRepository', 'sendAnnouncement', club.id, { audience: { kind: 'CLUB', scopeId: club.id }, title: 'Không được gửi', body: 'Nội dung', sendEmail: false })
  const inbox = await member.do('notificationRepository', 'list', { q: title })
  const notice = inbox.content[0]
  if (!notice) throw new Error('Thành viên không nhận được thông báo')
  await member.do('notificationRepository', 'markRead', notice.id)
  const receipts = await president.do('notificationRepository', 'receipts', club.id, sent.id, { read: true })
  expect(receipts.content.map((row) => row.person.id)).toContain(member.id)
  await president.do('notificationRepository', 'pin', club.id, sent.id, true)

  const news = await president.do('newsRepository', 'create', club.id, { title: 'Khai giảng lớp guitar', body: 'Lớp mở vào tháng sau, mời các bạn đăng ký.' })
  await member.refused('NEWS_NOT_FOUND', 'newsRepository', 'get', club.id, news.id)
  const published = await president.do('newsRepository', 'publish', club.id, news.id, news.version)
  expect((await member.do('newsRepository', 'get', club.id, news.id)).title).toBe('Khai giảng lớp guitar')
  await president.do('newsRepository', 'hide', club.id, news.id, published.version)

  await president.do('contributionRepository', 'adjust', club.id, { userId: member.id, points: 5, reason: 'Hỗ trợ kho đồ.' })
  const points = await member.do('contributionRepository', 'mine', club.id, { period: 'CUSTOM', from: vnDay(-1), to: vnDay() })
  expect(points.total).toBe(5)
  const logs = await president.do('auditLogRepository', 'list', club.id, {})
  expect(logs.totalElements).toBeGreaterThan(3)
  expect(JSON.stringify(logs)).not.toMatch(/password|mật khẩu/i)
  await member.refused('FORBIDDEN', 'auditLogRepository', 'list', club.id, {})
})

test('báo cáo CLB, báo cáo ban và mọi tệp xuất', async ({ browser }) => {
  const [president, head] = await Promise.all([signIn(browser, 'anh.nguyen'), signIn(browser, 'linh.dang')])
  const club = await sampleClub(president)
  const query = { period: 'CUSTOM' as const, from: vnDay(-60), to: vnDay() }
  const report = await president.do('clubReportRepository', 'clubReport', club.id, query)
  expect(report.attendance.sessions.some((row) => row.departmentName !== null)).toBe(true)
  const departments = await head.do('clubReportRepository', 'departments', club.id)
  expect(departments.length).toBe(1)
  await head.do('clubReportRepository', 'departmentReport', club.id, departments[0]?.id ?? '', query)
  for (const format of ['xlsx', 'pdf'] as const) {
    expect((await president.do('clubReportRepository', 'exportClubReport', club.id, query, format)).blob.size).toBeGreaterThan(500)
    expect((await head.do('clubReportRepository', 'exportDepartmentReport', club.id, departments[0]?.id ?? '', query, format)).blob.size).toBeGreaterThan(500)
    expect((await president.do('contributionRepository', 'exportReport', club.id, query, format)).blob.size).toBeGreaterThan(500)
    expect((await president.do('auditLogRepository', 'export', club.id, {}, format)).blob.size).toBeGreaterThan(500)
    expect((await head.do('myReportRepository', 'exportReport', { clubId: club.id, ...query }, format)).blob.size).toBeGreaterThan(500)
  }
  expect((await president.do('memberRepository', 'exportList', club.id, {})).blob.size).toBeGreaterThan(500)
})

test('đình chỉ, mở lại, giải thể CLB', async ({ browser }) => {
  const [president, member] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly')])
  const club = await foundClub(president)
  await admit(club, [member])
  const active = await president.do('clubRepository', 'getClub', club.id)
  const suspended = await president.do('clubRepository', 'transition', club.id, { action: 'SUSPEND', reason: 'Nghỉ thi học kỳ.', version: active.version })
  await president.refused('CLUB_SUSPENDED', 'sessionRepository', 'create', club.id, { scopeType: 'CLUB', departmentId: null, title: 'Buổi khi tạm ngừng', description: '', startAt: new Date(Date.now() + 86_400_000).toISOString(), endAt: new Date(Date.now() + 90_000_000).toISOString(), location: 'B2', capacity: null, registrationDeadline: null })
  const reopened = await president.do('clubRepository', 'transition', club.id, { action: 'REACTIVATE', reason: 'Hết mùa thi.', version: suspended.version })
  const dissolved = await president.do('clubRepository', 'transition', club.id, { action: 'DISSOLVE', reason: 'Không còn hoạt động.', version: reopened.version })
  expect(dissolved.status).toBe('DISSOLVED')
  expect(dissolved.allowedActions.every((action) => action.startsWith('VIEW_'))).toBe(true)
  await president.refused('CLUB_DISSOLVED', 'newsRepository', 'create', club.id, { title: 'Tin sau giải thể', body: 'Nội dung tin.' })
  await member.page.goto(`/clubs/${club.id}`)
  await expect(member.page.getByText('Giải thể').first()).toBeVisible()
})
