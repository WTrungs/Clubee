import { ApiError, type FieldError } from '@/api/apiError'
import type { Page } from '@/api/pagination'
import type {
  ChangePasswordRequest,
  CompletePasswordResetRequest,
  EmailChangeRequest,
  LoginRequest,
  Profile,
  RegisterRequest,
  UpdateProfileRequest,
} from '@/features/account/model/accountTypes'
import type { StudentInfo } from '@/features/account/model/schoolTypes'
import type { ClubDirectoryEntry, MyClubMembership } from '@/features/club/model/clubTypes'
import type { CreateJoinRequest, InvitationPreview, MyMembership, MyMembershipAction, MyMembershipTransitionRequest } from '@/features/member/model/memberTypes'
import type {
  DeviceTokenRequest,
  NotificationCategory,
  NotificationSummary,
  UpdateNotificationPreferencesRequest,
} from '@/features/notification/model/notificationTypes'
import type { AttendanceCheckIn, AttendanceCheckInRequest } from '@/features/qrScan/model/attendanceTypes'
import type { AdmissionResponseRequest } from '@/features/recruitment/model/recruitmentTypes'
import { nowIso, vnDayAt } from '@/shared/format/formatDate'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { matchesKeyword } from '@/shared/lib/searchText'
import {
  ALL_NOTIFICATION_CATEGORIES,
  buildCurrentUser,
  FACULTIES,
  latestMembershipOf,
  mockDb,
  toClubPublicInfo,
  type MockMembership,
  type MockUser,
} from './mockDb'
import { dispatchMemberFeatureMock } from './memberFeaturesMock'

function delay(ms = 180): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

function problem(status: number, detail: string, code: string, errors?: FieldError[]): never {
  throw new ApiError(status, { status, title: detail, detail, code, errors })
}

function requireUser(): MockUser {
  const user = mockDb.users.find((u) => u.id === mockDb.currentUserId)
  if (!user) problem(401, 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.', 'UNAUTHORIZED')
  return user
}

function parseUrl(fullPath: string): { path: string; query: URLSearchParams } {
  const qIndex = fullPath.indexOf('?')
  if (qIndex === -1) return { path: fullPath, query: new URLSearchParams() }
  return { path: fullPath.slice(0, qIndex), query: new URLSearchParams(fullPath.slice(qIndex + 1)) }
}

function paginate<T>(items: T[], query: URLSearchParams, defaultSize = 20): Page<T> {
  const page = Math.max(0, Number(query.get('page') ?? 0) || 0)
  const size = Math.min(50, Math.max(1, Number(query.get('size') ?? defaultSize) || defaultSize))
  const start = page * size
  const totalElements = items.length
  const totalPages = Math.max(1, Math.ceil(totalElements / size))
  return { content: items.slice(start, start + size), page, size, totalElements, totalPages }
}

function nextId(prefix: string): string {
  mockDb.nextId += 1
  return `${prefix}-${mockDb.nextId}`
}

const canJoin = (membership: MyClubMembership | null) => membership === null || membership.status === 'LEFT'

function readStudentInfo(req: { studentId?: string; facultyId?: string; className?: string }, errors: FieldError[]): StudentInfo {
  const studentId = (req.studentId ?? '').trim()
  const className = req.className ?? ''
  const faculty = FACULTIES.find((item) => item.id === req.facultyId)
  if (!/^[A-Za-z0-9]{5,20}$/.test(studentId)) errors.push({ field: 'studentId', message: 'MSSV gồm 5–20 chữ hoặc số.' })
  if (!faculty) errors.push({ field: 'facultyId', message: 'Chọn khoa trong danh sách.' })
  else if (!faculty.classes.includes(className)) errors.push({ field: 'className', message: 'Chọn lớp thuộc khoa đã chọn.' })
  return { studentId, facultyId: faculty?.id ?? '', facultyName: faculty?.name ?? '', className }
}

function toProfile(user: MockUser): Profile {
  return {
    fullName: user.fullName,
    email: user.email,
    pendingEmail: user.pendingEmail,
    phone: user.phone,
    birthDate: user.birthDate,
    avatarUrl: user.avatarUrl,
    accountType: user.accountType,
    studentInfo: user.studentInfo,
    version: user.version,
  }
}

function toMyMembership(m: MockMembership): MyMembership {
  const allowedActions: MyMembershipAction[] = []
  if (m.status === 'ACTIVE') {
    if (m.leaveRequest?.status === 'PENDING') {
      allowedActions.push('WITHDRAW_LEAVE_REQUEST')
    } else {
      allowedActions.push('REQUEST_LEAVE')
    }
    allowedActions.push('RESIGN')
  } else if (m.status === 'PROBATION') {
    allowedActions.push('RESIGN')
  } else if (m.status === 'ON_LEAVE') {
    allowedActions.push('RETURN', 'RESIGN')
  }
  return {
    membershipId: m.id,
    status: m.status,
    department: m.departmentId && m.departmentName ? { id: m.departmentId, name: m.departmentName } : null,
    joinedOn: m.joinedOn,
    leaveRequest: m.leaveRequest,
    leaveBlockers: m.leaveBlockers,
    resignBlockers: m.resignBlockers,
    allowedActions,
    version: m.version,
  }
}

function toNotificationSummary(n: (typeof mockDb.notifications)[number]): NotificationSummary {
  return {
    id: n.id,
    kind: n.kind,
    category: n.category,
    title: n.title,
    clubId: n.clubId,
    clubName: n.clubName,
    createdAt: n.createdAt,
    readAt: n.readAt,
    target: n.target,
    pinned: n.pinned,
  }
}

/** Bộ điều phối mock in-memory cho toàn bộ API Người 1 (và khung sẵn cho Người 2). */
export async function mockDispatch<T>(method: string, fullPath: string, body?: unknown): Promise<T> {
  await delay()
  const { path, query } = parseUrl(fullPath)

  // --- AUTH & ACCOUNT (FR-ACC-01..07) ---
  if (method === 'GET' && path === '/me') {
    const user = requireUser()
    return buildCurrentUser(user) as T
  }

  if (method === 'GET' && path === '/school/faculties') return FACULTIES as T

  if (method === 'POST' && path === '/auth/login') {
    const req = (body ?? {}) as Partial<LoginRequest>
    const email = (req.email ?? '').trim().toLowerCase()
    const password = req.password ?? ''
    if (!email || !password) {
      problem(400, 'Vui lòng nhập email và mật khẩu.', 'VALIDATION')
    }
    const user = mockDb.users.find((u) => u.email.toLowerCase() === email)
    if (!user) problem(401, 'Email hoặc mật khẩu không đúng.', 'INVALID_CREDENTIALS')
    if (user.status === 'LOCKED') {
      problem(403, `Tài khoản đã bị khóa. Lý do: ${user.lockReason ?? 'Liên hệ quản trị viên.'}`, 'ACCOUNT_LOCKED')
    }
    if (user.status === 'PENDING_VERIFICATION') {
      problem(403, 'Tài khoản chưa xác thực email. Kiểm tra hộp thư để kích hoạt.', 'EMAIL_NOT_VERIFIED')
    }
    if (user.password !== null ? user.password !== password : password.length < 8) {
      problem(401, 'Email hoặc mật khẩu không đúng.', 'INVALID_CREDENTIALS')
    }
    mockDb.currentUserId = user.id
    return buildCurrentUser(user) as T
  }

  if (method === 'POST' && path === '/auth/logout') {
    mockDb.currentUserId = null
    return undefined as T
  }

  if (method === 'POST' && path === '/auth/register') {
    const req = (body ?? {}) as Partial<RegisterRequest>
    const fullName = (req.fullName ?? '').trim()
    const email = (req.email ?? '').trim().toLowerCase()
    const password = req.password ?? ''
    const errors: FieldError[] = []
    if (fullName.length < 2) errors.push({ field: 'fullName', message: 'Họ tên cần ít nhất 2 ký tự.' })
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) errors.push({ field: 'email', message: 'Email không hợp lệ.' })
    if (password.length < 8) errors.push({ field: 'password', message: 'Mật khẩu cần ít nhất 8 ký tự.' })
    const studentInfo = readStudentInfo(req, errors)
    if (errors.length > 0) problem(400, 'Thông tin đăng ký chưa hợp lệ.', 'VALIDATION', errors)
    if (mockDb.users.some((u) => u.email.toLowerCase() === email)) {
      problem(409, 'Email này đã được đăng ký.', 'EMAIL_EXISTS', [{ field: 'email', message: 'Email này đã có tài khoản.' }])
    }
    const id = nextId('u')
    mockDb.users.push({
      id,
      fullName,
      email,
      phone: null,
      birthDate: null,
      avatarUrl: null,
      pendingEmail: null,
      password,
      status: 'PENDING_VERIFICATION',
      accountType: 'USER',
      studentInfo,
      lockReason: null,
      version: 1,
    })
    mockDb.notificationPreferences[id] = {
      categories: ALL_NOTIFICATION_CATEGORIES.map((category) => ({ category, email: true, push: true })),
      updatedAt: null,
      version: 0,
    }
    return { email } as T
  }

  // Hỗ trợ kích hoạt nhanh tài khoản vừa đăng ký trong chế độ demo.
  if (method === 'POST' && path === '/auth/demo-verify-email') {
    const req = (body ?? {}) as { email?: string }
    const user = mockDb.users.find((u) => u.email.toLowerCase() === (req.email ?? '').toLowerCase())
    if (!user) problem(404, 'Không tìm thấy tài khoản.', 'NOT_FOUND')
    user.status = 'ACTIVE'
    return { verified: true } as T
  }

  if (method === 'POST' && path === '/auth/email-verification-requests') return undefined as T

  // Bản mock không gửi thư nên không có liên kết nào đúng, dùng nút mô phỏng thay cho việc dán liên kết.
  if (method === 'POST' && /^\/auth\/email-verifications\/[^/]+\/completion$/.test(path)) {
    problem(404, 'Liên kết xác thực không tồn tại.', 'VERIFICATION_LINK_NOT_FOUND')
  }

  if (method === 'POST' && path === '/auth/password-reset-requests') {
    const req = (body ?? {}) as { email?: string }
    const email = (req.email ?? '').trim().toLowerCase()
    if (!email || !email.includes('@')) problem(400, 'Email không hợp lệ.', 'VALIDATION', [{ field: 'email', message: 'Email không hợp lệ.' }])
    const [namePart = 'user', domain = 'demo.test'] = email.split('@')
    mockDb.passwordResetTokens['demo-reset-valid'] = {
      email,
      emailHint: `${namePart.slice(0, 2)}***@${domain}`,
      status: 'VALID',
      expiresAt: vnDayAt(0, 23, 59),
    }
    return undefined as T
  }

  const resetMatch = /^\/auth\/password-resets\/([^/]+)$/.exec(path)
  if (method === 'GET' && resetMatch) {
    const token = decodeURIComponent(resetMatch[1] ?? '')
    const entry = mockDb.passwordResetTokens[token]
    if (!entry) problem(404, 'Liên kết đặt lại mật khẩu không tồn tại.', 'TOKEN_NOT_FOUND')
    return { status: entry.status, emailHint: entry.emailHint, expiresAt: entry.expiresAt } as T
  }

  const resetCompleteMatch = /^\/auth\/password-resets\/([^/]+)\/completion$/.exec(path)
  if (method === 'POST' && resetCompleteMatch) {
    const token = decodeURIComponent(resetCompleteMatch[1] ?? '')
    const entry = mockDb.passwordResetTokens[token]
    if (!entry || entry.status !== 'VALID') {
      problem(422, 'Liên kết đặt lại mật khẩu đã hết hạn hoặc đã được sử dụng.', 'TOKEN_INVALID')
    }
    const req = (body ?? {}) as Partial<CompletePasswordResetRequest>
    if (!req.newPassword || req.newPassword.length < 8) {
      problem(400, 'Mật khẩu mới cần ít nhất 8 ký tự.', 'VALIDATION', [{ field: 'newPassword', message: 'Mật khẩu cần ít nhất 8 ký tự.' }])
    }
    const user = mockDb.users.find((u) => u.email.toLowerCase() === entry.email.toLowerCase())
    if (user) user.password = req.newPassword
    entry.status = 'USED'
    return undefined as T
  }

  if (method === 'GET' && path === '/me/profile') {
    return toProfile(requireUser()) as T
  }

  if (method === 'PATCH' && path === '/me/profile') {
    const user = requireUser()
    const req = (body ?? {}) as Partial<UpdateProfileRequest>
    if (req.version !== user.version) {
      problem(409, 'Hồ sơ vừa được cập nhật ở thiết bị khác. Tải lại rồi thử lại.', 'VERSION_CONFLICT')
    }
    const fullName = (req.fullName ?? '').trim()
    const errors: FieldError[] = []
    if (fullName.length < 2 || fullName.length > 100) errors.push({ field: 'fullName', message: 'Họ tên từ 2 đến 100 ký tự.' })
    if (req.phone && !/^0\d{9}$/.test(req.phone)) errors.push({ field: 'phone', message: 'Số điện thoại gồm 10 chữ số, bắt đầu bằng 0.' })
    const studentInfo = user.accountType === 'USER' ? readStudentInfo(req, errors) : null
    if (errors.length > 0) problem(400, 'Thông tin hồ sơ chưa hợp lệ.', 'VALIDATION', errors)
    user.fullName = fullName
    user.phone = req.phone || null
    user.studentInfo = studentInfo
    user.birthDate = req.birthDate || null
    user.version += 1
    return toProfile(user) as T
  }

  if (method === 'POST' && path === '/me/avatar') {
    const user = requireUser()
    const req = (body ?? {}) as { uri?: string }
    user.avatarUrl = req.uri ?? 'mock-avatar'
    user.version += 1
    return toProfile(user) as T
  }

  if (method === 'POST' && path === '/me/email-change-requests') {
    const user = requireUser()
    const req = (body ?? {}) as Partial<EmailChangeRequest>
    const newEmail = (req.newEmail ?? '').trim().toLowerCase()
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(newEmail)) {
      problem(400, 'Email mới không hợp lệ.', 'VALIDATION', [{ field: 'newEmail', message: 'Email không hợp lệ.' }])
    }
    if (newEmail === user.email.toLowerCase()) {
      problem(400, 'Email mới trùng với email hiện tại.', 'VALIDATION', [{ field: 'newEmail', message: 'Hãy nhập một email khác.' }])
    }
    if (mockDb.users.some((u) => u.id !== user.id && u.email.toLowerCase() === newEmail)) {
      problem(409, 'Email này đã có tài khoản sử dụng.', 'EMAIL_EXISTS', [{ field: 'newEmail', message: 'Email đã tồn tại.' }])
    }
    const pw = req.currentPassword ?? ''
    if (user.password !== null ? user.password !== pw : pw.length < 8) {
      problem(400, 'Mật khẩu hiện tại không đúng.', 'INVALID_PASSWORD', [{ field: 'currentPassword', message: 'Mật khẩu hiện tại không đúng.' }])
    }
    user.pendingEmail = newEmail
    user.version += 1
    return { pendingEmail: newEmail } as T
  }

  // Thay cho việc bấm liên kết trong hộp thư, chỉ có ở mock.
  if (method === 'POST' && path === '/me/email-change-requests/demo-confirm') {
    const user = requireUser()
    const { pendingEmail } = user
    if (!pendingEmail) problem(422, 'Không có email nào đang chờ xác thực.', 'NO_PENDING_EMAIL')
    if (mockDb.users.some((u) => u.id !== user.id && u.email.toLowerCase() === pendingEmail)) {
      problem(409, 'Email này đã có tài khoản sử dụng.', 'EMAIL_EXISTS')
    }
    user.email = pendingEmail
    user.pendingEmail = null
    user.version += 1
    return toProfile(user) as T
  }

  if (method === 'POST' && path === '/me/password') {
    const user = requireUser()
    const req = (body ?? {}) as Partial<ChangePasswordRequest>
    const current = req.currentPassword ?? ''
    const next = req.newPassword ?? ''
    if (user.password !== null ? user.password !== current : current.length < 8) {
      problem(400, 'Mật khẩu hiện tại không đúng.', 'INVALID_PASSWORD', [{ field: 'currentPassword', message: 'Mật khẩu hiện tại không đúng.' }])
    }
    if (next.length < 8 || next.length > 72) {
      problem(400, 'Mật khẩu mới cần từ 8 đến 72 ký tự.', 'VALIDATION', [{ field: 'newPassword', message: 'Mật khẩu từ 8 đến 72 ký tự.' }])
    }
    if (next === current) {
      problem(400, 'Mật khẩu mới phải khác mật khẩu hiện tại.', 'VALIDATION', [{ field: 'newPassword', message: 'Mật khẩu mới phải khác mật khẩu cũ.' }])
    }
    user.password = next
    return undefined as T
  }

  // --- CLUB DIRECTORY & DETAIL (FR-MEM-02, FR-ACC-06) ---
  if (method === 'GET' && path === '/clubs') {
    const user = requireUser()
    const q = query.get('q')
    const rows: ClubDirectoryEntry[] = mockDb.clubs
      .filter((club) => club.status === 'ACTIVE' && matchesKeyword(`${club.name} ${club.shortName} ${club.field}`, q))
      .map((club) => {
        const myMembership = latestMembershipOf(user.id, club.id)
        return { ...toClubPublicInfo(club), myMembership, allowedActions: canJoin(myMembership) ? ['REQUEST_TO_JOIN'] : [] }
      })
    return paginate(rows, query, 20) as T
  }

  // --- INVITATIONS & JOIN CLUB (FR-MEM-02) ---
  const inviteMatch = /^\/invitations\/([^/]+)$/.exec(path)
  if (method === 'GET' && inviteMatch) {
    const user = requireUser()
    const token = decodeURIComponent(inviteMatch[1] ?? '')
    const invite = mockDb.invitations.find((inv) => inv.token === token)
    const club = mockDb.clubs.find((c) => c.id === invite?.clubId)
    if (!invite || !club) problem(404, 'Liên kết hoặc mã mời không tồn tại.', 'INVITATION_NOT_FOUND')
    const { clubId: _clubId, ...rest } = invite
    const myMembership = latestMembershipOf(user.id, club.id)
    const preview: InvitationPreview = {
      ...rest,
      club: toClubPublicInfo(club),
      myMembership,
      allowedActions: invite.status === 'ACTIVE' && canJoin(myMembership) ? ['REQUEST_TO_JOIN'] : [],
    }
    return preview as T
  }

  const joinMatch = /^\/clubs\/([^/]+)\/join-requests$/.exec(path)
  if (method === 'POST' && joinMatch) {
    const user = requireUser()
    const clubId = decodeURIComponent(joinMatch[1] ?? '')
    const club = mockDb.clubs.find((c) => c.id === clubId)
    if (!club) problem(404, 'Không tìm thấy CLB.', 'CLUB_NOT_FOUND')
    if (mockDb.memberships.some((m) => m.userId === user.id && m.clubId === clubId && m.status !== 'LEFT')) {
      problem(422, 'Bạn đã có tư cách đang hoạt động hoặc đang chờ duyệt ở CLB này.', 'ALREADY_MEMBER')
    }
    const req = (body ?? {}) as Partial<CreateJoinRequest>
    const intro = (req.introduction ?? '').trim()
    const errors: FieldError[] = []
    if (intro.length < REASON_MIN || intro.length > REASON_MAX) {
      errors.push({ field: 'introduction', message: `Lời giới thiệu cần từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` })
    }
    if (errors.length > 0) problem(400, 'Yêu cầu gia nhập chưa hợp lệ.', 'VALIDATION', errors)
    if (club.collectsStudentId && !user.studentInfo) {
      problem(422, 'CLB này dùng MSSV của thành viên. Cập nhật MSSV, khoa, lớp trong hồ sơ trước khi gửi yêu cầu.', 'STUDENT_INFO_MISSING')
    }

    const at = nowIso()
    const membership: MockMembership = {
      id: nextId('m'),
      userId: user.id,
      clubId,
      status: 'PENDING',
      departmentId: null,
      departmentName: null,
      positionTitles: [],
      joinedOn: null,
      studentId: club.collectsStudentId ? (user.studentInfo?.studentId ?? null) : null,
      introduction: intro,
      leaveRequest: null,
      leaveBlockers: [],
      resignBlockers: [],
      version: 1,
    }
    mockDb.memberships.push(membership)
    mockDb.notifications.unshift({
      id: nextId('n'),
      userId: user.id,
      kind: 'SYSTEM',
      category: 'MEMBERSHIP',
      title: `Đã gửi yêu cầu gia nhập ${club.name}`,
      body: 'Ban chủ nhiệm sẽ xem xét yêu cầu của bạn và gửi thông báo khi có kết quả.',
      sender: null,
      clubId,
      clubName: club.name,
      createdAt: at,
      readAt: null,
      target: { type: 'CLUB', clubId, id: null },
      pinned: false,
    })
    return { membershipId: membership.id, status: membership.status, requestedAt: at } as T
  }

  // --- MY MEMBERSHIP: LEAVE & RESIGN (FR-MEM-07) ---
  const myMemMatch = /^\/clubs\/([^/]+)\/my-membership$/.exec(path)
  if (method === 'GET' && myMemMatch) {
    const user = requireUser()
    const clubId = decodeURIComponent(myMemMatch[1] ?? '')
    const m = mockDb.memberships.find((row) => row.userId === user.id && row.clubId === clubId && row.status !== 'LEFT')
    if (!m) problem(404, 'Bạn không còn tư cách thành viên ở CLB này.', 'NOT_A_MEMBER')
    return toMyMembership(m) as T
  }

  const leaveReqMatch = /^\/clubs\/([^/]+)\/my-membership\/leave-requests$/.exec(path)
  if (method === 'POST' && leaveReqMatch) {
    const user = requireUser()
    const clubId = decodeURIComponent(leaveReqMatch[1] ?? '')
    const m = mockDb.memberships.find((row) => row.userId === user.id && row.clubId === clubId && row.status === 'ACTIVE')
    if (!m) problem(422, 'Chỉ thành viên Chính thức được xin tạm nghỉ.', 'NOT_ACTIVE_MEMBER')
    if (m.leaveBlockers.length > 0) problem(422, m.leaveBlockers[0] ?? 'Chưa thể xin tạm nghỉ.', 'LEAVE_BLOCKED')
    if (m.leaveRequest?.status === 'PENDING') problem(422, 'Bạn đã có đơn xin tạm nghỉ đang chờ duyệt.', 'ALREADY_PENDING')
    const reason = String((body as { reason?: string } | undefined)?.reason ?? '').trim()
    if (reason.length < REASON_MIN || reason.length > REASON_MAX) {
      problem(400, `Lý do cần từ ${REASON_MIN} đến ${REASON_MAX} ký tự.`, 'VALIDATION', [{ field: 'reason', message: `Lý do cần từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }])
    }
    m.leaveRequest = {
      id: nextId('lr'),
      membershipId: m.id,
      member: { id: user.id, fullName: user.fullName },
      department: m.departmentId && m.departmentName ? { id: m.departmentId, name: m.departmentName } : null,
      reason,
      status: 'PENDING',
      createdAt: nowIso(),
      decidedBy: null,
      decidedAt: null,
      decisionNote: null,
      blockers: [],
      version: 1,
    }
    m.version += 1
    return toMyMembership(m) as T
  }

  const withdrawLeaveMatch = /^\/clubs\/([^/]+)\/my-membership\/leave-requests\/([^/]+)\/withdrawal$/.exec(path)
  if (method === 'POST' && withdrawLeaveMatch) {
    const user = requireUser()
    const clubId = decodeURIComponent(withdrawLeaveMatch[1] ?? '')
    const m = mockDb.memberships.find((row) => row.userId === user.id && row.clubId === clubId && row.status !== 'LEFT')
    if (!m || !m.leaveRequest || m.leaveRequest.status !== 'PENDING') {
      problem(422, 'Không có đơn xin tạm nghỉ đang chờ để rút.', 'NO_PENDING_LEAVE')
    }
    m.leaveRequest = { ...m.leaveRequest, status: 'WITHDRAWN', version: m.leaveRequest.version + 1 }
    m.version += 1
    return toMyMembership(m) as T
  }

  const myMemTransMatch = /^\/clubs\/([^/]+)\/my-membership\/transitions$/.exec(path)
  if (method === 'POST' && myMemTransMatch) {
    const user = requireUser()
    const clubId = decodeURIComponent(myMemTransMatch[1] ?? '')
    const m = mockDb.memberships.find((row) => row.userId === user.id && row.clubId === clubId && row.status !== 'LEFT')
    if (!m) problem(404, 'Không tìm thấy tư cách thành viên.', 'NOT_A_MEMBER')
    const req = (body ?? {}) as Partial<MyMembershipTransitionRequest>
    if (req.version !== m.version) problem(409, 'Tư cách của bạn vừa thay đổi. Tải lại rồi thử lại.', 'VERSION_CONFLICT')
    if (req.action === 'RETURN') {
      if (m.status !== 'ON_LEAVE') problem(422, 'Chỉ thành viên Đang tạm nghỉ mới quay lại được.', 'INVALID_TRANSITION')
      m.status = 'ACTIVE'
      m.version += 1
      return toMyMembership(m) as T
    }
    if (req.action === 'RESIGN') {
      if (m.resignBlockers.length > 0) {
        problem(422, `Bạn còn ${m.resignBlockers.length} khoản tồn đọng cần xử lý trước khi rời CLB.`, 'RESIGN_BLOCKED')
      }
      const reason = (req.reason ?? '').trim()
      if (reason.length < REASON_MIN || reason.length > REASON_MAX) {
        problem(400, `Lý do xin rời cần từ ${REASON_MIN} đến ${REASON_MAX} ký tự.`, 'VALIDATION', [{ field: 'reason', message: `Lý do từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }])
      }
      m.status = 'LEFT'
      m.exitKind = 'RESIGNED'
      m.version += 1
      return toMyMembership(m) as T
    }
    problem(400, 'Thao tác không hợp lệ.', 'INVALID_ACTION')
  }

  // --- QR ATTENDANCE CHECK-IN (FR-ATT-06) ---
  const checkInMatch = /^\/clubs\/([^/]+)\/(sessions|events)\/([^/]+)\/attendance\/check-ins$/.exec(path)
  if (method === 'POST' && checkInMatch) {
    const user = requireUser()
    const clubId = decodeURIComponent(checkInMatch[1] ?? '')
    const kind = checkInMatch[2] === 'sessions' ? 'SESSION' : 'EVENT'
    const activityId = decodeURIComponent(checkInMatch[3] ?? '')
    const req = (body ?? {}) as Partial<AttendanceCheckInRequest>
    const club = mockDb.clubs.find((c) => c.id === clubId)
    if (!club) problem(404, 'Không tìm thấy CLB.', 'CLUB_NOT_FOUND')
    const membership = mockDb.memberships.find((m) => m.userId === user.id && m.clubId === clubId && (m.status === 'ACTIVE' || m.status === 'PROBATION'))
    if (!membership) {
      problem(403, `Bạn không phải thành viên đang hoạt động của ${club.name}.`, 'NOT_ACTIVE_MEMBER')
    }
    const activity = mockDb.attendanceActivities.find((a) => a.clubId === clubId && a.type === kind && a.id === activityId)
    if (!activity) problem(404, 'Không tìm thấy buổi sinh hoạt hoặc sự kiện.', 'ACTIVITY_NOT_FOUND')
    const code = (req.code ?? '').trim()
    if (code === activity.expiredCode) {
      problem(422, 'Mã QR đã hết hiệu lực (đổi mới mỗi 30 giây). Hãy quét lại mã mới trên màn hình.', 'QR_EXPIRED')
    }
    if (code !== activity.validCode && code !== activity.lateCode) {
      problem(422, 'Mã điểm danh không đúng hoặc buổi điểm danh đã chốt.', 'INVALID_QR_CODE')
    }
    const day = kind === 'EVENT' ? (req.day ?? activity.day) : null
    const existing = mockDb.checkIns.find((r) => r.userId === user.id && r.activityType === kind && r.activityId === activityId && r.day === day)
    if (existing) {
      const response: AttendanceCheckIn = {
        activity: { type: kind, id: activity.id, name: activity.name },
        clubName: club.name,
        day: existing.day,
        status: existing.status,
        recordedAt: existing.recordedAt,
        alreadyRecorded: true,
      }
      return response as T
    }
    const status = code === activity.lateCode ? 'LATE' : 'PRESENT'
    const recordedAt = nowIso()
    mockDb.checkIns.push({ userId: user.id, activityType: kind, activityId: activity.id, day, status, recordedAt })
    const response: AttendanceCheckIn = {
      activity: { type: kind, id: activity.id, name: activity.name },
      clubName: club.name,
      day,
      status,
      recordedAt,
      alreadyRecorded: false,
    }
    return response as T
  }

  // --- NOTIFICATIONS, PREFERENCES & FCM DEVICE TOKEN (FR-NOT-03, FR-NOT-04, FR-ACC-07) ---
  if (method === 'GET' && path === '/me/notifications') {
    const user = requireUser()
    const category = query.get('category') as NotificationCategory | null
    const unreadOnly = query.get('unread') === 'true'
    const q = query.get('q')
    const list = mockDb.notifications
      .filter((n) => n.userId === user.id)
      .filter((n) => (!category || n.category === category) && (!unreadOnly || n.readAt === null) && matchesKeyword(`${n.title} ${n.body} ${n.clubName ?? ''}`, q))
      .sort((a, b) => Number(b.pinned) - Number(a.pinned) || b.createdAt.localeCompare(a.createdAt))
      .map(toNotificationSummary)
    return paginate(list, query, 20) as T
  }

  if (method === 'GET' && path === '/me/notifications/unread-count') {
    const user = requireUser()
    const count = mockDb.notifications.filter((n) => n.userId === user.id && n.readAt === null).length
    return { count } as T
  }

  if (method === 'POST' && path === '/me/notifications/read-all') {
    const user = requireUser()
    const at = nowIso()
    for (const n of mockDb.notifications) {
      if (n.userId === user.id && n.readAt === null) n.readAt = at
    }
    return undefined as T
  }

  const notifReadMatch = /^\/me\/notifications\/([^/]+)\/read$/.exec(path)
  if (method === 'POST' && notifReadMatch) {
    const user = requireUser()
    const id = decodeURIComponent(notifReadMatch[1] ?? '')
    const n = mockDb.notifications.find((item) => item.id === id && item.userId === user.id)
    if (!n) problem(404, 'Không tìm thấy thông báo.', 'NOTIFICATION_NOT_FOUND')
    if (!n.readAt) n.readAt = nowIso()
    return toNotificationSummary(n) as T
  }

  const notifGetMatch = /^\/me\/notifications\/([^/]+)$/.exec(path)
  if (method === 'GET' && notifGetMatch) {
    const user = requireUser()
    const id = decodeURIComponent(notifGetMatch[1] ?? '')
    const n = mockDb.notifications.find((item) => item.id === id && item.userId === user.id)
    if (!n) problem(404, 'Không tìm thấy thông báo hoặc bạn không còn quyền xem.', 'NOTIFICATION_NOT_FOUND')
    const { userId: _userId, ...detail } = n
    return detail as T
  }

  if (method === 'GET' && path === '/me/notification-preferences') {
    const user = requireUser()
    const prefs = mockDb.notificationPreferences[user.id] ?? {
      categories: ALL_NOTIFICATION_CATEGORIES.map((category) => ({ category, email: true, push: true })),
      updatedAt: null,
      version: 0,
    }
    mockDb.notificationPreferences[user.id] = prefs
    return prefs as T
  }

  if (method === 'PUT' && path === '/me/notification-preferences') {
    const user = requireUser()
    const req = (body ?? {}) as Partial<UpdateNotificationPreferencesRequest>
    const current = mockDb.notificationPreferences[user.id] ?? {
      categories: ALL_NOTIFICATION_CATEGORIES.map((category) => ({ category, email: true, push: true })),
      updatedAt: null,
      version: 0,
    }
    if (req.version !== current.version) {
      problem(409, 'Tùy chọn thông báo vừa được cập nhật ở nơi khác. Tải lại để xem bản mới nhất.', 'VERSION_CONFLICT')
    }
    if (!Array.isArray(req.categories) || req.categories.length !== ALL_NOTIFICATION_CATEGORIES.length ||
        !ALL_NOTIFICATION_CATEGORIES.every((category) => req.categories?.filter((item) => item?.category === category).length === 1) ||
        !req.categories.every((item) => typeof item.email === 'boolean' && typeof item.push === 'boolean')) {
      problem(400, 'Cần đủ mỗi loại thông báo một lần, kèm bật hoặc tắt email và push.', 'VALIDATION')
    }
    const updated = {
      categories: req.categories ?? current.categories,
      updatedAt: nowIso(),
      version: current.version + 1,
    }
    mockDb.notificationPreferences[user.id] = updated
    return updated as T
  }

  if (method === 'POST' && path === '/me/device-tokens') {
    const user = requireUser()
    const req = (body ?? {}) as Partial<DeviceTokenRequest>
    if (req.token) {
      const exists = mockDb.deviceTokens.find((t) => t.userId === user.id && t.token === req.token)
      if (!exists) mockDb.deviceTokens.push({ userId: user.id, token: req.token, platform: 'ANDROID', registeredAt: nowIso() })
    }
    return { registered: true } as T
  }

  // --- RECRUITMENT: MY APPLICATIONS & RESPOND ADMISSION (FR-REC-08) ---
  if (method === 'GET' && path === '/me/applications') {
    const user = requireUser()
    return mockDb.applications.filter((a) => a.userId === user.id).map(({ userId: _u, ...app }) => app) as T
  }

  const appRespondMatch = /^\/me\/applications\/([^/]+)\/response$/.exec(path)
  if (method === 'POST' && appRespondMatch) {
    const user = requireUser()
    const appId = decodeURIComponent(appRespondMatch[1] ?? '')
    const app = mockDb.applications.find((a) => a.id === appId && a.userId === user.id)
    if (!app) problem(404, 'Không tìm thấy đơn ứng tuyển.', 'APPLICATION_NOT_FOUND')
    const req = (body ?? {}) as Partial<AdmissionResponseRequest>
    if (req.version !== app.version) problem(409, 'Đơn ứng tuyển vừa thay đổi. Tải lại rồi thử lại.', 'VERSION_CONFLICT')
    if (app.status !== 'ADMITTED') problem(422, 'Đơn không ở trạng thái Trúng tuyển để xác nhận.', 'NOT_ADMITTED')
    if (req.decision === 'ACCEPT') {
      app.status = 'ACCEPTED'
      app.allowedActions = []
      app.version += 1
      const club = mockDb.clubs.find((c) => c.id === app.recruitment.clubId)
      const current = mockDb.memberships.find((m) => m.userId === user.id && m.clubId === app.recruitment.clubId && m.status !== 'LEFT')
      // Đã gửi yêu cầu gia nhập trước đó thì nâng chính bản ghi chờ duyệt, không để lại hai tư cách ở một CLB.
      if (club && (!current || current.status === 'PENDING')) {
        const admitted = {
          status: 'PROBATION' as const,
          departmentId: app.outcome?.departmentId ?? null,
          departmentName: app.outcome?.departmentName ?? null,
          joinedOn: nowIso().slice(0, 10),
          studentId: app.studentId ?? current?.studentId ?? null,
        }
        if (current) {
          Object.assign(current, admitted, { version: current.version + 1 })
        } else {
          mockDb.memberships.push({
            id: nextId('m'),
            userId: user.id,
            clubId: club.id,
            ...admitted,
            positionTitles: [],
            introduction: null,
            leaveRequest: null,
            leaveBlockers: [],
            resignBlockers: [],
            version: 1,
          })
        }
        club.memberCount += 1
      }
    } else if (req.decision === 'DECLINE') {
      app.status = 'DECLINED'
      app.allowedActions = []
      app.version += 1
    } else {
      problem(400, 'Quyết định không hợp lệ.', 'VALIDATION')
    }
    const { userId: _u, ...result } = app
    return result as T
  }

  const memberResult = dispatchMemberFeatureMock(method, path, query, body, requireUser())
  if (memberResult !== undefined) return memberResult as T
  problem(404, `Mock chưa hỗ trợ endpoint: ${method} ${path}`, 'MOCK_NOT_IMPLEMENTED')
}
