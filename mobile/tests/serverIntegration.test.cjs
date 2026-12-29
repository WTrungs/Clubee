// Kiểm thử phần nói chuyện với server thật: cookie phiên, CSRF, tệp, và các quy tắc phải khớp với server.
process.env.EXPO_PUBLIC_USE_MOCK = 'false'
process.env.EXPO_PUBLIC_API_URL = 'http://192.168.1.10:8080/api/v1'
const { test, beforeEach, after } = require('node:test')
const assert = require('node:assert/strict')
const { loadSrc, stubPackage, resetModules } = require('./loadTs.cjs')

const COOKIE_KEY = 'clubee_session_cookies'
const storage = new Map()
let reads = 0
stubPackage('react-native', { Platform: { OS: 'android' } })
stubPackage('expo-secure-store', {
  getItemAsync: async (key) => {
    reads++
    await new Promise((resolve) => setTimeout(resolve, 5))
    return storage.get(key) ?? null
  },
  setItemAsync: async (key, value) => void storage.set(key, value),
  deleteItemAsync: async (key) => void storage.delete(key),
})

const realFetch = globalThis.fetch
/** Mở lại ứng dụng với cookie đã lưu và danh sách phản hồi server sẽ trả lần lượt. */
function startApp({ cookies, replies = [] } = {}) {
  storage.clear()
  if (cookies) storage.set(COOKIE_KEY, JSON.stringify({ cookies }))
  reads = 0
  resetModules()
  const calls = []
  globalThis.fetch = async (url, init) => {
    calls.push({ url, method: init.method, headers: init.headers, body: init.body, credentials: init.credentials })
    const reply = replies.shift() ?? { status: 200, body: {} }
    if (reply instanceof Error) throw reply
    const headers = new Headers()
    for (const cookie of reply.setCookie ?? []) headers.append('Set-Cookie', cookie)
    const text = typeof reply.body === 'string' ? reply.body : JSON.stringify(reply.body ?? {})
    return new Response(reply.status === 204 ? null : text, { status: reply.status, headers })
  }
  return { calls, ...loadSrc('api/httpClient'), ...loadSrc('api/cookieStore'), ...loadSrc('api/apiError') }
}
const savedCookies = () => JSON.parse(storage.get(COOKIE_KEY) ?? '{"cookies":{}}').cookies

beforeEach(() => storage.clear())
after(() => { globalThis.fetch = realFetch })

test('mở app: nhiều yêu cầu cùng lúc đều chờ đọc xong cookie đã lưu', async () => {
  const app = startApp({ cookies: { SESSION: 'abc' } })
  await Promise.all([app.httpClient.get('/me'), app.httpClient.get('/notifications'), app.httpClient.get('/me/tasks')])
  assert.equal(reads, 1)
  assert.deepEqual(app.calls.map((call) => call.headers.Cookie), ['SESSION=abc', 'SESSION=abc', 'SESSION=abc'])
  assert.ok(app.calls.every((call) => call.credentials === 'omit'), 'kho cookie của Android không được chen vào')
})
test('đăng nhập: giữ cookie server trả về, tắt mở lại app vẫn còn phiên', async () => {
  const app = startApp({ replies: [{ status: 200, setCookie: ['SESSION=moi; Path=/; HttpOnly', 'XSRF-TOKEN=x%2B1; Path=/'] }] })
  await app.httpClient.post('/auth/login', { email: 'a@b.vn' })
  assert.deepEqual(savedCookies(), { SESSION: 'moi', 'XSRF-TOKEN': 'x%2B1' })
  await app.httpClient.post('/me/device-tokens', {})
  assert.equal(app.calls[1].headers['X-XSRF-TOKEN'], 'x+1')
  await app.httpClient.get('/me')
  assert.equal(app.calls[2].headers['X-XSRF-TOKEN'], undefined, 'GET không cần mã CSRF')
})
test('Android gộp nhiều Set-Cookie vào một chuỗi vẫn tách đúng, kể cả khi có dấu phẩy trong Expires', async () => {
  const app = startApp()
  await app.cookieStore.captureSetCookie('SESSION=s1; Expires=Wed, 06 Jan 2027 10:00:00 GMT; Path=/, XSRF-TOKEN=x1; Path=/')
  assert.equal(app.cookieStore.cookieHeader(), 'SESSION=s1; XSRF-TOKEN=x1')
  await app.cookieStore.captureSetCookie(['SESSION=; Max-Age=0; Path=/'])
  assert.equal(app.cookieStore.cookieHeader(), 'XSRF-TOKEN=x1')
})
test('CSRF: xin mã mới rồi gửi lại đúng một lần', async () => {
  const csrf = { status: 403, body: { code: 'CSRF' } }
  const app = startApp({ cookies: { SESSION: 's', 'XSRF-TOKEN': 'cu' }, replies: [csrf, { status: 200, setCookie: ['XSRF-TOKEN=moi; Path=/'] }, { status: 200, body: { ok: true } }] })
  assert.deepEqual(await app.httpClient.post('/clubs/c1/join-requests', { a: 1 }), { ok: true })
  assert.deepEqual(app.calls.map((call) => call.method), ['POST', 'GET', 'POST'])
  assert.equal(app.calls[2].headers['X-XSRF-TOKEN'], 'moi')
  assert.equal(app.calls[2].body, app.calls[0].body)

  const stuck = startApp({ cookies: { SESSION: 's' }, replies: [csrf, { status: 200 }, csrf, csrf] })
  await assert.rejects(stuck.httpClient.post('/x', {}), (error) => error.status === 403)
  assert.equal(stuck.calls.length, 3)
})
test('403 vì thiếu quyền thì không gửi lại', async () => {
  const app = startApp({ replies: [{ status: 403, body: { code: 'FORBIDDEN' } }] })
  await assert.rejects(app.httpClient.post('/x', {}), (error) => error.status === 403)
  assert.equal(app.calls.length, 1)
})
test('401: hết phiên thì đưa về đăng nhập và giữ mã CSRF; sai mật khẩu thì không', async () => {
  const unauthorized = { status: 401, body: { code: 'UNAUTHORIZED' } }
  const app = startApp({ cookies: { SESSION: 's', 'XSRF-TOKEN': 'x' }, replies: [unauthorized, unauthorized] })
  let sentToLogin = 0
  app.registerUnauthorizedHandler(() => sentToLogin++)
  await assert.rejects(app.httpClient.get('/me/tasks'), (error) => error.status === 401)
  assert.equal(sentToLogin, 1)
  assert.deepEqual(savedCookies(), { 'XSRF-TOKEN': 'x' })
  await assert.rejects(app.httpClient.post('/auth/login', {}), (error) => error.status === 401)
  assert.equal(sentToLogin, 1)
})
test('mất mạng, hoặc Wi-Fi công cộng trả trang HTML, đều báo không kết nối được', async () => {
  const app = startApp({ replies: [new TypeError('Network request failed'), { status: 200, body: '<html>Đăng nhập Wi-Fi</html>' }] })
  await assert.rejects(app.httpClient.get('/me'), (error) => error instanceof app.ApiError && error.status === 0)
  await assert.rejects(app.httpClient.get('/me'), (error) => error instanceof app.ApiError && error.status === 0)
})
test('mở app khi server tắt hoặc lỗi thì không coi là đã đăng xuất', () => {
  const { ApiError, isServerUnreachable } = startApp()
  assert.deepEqual([0, 500, 503].map((status) => isServerUnreachable(new ApiError(status))), [true, true, true])
  // Hết phiên, tài khoản bị khóa: phải về màn đăng nhập chứ không kẹt ở màn báo mất kết nối.
  assert.deepEqual([401, 403, 404].map((status) => isServerUnreachable(new ApiError(status))), [false, false, false])
})
test('tải lại nền hỏng vì mạng thì giữ dữ liệu đang xem, mất quyền thì vẫn báo lỗi', () => {
  const { ApiError, blockingError } = startApp()
  const offline = new ApiError(0), forbidden = new ApiError(403), missing = new ApiError(404)
  assert.equal(blockingError({ data: { id: 1 }, error: offline }), null)
  assert.equal(blockingError({ data: undefined, error: offline }), offline)
  assert.equal(blockingError({ data: { id: 1 }, error: forbidden }), forbidden)
  assert.equal(blockingError({ data: { id: 1 }, error: missing }), missing)
  assert.equal(blockingError({ data: { id: 1 }, error: null }), null)
})
test('server không trả lời thì tự ngắt và báo không kết nối được, không đứng mãi ở màn chờ', async () => {
  const { httpClient, ApiError } = startApp()
  const realSetTimeout = globalThis.setTimeout
  const delays = []
  globalThis.fetch = (_url, init) => new Promise((_resolve, reject) => init.signal.addEventListener('abort', () => reject(new Error('Aborted'))))
  globalThis.setTimeout = (run, delay) => { delays.push(delay); return realSetTimeout(run, Math.min(delay, 10)) }
  try {
    await assert.rejects(httpClient.get('/me'), (error) => error instanceof ApiError && error.code === 'NETWORK_ERROR')
  } finally {
    globalThis.setTimeout = realSetTimeout
  }
  assert.ok(delays.includes(20_000))
})
test('rời màn hình làm hủy yêu cầu thì không báo nhầm là mất mạng', async () => {
  const { httpClient, ApiError } = startApp()
  globalThis.fetch = (_url, init) => new Promise((_resolve, reject) => {
    if (init.signal.aborted) reject(new Error('Aborted'))
    init.signal.addEventListener('abort', () => reject(new Error('Aborted')))
  })
  const leaving = new AbortController()
  const request = httpClient.get('/me', { signal: leaving.signal })
  leaving.abort()
  await assert.rejects(request, (error) => !(error instanceof ApiError))
})
test('bấm thông báo ngay sau khi được duyệt: hỏi lại máy chủ rồi mới quyết định', async () => {
  startApp()
  for (const id of ['expo-constants', 'expo-device', 'expo-notifications']) stubPackage(id, {})
  const { checkFreshNotificationAccess } = loadSrc('features/notification/viewModel/pushService')
  const target = { type: 'SESSION', clubId: 'c1', id: 's1' }
  const person = (memberships) => ({ id: 'u1', memberships, staffEvents: [] })
  const approved = person([{ clubId: 'c1', memberStatus: 'PROBATION' }])
  let asked = 0
  const refresh = (next) => async () => { asked++; return next }

  assert.equal((await checkFreshNotificationAccess(target, person([]), refresh(approved))).allowed, true)
  assert.equal((await checkFreshNotificationAccess(target, person([{ clubId: 'c1', memberStatus: 'PENDING' }]), refresh(approved))).switchClubId, 'c1')
  assert.equal(asked, 2)
  assert.equal((await checkFreshNotificationAccess(target, person([]), refresh(person([])))).allowed, false)
  asked = 0
  assert.equal((await checkFreshNotificationAccess(target, approved, refresh(person([])))).allowed, true)
  assert.equal(asked, 0)
})
test('ảnh: ghép địa chỉ server, chỉ gửi cookie cho đúng server của mình', async () => {
  const app = startApp({ cookies: { SESSION: 's' } })
  await app.httpClient.get('/me')
  const { assetSource, resolveAssetUrl } = loadSrc('api/assetUrl')
  assert.equal(resolveAssetUrl('/api/v1/files/1'), 'http://192.168.1.10:8080/api/v1/files/1')
  assert.deepEqual(assetSource('/api/v1/files/1'), { uri: 'http://192.168.1.10:8080/api/v1/files/1', headers: { Cookie: 'SESSION=s' } })
  for (const uri of ['https://noi-khac.vn/a.png', '//noi-khac.vn/a.png', 'http://192.168.1.10:80801/a.png', 'file:///a.png']) assert.deepEqual(assetSource(uri), { uri })
})
test('đơn ứng tuyển: server chưa có API thì coi như chưa có đơn, lỗi khác vẫn báo', async () => {
  startApp({ replies: [{ status: 404, body: { code: 'NOT_FOUND' } }, { status: 500 }, { status: 200, body: [{ id: 'don-1' }] }] })
  const { recruitmentRepository } = loadSrc('features/recruitment/model/recruitmentRepository')
  assert.deepEqual(await recruitmentRepository.myApplications(), [])
  await assert.rejects(recruitmentRepository.myApplications(), (error) => error.status === 500)
  assert.deepEqual(await recruitmentRepository.myApplications(), [{ id: 'don-1' }])
})
test('lấy mã từ liên kết trong email, liên kết mời hoặc mã dán thẳng', () => {
  const { extractToken } = loadSrc('shared/lib/extractToken')
  assert.equal(extractToken(' https://clubee.vn/verify-email?token=a%2Bb&x=1#y '), 'a+b')
  assert.equal(extractToken('http://localhost:5173/invite/MA-MOI?utm=1'), 'MA-MOI')
  assert.equal(extractToken('MA-MOI\n'), 'MA-MOI')
  assert.equal(extractToken('https://clubee.vn/x?token=%E0%A4%A'), '%E0%A4%A', 'mã hỏng không làm sập màn hình')
})
test('lời mời: đúng trạng thái, kể cả đã dùng, đã thu hồi và người từng rời CLB', () => {
  const { invitationState, rejectionNote } = loadSrc('features/member/viewModel/joinState')
  const preview = (status, membership = null, allowedActions = []) => ({ status, myMembership: membership, allowedActions })
  assert.equal(invitationState(preview('ACTIVE', null, ['REQUEST_TO_JOIN'])), 'JOIN')
  assert.equal(invitationState(preview('ACTIVE', { status: 'LEFT' }, ['REQUEST_TO_JOIN'])), 'JOIN')
  assert.equal(invitationState(preview('USED')), 'USED')
  assert.equal(invitationState(preview('REVOKED')), 'REVOKED')
  assert.equal(invitationState(preview('EXPIRED')), 'EXPIRED')
  assert.equal(invitationState(preview('USED', { status: 'PENDING' })), 'PENDING')
  assert.equal(invitationState(preview('USED', { status: 'ACTIVE' })), 'MEMBER')
  assert.match(rejectionNote({ exitKind: 'REJECTED', rejectionReason: 'Đủ người' }), /Đủ người/)
  assert.equal(rejectionNote({ exitKind: 'LEFT', rejectionReason: null }), null)
})
test('mật khẩu tối đa 72 byte UTF-8, không phải 72 ký tự', () => {
  const { newPasswordSchema } = loadSrc('features/account/viewModel/accountSchemas')
  const ok = (value) => newPasswordSchema.safeParse(value).success
  assert.equal(ok('a'.repeat(72)), true)
  assert.equal(ok('a'.repeat(73)), false)
  assert.equal(ok('ế'.repeat(24)), true)
  assert.equal(ok('ế'.repeat(25)), false)
  assert.equal(ok('1234567'), false)
})
test('hồ sơ: chuẩn hóa số điện thoại, ngày sinh có thật, chỉ sinh viên phải có MSSV/khoa/lớp', () => {
  const { profileSchema, toUpdateProfileRequest } = loadSrc('features/account/viewModel/accountSchemas')
  const values = { fullName: 'Lê Thu Hà', phone: '0901.234 567', birthDate: '29/02/2004', studentId: '', facultyId: '', className: '' }
  assert.equal(profileSchema('2026-12-28', false).safeParse(values).success, true)
  assert.equal(profileSchema('2026-12-28', true).safeParse(values).success, false)
  assert.equal(profileSchema('2026-12-28', false).safeParse({ ...values, birthDate: '29/02/2005' }).success, false)
  assert.equal(profileSchema('2026-12-28', false).safeParse({ ...values, birthDate: '28/12/2026' }).success, false)
  assert.deepEqual(toUpdateProfileRequest(values, 3, false), { fullName: 'Lê Thu Hà', phone: '0901234567', birthDate: '2004-02-29', version: 3 })
})
test('mã QR lạ có ký tự % hỏng chỉ báo không hợp lệ, không làm sập máy quét', () => {
  const { parseAttendancePayload } = loadSrc('features/qrScan/model/attendanceTypes')
  assert.equal(parseAttendancePayload('clubee://attendance?type=SESSION&club=c&id=1&code=%E0%A4%A').ok, false)
  assert.equal(parseAttendancePayload('clubee://attendance?type=SESSION&club=c&id=1&code=a%2Bb').code, 'a+b')
})
test('khoảng ngày tùy chọn: tối đa đúng 5 năm theo lịch như server', () => {
  const { parseCustomPeriod } = loadSrc('features/report/viewModel/periodFilter')
  assert.ok(parseCustomPeriod('01/01/2021', '01/01/2026'))
  assert.equal(parseCustomPeriod('01/01/2021', '02/01/2026'), null)
  assert.ok(parseCustomPeriod('29/02/2024', '28/02/2029'))
  assert.equal(parseCustomPeriod('29/02/2024', '01/03/2029'), null)
})
test('tệp: nhận đúng kiểu MIME máy Android hay báo sai', () => {
  const { normalizeMimeType, validateUploadFile } = loadSrc('shared/lib/validateUploadFile')
  assert.equal(normalizeMimeType('a.jpg', 'image/jpg'), 'image/jpeg')
  assert.equal(validateUploadFile({ name: 'ke-hoach.docx', mimeType: 'application/zip', size: 10 }).ok, true)
  assert.equal(validateUploadFile({ name: 'a.exe', mimeType: 'application/octet-stream', size: 10 }).ok, false)
  assert.equal(validateUploadFile({ name: 'a.pdf', mimeType: 'image/png', size: 10 }).ok, false)
})
test('tệp: đuôi và MIME đặt lại theo nội dung thật', () => {
  const { matchNameToContent } = loadSrc('shared/lib/fileContent')
  const jpeg = [0xff, 0xd8, 0xff, 0xe0], zip = [0x50, 0x4b, 0x03, 0x04]
  assert.deepEqual(matchNameToContent('anh.png', jpeg), { name: 'anh.jpg', mimeType: 'image/jpeg' })
  assert.deepEqual(matchNameToContent('anh.HEIC', jpeg), { name: 'anh.jpg', mimeType: 'image/jpeg' })
  assert.equal(matchNameToContent('anh.jpeg', jpeg).name, 'anh.jpeg')
  assert.match(matchNameToContent('ke-hoach.docx', zip).mimeType, /wordprocessingml/)
  assert.equal(matchNameToContent('a.zip', zip), null)
  assert.equal(matchNameToContent('a.pdf', [0x4d, 0x5a]), null)
})
test('tên tệp tải về: bỏ ký tự cấm và đường dẫn, giữ tiếng Việt, không quá dài', () => {
  const { safeFileName } = loadSrc('shared/lib/fileContent')
  const { utf8Length } = loadSrc('shared/lib/utf8')
  assert.equal(safeFileName('Kế hoạch: đêm nhạc?.pdf'), 'Kế hoạch đêm nhạc.pdf')
  assert.equal(safeFileName('../../etc/hosts.pdf'), 'hosts.pdf')
  assert.equal(safeFileName('???.pdf'), 'tep-dinh-kem.pdf')
  const long = safeFileName(`${'ế'.repeat(200)}.pdf`)
  assert.ok(utf8Length(long) <= 200 && long.endsWith('.pdf'))
})
