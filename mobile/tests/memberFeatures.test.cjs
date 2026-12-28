// Chạy bằng node --test tests/memberFeatures.test.cjs; dùng TypeScript đã có sẵn.
const { test, beforeEach, afterEach, mock } = require('node:test')
const assert = require('node:assert/strict')
const { loadSrc } = require('./loadTs.cjs')
const { dispatchMemberFeatureMock: dispatch, resetMemberFeaturesMock } = loadSrc('api/mocks/memberFeaturesMock')
const { mockDb, createMockDb } = loadSrc('api/mocks/mockDb')
const { ApiError } = loadSrc('api/apiError')
const { monthDays, occursOn, shiftMonth } = loadSrc('features/schedule/viewModel/calendarDisplay')
const { validateUploadFile } = loadSrc('shared/lib/validateUploadFile')
const { mockDispatch } = loadSrc('api/mocks/mockRouter')
const { toggleValue } = loadSrc('shared/lib/toggleValue')
const { parseCustomPeriod, periodOptionsOf, resolvePeriodOption } = loadSrc('features/report/viewModel/periodFilter')
function call(userId, method, url, body) {
  const [pathname, query] = url.split('?')
  const user = mockDb.users.find((u) => u.id === userId)
  assert.ok(user, `Thiếu tài khoản ${userId}`)
  return dispatch(method, pathname, new URLSearchParams(query), body, user)
}
const get = (url, user = 'u-ha') => call(user, 'GET', url)
const post = (url, body, user = 'u-ha') => call(user, 'POST', url, body)
const error = (action, status, code) => assert.throws(action, (e) => e instanceof ApiError && e.status === status && (!code || e.code === code))
const event = '/clubs/c-guitar/events/evt-workshop'
const task = '/clubs/c-guitar/tasks/t-201'
const session = '/clubs/c-guitar/sessions/ses-3'
beforeEach(() => {
  mock.timers.enable({ apis: ['Date'], now: new Date('2026-11-30T10:00:00+07:00') })
  Object.assign(mockDb, createMockDb())
  resetMemberFeaturesMock()
})
afterEach(() => mock.timers.reset())

test('FR-EVT-11: đăng ký hết chỗ vào danh sách chờ, chặn đăng ký trùng', () => {
  const mine = post(`${event}/registrations`)
  assert.equal(mine.status, 'WAITLISTED')
  assert.equal(mine.waitlistPosition, 1)
  error(() => post(`${event}/registrations`), 409, 'ALREADY_REGISTERED')
  assert.equal(get(event).waitlistCount, 1)
})
test('FR-EVT-13: đôn chờ đúng thứ tự, thông báo một lần, chủ đăng ký mới hủy được', () => {
  post(`${event}/registrations`)
  post(`${event}/registrations`, undefined, 'u-bao')
  const mine = get(event, 'u-mai').myRegistration
  error(() => post(`${event}/registrations/${mine.id}/cancellation`), 404)
  post(`${event}/registrations/${mine.id}/cancellation`, undefined, 'u-mai')
  assert.equal(get(event).myRegistration.status, 'CONFIRMED')
  assert.ok(get(event).myRegistration.promotedAt)
  assert.equal(get(event, 'u-bao').myRegistration.waitlistPosition, 1)
  get(event)
  assert.equal(mockDb.notifications.filter((n) => n.userId === 'u-ha' && n.title.startsWith('Bạn đã được nhận chỗ: Workshop')).length, 1)
  assert.equal(get(event).confirmedCount, 2)
})
test('BR-EVT-03: 50 yêu cầu đồng thời với 10 chỗ chỉ nhận đúng 10', async () => {
  // Dùng chính endpoint đăng ký, tạo 50 thành viên độc lập, không thay trạng thái handler.
  for (let i = 0; i < 50; i++) {
    mockDb.users.push({ ...mockDb.users[0], id: `concurrent-${i}` })
    mockDb.memberships.push({ ...mockDb.memberships[0], id: `membership-${i}`, userId: `concurrent-${i}` })
  }
  // Sự kiện 12 chỗ: hai người nhận chỗ trước, sau đó 50 người đăng ký còn 10 chỗ.
  const url = '/clubs/c-guitar/events/evt-open'
  post(`${url}/registrations`, undefined, 'u-anh'); post(`${url}/registrations`, undefined, 'u-mai')
  const results = await Promise.all(Array.from({ length: 50 }, (_, i) => Promise.resolve().then(() => post(`${url}/registrations`, undefined, `concurrent-${i}`))))
  assert.equal(results.filter((r) => r.status === 'CONFIRMED').length, 10)
  assert.equal(results.filter((r) => r.status === 'WAITLISTED').length, 40)
  assert.equal(get(url).confirmedCount, 12)
})
test('FR-EVT-13/14: chặn hủy sát giờ, cho xác nhận lại đúng chủ và trong hạn', () => {
  mock.timers.setTime(new Date('2026-11-30T22:00:00+07:00').getTime())
  const soon = '/clubs/c-guitar/events/evt-soon', upcoming = get(soon), r = upcoming.myRegistration
  assert.equal(Date.parse(upcoming.startAt) - Date.now(), 6 * 3600000)
  assert.deepEqual(r.allowedActions, [])
  error(() => post(`${soon}/registrations/${r.id}/cancellation`), 422)
  const moved = '/clubs/c-guitar/events/evt-moved', mine = get(moved).myRegistration
  error(() => post(`${moved}/registrations/${mine.id}/reconfirmation`, undefined, 'u-bao'), 404)
  assert.equal(post(`${moved}/registrations/${mine.id}/reconfirmation`).status, 'CONFIRMED')
  error(() => post(`${moved}/registrations/${mine.id}/reconfirmation`), 422)
})
test('FR-EVT-14: quá hạn xác nhận tự hủy, không thông báo trùng', () => {
  const moved = '/clubs/c-guitar/events/evt-moved', mine = get(moved).myRegistration
  mock.timers.setTime(Date.now() + 5 * 86400000)
  assert.equal(get(moved).myRegistration, null)
  get(moved)
  error(() => post(`${moved}/registrations/${mine.id}/reconfirmation`), 422)
  assert.equal(mockDb.notifications.filter((n) => n.userId === 'u-ha' && n.title.includes('quá hạn xác nhận lại')).length, 1)
})
test('FR-ATT-03: đăng ký buổi giới hạn chỗ và hủy đăng ký của chính mình', () => {
  const limited = '/clubs/c-guitar/sessions/ses-2'
  const saved = post(`${limited}/registrations`)
  assert.equal(saved.myRegistration.status, 'WAITLISTED')
  assert.equal(saved.seats.waitlist, 1)
  assert.equal(post(`${limited}/registrations/${saved.myRegistration.id}/cancellation`).myRegistration, null)
  error(() => post(`${session}/registrations`), 422)
})
test('FR-ATT-04: lý do 5–500, chống đơn trùng, rút theo version và chặn sau giờ bắt đầu', () => {
  error(() => post(`${session}/absence-requests`, { reason: 'ốm' }), 400)
  const saved = post(`${session}/absence-requests`, { reason: 'Trùng lịch thi giữa kỳ.' })
  const absence = saved.myAbsenceRequest
  assert.equal(absence.status, 'PENDING')
  error(() => post(`${session}/absence-requests`, { reason: 'Trùng lịch thi.' }), 422)
  error(() => post(`${session}/absence-requests/${absence.id}/withdrawal`, { version: 99 }), 409)
  assert.equal(post(`${session}/absence-requests/${absence.id}/withdrawal`, { version: absence.version }).myAbsenceRequest, null)
  mock.timers.setTime(Date.now() + 5 * 86400000)
  error(() => post(`${session}/absence-requests`, { reason: 'Trùng lịch thi.' }), 422)
})
test('FR-TASK-02: lọc nhiều trạng thái, tìm không dấu, phân trang và tổng hợp CLB', () => {
  const first = get('/me/tasks?size=10')
  assert.ok(first.totalElements > 10)
  const second = get('/me/tasks?size=10&page=1')
  assert.ok(first.content.every((t) => !second.content.some((s) => s.id === t.id)))
  const selected = get('/me/tasks?status=ASSIGNED&status=IN_PROGRESS&clubId=c-guitar&q=thiet%20ke')
  assert.ok(selected.content.length > 0)
  assert.ok(selected.content.every((t) => ['ASSIGNED', 'IN_PROGRESS'].includes(t.status) && t.clubId === 'c-guitar'))
  assert.ok(get('/me/tasks/facets').clubs.length >= 2)
})
test('FR-TASK-03: chỉ người chính nộp, kiểm tra version, dữ liệu giữ nguyên khi lỗi', () => {
  const before = get(task)
  error(() => post(`${task}/transitions`, { action: 'SUBMIT', version: before.version, note: 'Kết quả' }, 'u-bao'), 403)
  error(() => post(`${task}/transitions`, { action: 'SUBMIT', version: 99, note: 'Kết quả' }), 409)
  assert.equal(get(task).status, before.status)
  error(() => post(`${task}/transitions`, { action: 'SUBMIT', version: before.version }), 400)
  const saved = post(`${task}/transitions`, { action: 'SUBMIT', version: before.version, note: 'Đã hoàn thành poster.' })
  assert.equal(saved.status, 'PENDING_REVIEW')
  assert.equal(saved.version, before.version + 1)
  error(() => post(`${task}/transitions`, { action: 'SUBMIT', version: before.version, note: 'Lặp' }), 409)
})
test('ST-TASK: bắt đầu việc mới rồi mới nộp, không tự nghiệm thu hoặc mở lại việc xong', () => {
  const mine = get('/me/tasks?status=ASSIGNED&size=50').content.find((t) => t.owner.id === 'u-ha')
  const url = `/clubs/${mine.clubId}/tasks/${mine.id}`
  error(() => post(`${url}/transitions`, { action: 'SUBMIT', version: mine.version, note: 'Bỏ bước' }), 422)
  const started = post(`${url}/transitions`, { action: 'START', version: mine.version })
  assert.equal(started.status, 'IN_PROGRESS')
  const submitted = post(`${url}/transitions`, { action: 'SUBMIT', version: started.version, note: 'Sản phẩm hoàn thành' })
  error(() => post(`${url}/transitions`, { action: 'APPROVE', version: submitted.version }), 422)
  const done = get('/me/tasks?status=DONE&size=50').content.find((t) => t.owner.id === 'u-ha')
  error(() => post(`/clubs/${done.clubId}/tasks/${done.id}/transitions`, { action: 'START', version: done.version }), 422)
})
test('FR-TASK-03/07: upload kiểm tra định dạng/15MB, tệp gắn đúng người và việc', () => {
  error(() => post(`${task}/attachments`, { name: 'virus.exe', size: 100, mimeType: 'application/octet-stream' }), 422)
  error(() => post(`${task}/attachments`, { name: 'large.pdf', size: 15 * 1024 * 1024 + 1, mimeType: 'application/pdf' }), 422)
  assert.equal(validateUploadFile({ name: 'empty.pdf', size: 0, mimeType: 'application/pdf' }).ok, false)
  const driveFile = post(`${task}/attachments`, { name: 'Drive.pdf', size: 0, mimeType: 'application/pdf' })
  assert.equal(driveFile.size, 0)
  const file = post(`${task}/attachments`, { name: 'poster.png', size: 1000, mimeType: 'image/png' })
  const version = get(task).version
  assert.deepEqual(post(`${task}/transitions`, { action: 'SUBMIT', version, attachmentIds: [file.id, driveFile.id] }).submission.attachments.map((attachment) => attachment.id).sort(), [file.id, driveFile.id].sort())
  assert.equal(validateUploadFile({ name: 'a.pdf', size: 15 * 1024 * 1024, mimeType: 'application/pdf' }).ok, true)
})
test('FR-TASK-07: người phối hợp bình luận, chỉ chủ/người giao ẩn, nội dung ẩn không bị trả về', () => {
  const comment = post(`${task}/comments`, { body: 'Mình hỗ trợ chỉnh màu.', attachmentIds: [] }, 'u-bao')
  error(() => post(`${task}/comments/${comment.id}/hiding`), 403)
  post(`${task}/comments/${comment.id}/hiding`, undefined, 'u-bao')
  const hidden = get(`${task}/comments`).comments[0]
  assert.equal(hidden.body, null); assert.deepEqual(hidden.attachments, []); assert.ok(hidden.hidden)
  error(() => post(`${task}/comments`, { body: ' ', attachmentIds: [] }), 400)
})
test('BR-SEC-01: không đọc/ghi chéo CLB; CTV chỉ xem sự kiện được mời', () => {
  error(() => get('/clubs/c-photo/events/evt-autumn'), 403)
  error(() => get('/me/dues?clubId=c-guitar', 'u-khanh'), 403)
  assert.ok(get('/clubs/c-volunteer/events/evt-vol-spring'))
  error(() => get('/me/dues?clubId=c-volunteer'), 403)
  error(() => get('/clubs/c-volunteer/events/not-invited'), 403)
  const m = mockDb.memberships.find((m) => m.userId === 'u-ha' && m.clubId === 'c-guitar')
  m.status = 'LEFT'
  error(() => get(task), 403)
  error(() => post(`${task}/transitions`, { action: 'SUBMIT', version: 1, note: 'Không còn quyền' }), 403)
})
test('BR-MEM-05: tạm nghỉ vẫn xem khoản đóng và việc cũ, không đăng ký hoặc xin phép vắng mới', () => {
  const m = mockDb.memberships.find((m) => m.userId === 'u-ha' && m.clubId === 'c-guitar')
  m.status = 'ON_LEAVE'
  assert.ok(get('/me/dues?clubId=c-guitar').length > 0)
  assert.ok(get(task))
  error(() => post(`${event}/registrations`), 403)
  assert.ok(!get(session).allowedActions.includes('REQUEST_ABSENCE'))
  const calendar = get('/me/calendar?clubId=c-guitar&from=2026-11-30&to=2026-12-15')
  assert.deepEqual(calendar.items.find((item) => item.id === 'evt-autumn')?.relations, ['REGISTERED'])
  assert.ok(!calendar.items.some((item) => item.relations.includes('OPEN') || item.relations.includes('AUDIENCE')))
})
test('lọc lịch sử đầy đủ qua phân trang, không bỏ sót trang sau', async () => {
  const { collectPageContent } = loadSrc('api/pagination')
  const seen = []
  const rows = await collectPageContent({ content: ['a'], page: 0, size: 1, totalPages: 3, totalElements: 3 }, async (page) => {
    seen.push(page)
    return { content: [page === 1 ? 'b' : 'c'], page, size: 1, totalPages: 3, totalElements: 3 }
  })
  assert.deepEqual(rows, ['a', 'b', 'c']); assert.deepEqual(seen, [1, 2])
})
test('FR-ATT-09: lịch tháng UTC+7, nhiều ngày và kết thúc đúng nửa đêm', () => {
  assert.equal(shiftMonth('2026-12', 1), '2027-01')
  const days = monthDays('2026-02')
  assert.equal(days.length % 7, 0)
  assert.equal(new Date(`${days[0]}T00:00:00Z`).getUTCDay(), 1)
  assert.equal(occursOn({ startAt: '2026-11-30T23:00:00+07:00', endAt: '2026-12-01T00:00:00+07:00' }, '2026-12-01'), false)
  const calendar = get('/me/calendar?from=2026-11-30&to=2026-12-31&clubId=c-guitar')
  assert.ok(calendar.items.some((a) => a.type === 'SESSION'))
  assert.ok(calendar.items.some((a) => a.type === 'EVENT'))
  assert.ok(calendar.items.every((a) => a.clubId === 'c-guitar'))
})
test('FR-ATT-10/RPT-02: chuyên cần không tính vắng có phép, lịch sử CLB đã rời, kỳ tùy chọn', () => {
  const report = get('/me/report?clubId=c-guitar&period=MONTH&key=2026-11')
  const t = report.attendance
  assert.equal(t.rate, (t.present + t.late) / (t.total - t.excused))
  assert.ok(get('/me/club-history').some((c) => c.clubId === 'c-photo' && c.status === 'LEFT'))
  assert.equal(get('/me/attendance?clubId=c-photo&period=CUSTOM&from=2026-08-01&to=2026-08-31').content[0].activity.title, 'Workshop chỉnh màu ảnh')
  assert.equal(get('/me/report?clubId=c-photo&period=MONTH&key=2026-11').attendance.rate, null)
  error(() => get('/me/report?clubId=c-guitar&period=CUSTOM&from=2026-02-31&to=2026-03-31'), 400)
  error(() => get('/me/report?clubId=c-volunteer&period=MONTH&key=2026-11'), 403)
})
test('FR-FIN-13/KPI-04: chỉ trả dữ liệu của mình, tổng điểm độc lập trang, miễn giảm và số còn thiếu', () => {
  const dues = get('/me/dues?clubId=c-guitar')
  assert.ok(dues.some((d) => d.exemption?.kind === 'REDUCED'))
  assert.ok(dues.some((d) => d.status === 'EXEMPT' && d.remaining === 0))
  assert.ok(dues.every((d) => d.remaining === d.amountDue - d.paidAmount && !('userId' in d)))
  const result = get('/me/contributions?clubId=c-guitar&period=MONTH&key=2026-11')
  assert.equal(result.person.id, 'u-ha')
  assert.equal(result.records.length, 18)
  assert.ok(result.records.every((row) => row.person.id === 'u-ha' && !('clubId' in row)))
  assert.equal(result.total, result.records.reduce((sum, row) => sum + row.points, 0))
  assert.deepEqual(result.bySource.map((row) => row.source).sort(), ['ATTENDANCE', 'ATTENDANCE_EDIT', 'EVENT_ROLE', 'MANUAL', 'TASK'])
  for (const summary of result.bySource) {
    const records = result.records.filter((row) => row.source === summary.source)
    assert.equal(summary.count, records.length)
    assert.equal(summary.points, records.reduce((sum, row) => sum + row.points, 0))
  }
  error(() => get('/me/contributions?clubId=c-photo&period=MONTH&key=2026-11'), 403, 'NOT_A_MEMBER')
})
test('FR-FIN-13, FR-KPI-04: đổi CLB làm việc thì quỹ và điểm đổi theo', () => {
  for (const [user, clubs] of [['u-ha', ['c-guitar', 'c-english']], ['u-anh', ['c-guitar', 'c-volunteer']]]) {
    const [a, b] = clubs.map((clubId) => ({
      dues: get(`/me/dues?clubId=${clubId}`, user),
      points: get(`/me/contributions?clubId=${clubId}&period=MONTH&key=2026-11`, user),
    }))
    const amounts = ({ dues }) => dues.map((d) => `${d.amountDue}/${d.paidAmount}`)
    assert.notDeepEqual(amounts(a), amounts(b))
    assert.notEqual(a.points.total, b.points.total)
    assert.notEqual(a.points.records.length, b.points.records.length)
    const ids = [...a.dues, ...b.dues].map((d) => d.campaign.id)
    assert.equal(new Set(ids).size, ids.length)
    assert.ok([...a.dues, ...b.dues].every((d) => d.remaining === d.amountDue - d.paidAmount && (!d.overdue || d.remaining > 0)))
  }
})
test('FR-RPT-02: bộ lọc kỳ mặc định tháng hiện tại, giữ kỳ đã chọn, không có kỳ thì trả rỗng', () => {
  const periods = get('/me/report-periods?clubId=c-guitar')
  const months = periodOptionsOf(periods, 'MONTH')
  assert.equal(resolvePeriodOption(months, null, '2026-11').key, '2026-11')
  assert.equal(resolvePeriodOption(months, '2026-09', '2026-11').key, '2026-09')
  assert.equal(resolvePeriodOption(months, 'khong-con', '2026-11').key, '2026-11')
  const terms = periodOptionsOf(periods, 'TERM')
  assert.equal(resolvePeriodOption(terms, null, '2026-11').kind, 'TERM')
  assert.equal(resolvePeriodOption(periodOptionsOf(undefined, 'MONTH'), null, '2026-11'), null)
  assert.deepEqual(periodOptionsOf(periods, 'CUSTOM'), [])
})
test('FR-RPT-01: chọn thêm, bỏ chọn trong bộ lọc nhiều lựa chọn không đổi mảng cũ', () => {
  const selected = ['ASSIGNED']
  assert.deepEqual(toggleValue(selected, 'DONE'), ['ASSIGNED', 'DONE'])
  assert.deepEqual(toggleValue(selected, 'ASSIGNED'), [])
  assert.deepEqual(selected, ['ASSIGNED'])
})
test('FR-RPT-02: khoảng ngày tùy chọn chỉ nhận ngày có thật, đúng thứ tự, tối đa 5 năm', () => {
  assert.deepEqual(parseCustomPeriod('01/11/2026', '30/11/2026'), { period: 'CUSTOM', from: '2026-11-01', to: '2026-11-30' })
  assert.ok(parseCustomPeriod('15/11/2026', '15/11/2026'))
  assert.equal(parseCustomPeriod('31/02/2026', '31/03/2026'), null)
  assert.equal(parseCustomPeriod('30/11/2026', '01/11/2026'), null)
  assert.equal(parseCustomPeriod('01/01/2020', '01/01/2026'), null)
  assert.equal(parseCustomPeriod('', '30/11/2026'), null)
})
test('FR-REC-08: nhận kết quả tuyển khi đang chờ duyệt gia nhập thì thành Thử việc, không kẹt Chờ duyệt', async () => {
  await mockDispatch('POST', '/auth/login', { email: 'ha.le@demo.test', password: '12345678' })
  const club = mockDb.clubs.find((c) => c.id === 'c-photo')
  const countBefore = club.memberCount
  await mockDispatch('POST', '/clubs/c-photo/join-requests', { introduction: 'Mình muốn tham gia nhóm hậu cần.', studentId: '26001003' })
  const app = (await mockDispatch('GET', '/me/applications')).find((row) => row.id === 'app-ha-photo')
  await mockDispatch('POST', '/me/applications/app-ha-photo/response', { decision: 'ACCEPT', version: app.version })
  const mine = mockDb.memberships.filter((m) => m.userId === 'u-ha' && m.clubId === 'c-photo' && m.status !== 'LEFT')
  assert.equal(mine.length, 1)
  assert.equal(mine[0].status, 'PROBATION')
  assert.equal(mine[0].departmentName, app.outcome.departmentName)
  assert.equal(mine[0].version, 2)
  assert.ok(mine[0].joinedOn)
  assert.equal(club.memberCount, countBefore + 1)
})
test('FR-ACC-05: email mới chỉ dùng để đăng nhập sau khi xác thực', async () => {
  const password = '12345678'
  const login = (email) => mockDispatch('POST', '/auth/login', { email, password })
  const confirm = () => mockDispatch('POST', '/me/email-change-requests/demo-confirm')
  await login('ha.le@demo.test')
  await assert.rejects(confirm, (e) => e.status === 422)
  await mockDispatch('POST', '/me/email-change-requests', { newEmail: 'ha.moi@demo.test', currentPassword: password })
  assert.equal((await mockDispatch('GET', '/me/profile')).email, 'ha.le@demo.test')
  await assert.rejects(() => login('ha.moi@demo.test'), (e) => e.status === 401)
  const profile = await confirm()
  assert.equal(profile.email, 'ha.moi@demo.test')
  assert.equal(profile.pendingEmail, null)
  await mockDispatch('POST', '/auth/logout')
  await assert.rejects(() => login('ha.le@demo.test'), (e) => e.status === 401)
  assert.equal((await login('ha.moi@demo.test')).id, 'u-ha')
})
test('tích hợp mockRouter nền tảng: đăng nhập, API Người 2, đăng xuất không phá phiên', async () => {
  await mockDispatch('POST', '/auth/login', { email: 'ha.le@demo.test', password: '12345678' })
  assert.ok((await mockDispatch('GET', '/me/tasks')).content.length > 0)
  assert.equal((await mockDispatch('GET', '/me')).id, 'u-ha')
  const contributions = await mockDispatch('GET', '/me/contributions?clubId=c-guitar&period=MONTH&key=2026-11')
  assert.equal(contributions.bySource.length, 5)
  const activity = mockDb.attendanceActivities.find((row) => row.clubId === 'c-guitar' && row.type === 'SESSION')
  assert.ok(activity)
  const historyUrl = '/me/attendance?clubId=c-guitar&period=MONTH&key=2026-11'
  const before = await mockDispatch('GET', historyUrl)
  assert.ok(!before.content.some((row) => row.activity.id === activity.id && row.date === '2026-11-30' && row.method === 'QR'))
  await mockDispatch('POST', '/clubs/c-guitar/sessions/' + activity.id + '/attendance/check-ins', { code: activity.validCode })
  const after = await mockDispatch('GET', historyUrl)
  assert.ok(after.content.some((row) => row.activity.id === activity.id && row.date === '2026-11-30' && row.method === 'QR'))
  await mockDispatch('POST', '/auth/logout')
  await assert.rejects(() => mockDispatch('GET', '/me/tasks'), (e) => e.status === 401)
})
