import { http, HttpResponse } from 'msw'
import type { AccountType } from '@/features/account/model/accountTypes'
import type { AccountStatus, AccountTransitionRequest, AdminAccount, AdminAccountAction, AdminAccountDetail, AdminClub, AdminMetrics } from '@/features/account/model/adminTypes'
import type { ClubStatus } from '@/features/club/model/clubTypes'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { db, type DbUser } from '../db'
import { audit } from '../mockAudit'
import { API, currentUser, networkDelay, paginate, problem, writer, type Guarded } from '../mockHttp'
import { memberCountOf, personRef, ROSTER_STATUSES, studentInfoOf } from '../mockMembers'
import { issueResetLink } from '../mockPasswordResets'
import { nowIso } from '../mockTime'

const accountLabel = (user: Pick<DbUser, 'fullName'>) => `Tài khoản của ${user.fullName}`
const ACCOUNT_STATUSES: AccountStatus[] = ['PENDING_VERIFICATION', 'ACTIVE', 'LOCKED']
const ACCOUNT_TYPES: AccountType[] = ['USER', 'ADMIN']
const CLUB_STATUSES: ClubStatus[] = ['ACTIVE', 'SUSPENDED', 'DISSOLVED']
const normalize = (value: string) => value.normalize('NFD').replace(/\p{Diacritic}/gu, '').replace(/đ/g, 'd').replace(/Đ/g, 'D').toLowerCase()

const DAY_MS = 24 * 60 * 60 * 1000

/** SRS 3.4: route Admin chỉ dành cho tài khoản Admin. */
function requireAdmin(user: Guarded<DbUser>): Guarded<DbUser> {
  if (!user.ok) return user
  if (user.value.accountType !== 'ADMIN') return { ok: false, response: problem(403, 'Chỉ quản trị hệ thống được dùng chức năng này.', 'ADMIN_ONLY') }
  return user
}

const clubCountOf = (userId: string) => new Set(db.memberships.filter((membership) => membership.userId === userId && ROSTER_STATUSES.includes(membership.status)).map((membership) => membership.clubId)).size

function accountActions(target: DbUser, adminId: string): AdminAccountAction[] {
  const actions: AdminAccountAction[] = []
  if (target.status === 'ACTIVE' && target.accountType === 'USER' && target.id !== adminId) actions.push('LOCK')
  if (target.status === 'LOCKED') actions.push('UNLOCK')
  if (target.status === 'ACTIVE') actions.push('SEND_PASSWORD_RESET')
  return actions
}

function toAdminAccount(target: DbUser, adminId: string): AdminAccount {
  return {
    id: target.id,
    fullName: target.fullName,
    email: target.email,
    status: target.status,
    accountType: target.accountType,
    createdAt: target.createdAt,
    lastLoginAt: target.lastLoginAt,
    clubCount: clubCountOf(target.id),
    lockReason: target.lockReason,
    lockedAt: target.lockedAt,
    allowedActions: accountActions(target, adminId),
    version: target.version,
  }
}

function toAdminAccountDetail(target: DbUser, adminId: string): AdminAccountDetail {
  const memberships = db.memberships
    .filter((membership) => membership.userId === target.id && membership.status !== 'PENDING')
    .toSorted((a, b) => (b.joinedOn ?? b.requestedAt).localeCompare(a.joinedOn ?? a.requestedAt))
    .map((membership) => ({
      clubId: membership.clubId,
      clubName: db.clubs.find((club) => club.id === membership.clubId)?.name ?? 'CLB',
      status: membership.status,
      joinedOn: membership.joinedOn,
      leftOn: membership.leftOn,
    }))
  const lockHistory = db.auditLogs
    .filter((log) => log.objectType === 'ACCOUNT' && log.objectId === target.id && (log.action === 'LOCK_ACCOUNT' || log.action === 'UNLOCK_ACCOUNT'))
    .toSorted((a, b) => b.at.localeCompare(a.at))
    .map((log) => ({ action: log.action === 'LOCK_ACCOUNT' ? ('LOCK' as const) : ('UNLOCK' as const), at: log.at, by: personRef(log.actorId), reason: log.reason }))
  return {
    ...toAdminAccount(target, adminId),
    pendingEmail: target.pendingEmail,
    phone: target.phone,
    birthDate: target.birthDate,
    avatarUrl: target.avatarUrl,
    studentInfo: studentInfoOf(target.id),
    memberships,
    lockHistory,
  }
}

const snapshot = (target: DbUser) => ({ status: target.status, lockReason: target.lockReason })

/** NFR-SEC-06: Admin không là thành viên CLB nào nên mọi route CLB đều từ chối; tài khoản thường đi tiếp tới handler thật. */
function blockAdmin() {
  const user = currentUser()
  if (user.ok && user.value.accountType === 'ADMIN') {
    return problem(403, 'Tài khoản quản trị hệ thống không dùng các chức năng của CLB.', 'ADMIN_ACCOUNT')
  }
  return undefined
}

/** Đặt trước mọi handler khác để chặn Admin ở route CLB và lời mời. */
export const adminGuardHandlers = [
  http.all(`${API}/clubs`, blockAdmin),
  http.all(`${API}/clubs/*`, blockAdmin),
  http.all(`${API}/invitations/*`, blockAdmin),
]

export const adminHandlers = [
  http.get(`${API}/admin/metrics`, async () => {
    await networkDelay()
    const user = requireAdmin(currentUser())
    if (!user.ok) return user.response
    const users = db.users.filter((candidate) => candidate.accountType === 'USER')
    const count = (status: AccountStatus) => users.filter((candidate) => candidate.status === status).length
    const since = Date.now() - 30 * DAY_MS
    const metrics: AdminMetrics = {
      clubCount: db.clubs.length,
      accounts: { ACTIVE: count('ACTIVE'), LOCKED: count('LOCKED'), PENDING_VERIFICATION: count('PENDING_VERIFICATION') },
      activeLast30Days: users.filter((candidate) => candidate.lastLoginAt !== null && Date.parse(candidate.lastLoginAt) >= since).length,
      systemErrorsLast24h: 0,
      generatedAt: nowIso(),
    }
    return HttpResponse.json(metrics)
  }),

  http.get(`${API}/admin/accounts`, async ({ request }) => {
    await networkDelay()
    const user = requireAdmin(currentUser())
    if (!user.ok) return user.response
    const url = new URL(request.url)
    const keyword = normalize((url.searchParams.get('q') ?? '').trim())
    const status = url.searchParams.get('status')
    const type = url.searchParams.get('type')
    if (status && !ACCOUNT_STATUSES.includes(status as AccountStatus)) return problem(400, 'Trạng thái lọc không hợp lệ.', 'VALIDATION', [{ field: 'status', message: 'Trạng thái lọc không hợp lệ.' }])
    if (type && !ACCOUNT_TYPES.includes(type as AccountType)) return problem(400, 'Loại tài khoản không hợp lệ.', 'VALIDATION', [{ field: 'type', message: 'Loại tài khoản không hợp lệ.' }])
    const rows = db.users
      .filter((candidate) => !keyword || normalize(candidate.fullName).includes(keyword) || candidate.email.toLowerCase().includes(keyword))
      .filter((candidate) => !status || candidate.status === status)
      .filter((candidate) => !type || candidate.accountType === type)
      .toSorted((a, b) => b.createdAt.localeCompare(a.createdAt) || a.email.localeCompare(b.email))
    const page = paginate(rows, url, 20)
    return HttpResponse.json({ ...page, content: page.content.map((target) => toAdminAccount(target, user.value.id)) })
  }),

  http.get(`${API}/admin/accounts/:userId`, async ({ params }) => {
    await networkDelay()
    const user = requireAdmin(currentUser())
    if (!user.ok) return user.response
    const target = db.users.find((candidate) => candidate.id === String(params.userId))
    if (!target) return problem(404, 'Không tìm thấy tài khoản.', 'ACCOUNT_NOT_FOUND')
    audit({ actorId: user.value.id, clubId: null, action: 'VIEW_ACCOUNT', objectType: 'ACCOUNT', objectId: target.id, objectLabel: accountLabel(target), before: null, after: null, reason: null })
    return HttpResponse.json(toAdminAccountDetail(target, user.value.id))
  }),

  http.get(`${API}/admin/clubs`, async ({ request }) => {
    await networkDelay()
    const user = requireAdmin(currentUser())
    if (!user.ok) return user.response
    const url = new URL(request.url)
    const keyword = normalize((url.searchParams.get('q') ?? '').trim())
    const status = url.searchParams.get('status')
    if (status && !CLUB_STATUSES.includes(status as ClubStatus)) return problem(400, 'Trạng thái lọc không hợp lệ.', 'VALIDATION', [{ field: 'status', message: 'Trạng thái lọc không hợp lệ.' }])
    const rows: AdminClub[] = db.clubs
      .filter((club) => !keyword || normalize(club.name).includes(keyword) || normalize(club.shortName).includes(keyword))
      .filter((club) => !status || club.status === status)
      .toSorted((a, b) => a.name.localeCompare(b.name, 'vi'))
      .map((club) => ({ id: club.id, name: club.name, shortName: club.shortName, field: club.field, status: club.status, logoUrl: club.logoUrl, foundedOn: club.foundedOn, memberCount: memberCountOf(club.id) }))
    return HttpResponse.json(paginate(rows, url, 20))
  }),

  http.post(`${API}/admin/accounts/:userId/transitions`, async ({ request, params }) => {
    await networkDelay()
    const user = requireAdmin(writer(request))
    if (!user.ok) return user.response
    const target = db.users.find((candidate) => candidate.id === String(params.userId))
    if (!target) return problem(404, 'Không tìm thấy tài khoản.', 'ACCOUNT_NOT_FOUND')
    const body = (await request.json()) as Partial<AccountTransitionRequest>
    if (body.action !== 'LOCK' && body.action !== 'UNLOCK') {
      return problem(400, 'Thao tác không hợp lệ.', 'VALIDATION', [{ field: 'action', message: 'Chọn khóa hoặc mở khóa.' }])
    }
    if (body.version !== target.version) return problem(409, 'Tài khoản vừa được thay đổi. Tìm lại để xem trạng thái mới nhất.', 'VERSION_CONFLICT')
    if (body.action === 'LOCK') {
      if (target.id === user.value.id) return problem(422, 'Không tự khóa tài khoản của mình.', 'SELF_LOCK')
      if (target.accountType === 'ADMIN') return problem(422, 'Không khóa tài khoản quản trị hệ thống khác ở đây.', 'ADMIN_TARGET')
      if (target.status === 'PENDING_VERIFICATION') return problem(422, 'Tài khoản chưa xác thực email nên chưa dùng được, không cần khóa.', 'INVALID_TRANSITION')
      if (target.status === 'LOCKED') return problem(422, 'Tài khoản đã bị khóa.', 'INVALID_TRANSITION')
    } else if (target.status !== 'LOCKED') {
      return problem(422, 'Tài khoản không ở trạng thái Bị khóa.', 'INVALID_TRANSITION')
    }
    const reason = typeof body.reason === 'string' ? body.reason.trim() : ''
    if (reason.length < REASON_MIN || reason.length > REASON_MAX) {
      return problem(400, 'Vui lòng nhập lý do.', 'VALIDATION', [{ field: 'reason', message: `Nhập từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }])
    }
    const before = snapshot(target)
    const now = nowIso()
    if (body.action === 'LOCK') Object.assign(target, { status: 'LOCKED', lockReason: reason, lockedAt: now, lockedBy: user.value.id })
    else Object.assign(target, { status: 'ACTIVE', lockReason: null, lockedAt: null, lockedBy: null })
    target.version += 1
    audit({ actorId: user.value.id, clubId: null, action: body.action === 'LOCK' ? 'LOCK_ACCOUNT' : 'UNLOCK_ACCOUNT', objectType: 'ACCOUNT', objectId: target.id, objectLabel: accountLabel(target), before, after: snapshot(target), reason })
    return HttpResponse.json(toAdminAccount(target, user.value.id))
  }),

  http.post(`${API}/admin/accounts/:userId/password-reset-links`, async ({ request, params }) => {
    await networkDelay()
    const user = requireAdmin(writer(request))
    if (!user.ok) return user.response
    const target = db.users.find((candidate) => candidate.id === String(params.userId))
    if (!target) return problem(404, 'Không tìm thấy tài khoản.', 'ACCOUNT_NOT_FOUND')
    if (target.status === 'LOCKED') return problem(422, 'Tài khoản đang bị khóa. Mở khóa trước khi gửi liên kết đặt mật khẩu.', 'ACCOUNT_LOCKED')
    if (target.status === 'PENDING_VERIFICATION') return problem(422, 'Tài khoản chưa xác thực email nên chưa đặt lại mật khẩu được.', 'INVALID_TRANSITION')
    // Cùng loại liên kết với Quên mật khẩu (FR-ACC-03); thư thật do máy chủ gửi (IF-03).
    issueResetLink(target)
    audit({ actorId: user.value.id, clubId: null, action: 'SEND_PASSWORD_RESET', objectType: 'ACCOUNT', objectId: target.id, objectLabel: accountLabel(target), before: null, after: null, reason: null })
    return new HttpResponse(null, { status: 202 })
  }),
]
