import { ApiError } from '@/api/apiError'
import type { FileRef, PickedFile } from '@/api/commonTypes'
import type { Page } from '@/api/pagination'
import type { EventDetail } from '@/features/event/model/eventTypes'
import type { MyDuesItem } from '@/features/finance/model/duesRepository'
import type { ContributionRecord, ContributionSource, ContributionSummary } from '@/features/contribution/model/contributionRepository'
import type { AttendanceRow, ClubHistory, PeriodOption, ReportPeriods } from '@/features/report/model/reportTypes'
import type { CalendarItem, Registration, SessionDetail } from '@/features/schedule/model/scheduleTypes'
import type { TaskComment, TaskDetail } from '@/features/task/model/taskTypes'
import { nowIso, toVnDateKey, toVnIso, vnDayAt } from '@/shared/format/formatDate'
import { matchesKeyword } from '@/shared/lib/searchText'
import { validateUploadFile } from '@/shared/lib/validateUploadFile'
import { mockDb, type MockUser } from './mockDb'

type Activity = { type: 'SESSION'; detail: SessionDetail } | { type: 'EVENT'; detail: EventDetail }
interface StoredRegistration extends Registration { activityId: string; type: 'SESSION' | 'EVENT'; userId: string }
type StoredTask = TaskDetail & { files: Array<FileRef & { uploaderId: string }>; comments: TaskComment[]; completedAt: string | null }
type StoredAttendance = AttendanceRow & { clubId: string; userId: string }
const fail = (status: number, code: string, detail: string): never => { throw new ApiError(status, { code, detail }) }
const person = (id: string) => ({ id, fullName: mockDb.users.find((u) => u.id === id)?.fullName ?? 'Thành viên' })
const activeMember = (userId: string, clubId: string) => mockDb.memberships.some((m) => m.userId === userId && m.clubId === clubId && (m.status === 'ACTIVE' || m.status === 'PROBATION'))
const currentMember = (userId: string, clubId: string) => mockDb.memberships.some((m) => m.userId === userId && m.clubId === clubId && ['ACTIVE', 'PROBATION', 'ON_LEAVE'].includes(m.status))
const staffFor = (userId: string, eventId: string) => mockDb.staffEvents.some((e) => e.userId === userId && e.eventId === eventId)
const clubName = (id: string) => mockDb.clubs.find((c) => c.id === id)?.name ?? id
const clone = <T,>(value: T): T => JSON.parse(JSON.stringify(value)) as T
let sequence = 500
const nextId = (prefix: string) => `${prefix}-${++sequence}`
const future = (date: string) => Date.parse(date) > Date.now()
function page<T>(rows: T[], query: URLSearchParams, defaultSize = 10): Page<T> {
  const index = Math.max(0, Math.floor(Number(query.get('page')) || 0))
  const size = Math.min(50, Math.max(1, Math.floor(Number(query.get('size')) || defaultSize)))
  return { content: rows.slice(index * size, (index + 1) * size), page: index, size, totalElements: rows.length, totalPages: Math.ceil(rows.length / size) }
}
function reason(value: unknown) {
  if (typeof value !== 'string' || value.trim().length < 5 || value.trim().length > 500) fail(400, 'VALIDATION', 'Lý do cần từ 5 đến 500 ký tự.')
  return (value as string).trim()
}
function notify(userId: string, clubId: string, category: 'TASK' | 'EVENT' | 'SESSION', title: string, id: string, type: 'TASK' | 'EVENT' | 'SESSION') {
  mockDb.notifications.unshift({ id: nextId('n'), userId, clubId, clubName: clubName(clubId), kind: 'SYSTEM', category, title, body: title, createdAt: nowIso(), readAt: null, sender: null, target: { type, clubId, id }, pinned: false })
}

interface ClubFinance {
  /** Mức đóng của một đợt quỹ. */
  fee: number
  /** Phần đã nộp của đợt tháng này và đợt học kỳ. */
  paidRatio: readonly [number, number]
  pointCount: number
  pointValue: number
}
/** Mỗi CLB có mức quỹ và nhịp hoạt động riêng, để đổi CLB làm việc thì quỹ và điểm cũng đổi theo. */
const DEFAULT_CLUB_FINANCE: ClubFinance = { fee: 100000, paidRatio: [0.5, 1], pointCount: 18, pointValue: 5 }
const CLUB_FINANCE: Record<string, ClubFinance> = {
  'c-guitar': DEFAULT_CLUB_FINANCE,
  'c-english': { fee: 60000, paidRatio: [1, 0.5], pointCount: 12, pointValue: 4 },
  'c-volunteer': { fee: 40000, paidRatio: [0, 1], pointCount: 9, pointValue: 6 },
  'c-photo': { fee: 80000, paidRatio: [1, 1], pointCount: 15, pointValue: 3 },
}
function createState() {
  const now = Date.now()
  const activities: Activity[] = []
  for (const clubId of ['c-guitar', 'c-english']) {
    const guitar = clubId === 'c-guitar'
    for (let i = 0; i < 3; i++) {
      activities.push({ type: 'SESSION', detail: {
        id: guitar ? `ses-${i + 1}` : `ses-english-${i + 1}`, clubId,
        title: (guitar ? ['Sinh hoạt Tuần 12 — Đệm hát Acoustic', 'Workshop luyện nhịp & hòa âm', 'Tập dượt Đêm nhạc Mùa Thu'] : ['English Speaking — Travel Stories', 'Debate Club — Technology', 'English Movie Night'])[i]!,
        description: 'Cùng luyện tập và trao đổi với các thành viên. Vui lòng đến đúng giờ; nếu bận hãy gửi đơn xin phép trước giờ bắt đầu.',
        startAt: i === 0 && guitar ? toVnIso(Date.now() - 600000) : vnDayAt(i + 2, 18), endAt: i === 0 && guitar ? toVnIso(Date.now() + 3600000) : vnDayAt(i + 2, 20), location: guitar ? 'Phòng B204' : 'Sảnh C',
        capacity: i === 1 ? 1 : null, registrationDeadline: i === 0 && guitar ? null : vnDayAt(i + 1, 23, 59), cancelled: false, attendanceClosed: false,
        seats: null, myRegistration: null, myAbsenceRequest: null, allowedActions: [], version: 1,
      } })
    }
    for (let i = 0; i < 5; i++) {
      activities.push({ type: 'EVENT', detail: {
        id: guitar ? ['evt-autumn', 'evt-workshop', 'evt-moved', 'evt-soon', 'evt-open'][i]! : `evt-english-${i}`, clubId,
        name: (guitar ? ['Đêm nhạc Mùa Thu 2026', 'Workshop Acoustic cuối tuần', 'Giao lưu các CLB âm nhạc', 'Mini show tối nay', 'Ngày hội Guitar mở rộng'] : ['English Culture Fair', 'Public Speaking Workshop', 'International Exchange', 'English Quiz Night', 'English Open Day'])[i]!,
        description: 'Hoạt động giao lưu của CLB. Đăng ký nhận chỗ hoặc vào danh sách chờ khi hết chỗ. Ban tổ chức sẽ thông báo khi lịch thay đổi.',
        startAt: i === 0 && guitar ? toVnIso(Date.now() - 600000) : i === 3 ? toVnIso(now + 6 * 3600000) : vnDayAt(6 + i * 2, 20), endAt: i === 0 && guitar ? toVnIso(Date.now() + 7200000) : i === 3 ? toVnIso(now + 8 * 3600000) : vnDayAt(6 + i * 2, 22),
        status: i === 0 && guitar ? 'ONGOING' : 'REGISTRATION_OPEN', format: 'OFFLINE', location: guitar ? 'Hội trường A' : 'Hội trường C', onlineUrl: null,
        capacity: i === 1 ? 2 : 12, confirmedCount: 0, waitlistCount: 0, registrationDeadline: i === 0 && guitar ? vnDayAt(-1, 19) : i === 3 ? toVnIso(now + 5 * 3600000) : vnDayAt(5 + i * 2, 19),
        myRegistration: null, allowedActions: [], version: 1,
        lastScheduleChange: i === 2 ? { fromStartAt: vnDayAt(8, 20), toStartAt: vnDayAt(10, 20), reason: 'Hội trường đổi lịch sử dụng.' } : null,
      } })
    }
  }
  activities.push({ type: 'EVENT', detail: {
    id: 'evt-vol-spring', clubId: 'c-volunteer', name: 'Chiến dịch Xuân Tình Nguyện 2027', description: 'Khu vực sự kiện dành cho nhân sự BTC và cộng tác viên.',
    startAt: vnDayAt(15, 8), endAt: vnDayAt(17, 17), status: 'APPROVED', format: 'OFFLINE', location: 'Nhà văn hóa', onlineUrl: null,
    capacity: null, confirmedCount: 0, waitlistCount: 0, registrationDeadline: null, myRegistration: null, allowedActions: [], version: 1, lastScheduleChange: null,
  } })
  const registrations: StoredRegistration[] = []
  for (const userId of ['u-anh', 'u-mai', 'u-bao', 'u-ha']) registrations.push({ id: nextId('reg'), userId, activityId: 'evt-autumn', type: 'EVENT', status: 'CONFIRMED', waitlistPosition: null, registeredAt: vnDayAt(-2, 8), promotedAt: null, cancelDeadline: '', allowedActions: [] })
  for (const userId of ['u-anh', 'u-mai']) registrations.push({ id: nextId('reg'), userId, activityId: 'evt-workshop', type: 'EVENT', status: 'CONFIRMED', waitlistPosition: null, registeredAt: vnDayAt(-2, 8), promotedAt: null, cancelDeadline: '', allowedActions: [] })
  registrations.push({ id: nextId('reg'), userId: 'u-bao', activityId: 'ses-2', type: 'SESSION', status: 'CONFIRMED', waitlistPosition: null, registeredAt: vnDayAt(-1, 8), promotedAt: null, cancelDeadline: '', allowedActions: [] })
  registrations.push({ id: nextId('reg'), userId: 'u-ha', activityId: 'evt-moved', type: 'EVENT', status: 'RECONFIRM_PENDING', reconfirmDeadline: vnDayAt(2, 20), waitlistPosition: null, registeredAt: vnDayAt(-1, 8), promotedAt: null, cancelDeadline: '', allowedActions: [] })
  registrations.push({ id: nextId('reg'), userId: 'u-ha', activityId: 'evt-soon', type: 'EVENT', status: 'CONFIRMED', waitlistPosition: null, registeredAt: vnDayAt(-1, 8), promotedAt: null, cancelDeadline: '', allowedActions: [] })
  const tasks: StoredTask[] = []
  for (let i = 0; i < 24; i++) {
    const clubId = i % 3 === 0 ? 'c-english' : 'c-guitar'
    const status = (['ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW', 'DONE', 'CANCELLED'] as const)[i % 5]!
    const owner = person(i % 7 === 0 ? 'u-bao' : 'u-ha')
    const dueAt = vnDayAt(i % 6 - 2, 22)
    tasks.push({ id: i === 1 ? 't-201' : `member-task-${i}`, clubId, clubName: clubName(clubId),
      title: i === 1 ? 'Thiết kế poster Đêm nhạc Mùa Thu' : `${['Thiết kế poster', 'Viết nội dung truyền thông', 'Chuẩn bị slide', 'Dựng video recap', 'Chuẩn bị danh sách thiết bị', 'Chốt kế hoạch'][i % 6]} ${i + 1}`,
      description: 'Chuẩn bị sản phẩm theo nội dung đã thống nhất. Đính kèm tệp hoặc ghi chú đường dẫn khi nộp kết quả để người giao nghiệm thu.',
      scope: { type: 'CLUB', id: null, name: 'Toàn CLB', eventId: null, eventName: null },
      assigner: person('u-anh'), owner, collaborators: owner.id === 'u-ha' ? [person('u-bao')] : [person('u-ha')], dueAt,
      priority: (['LOW', 'MEDIUM', 'HIGH', 'URGENT'] as const)[i % 4]!, status, overdue: false, dueSoon: false, allowedActions: [], version: 1,
      submission: status === 'PENDING_REVIEW' || status === 'DONE' ? { note: 'Đã gửi sản phẩm để nghiệm thu.', attachments: [], submittedAt: vnDayAt(-1, 17) } : null,
      reviewComment: i === 1 ? 'Bổ sung logo CLB và thời gian tổ chức giúp mình.' : null, readOnlyReason: null, cancelReason: status === 'CANCELLED' ? 'Đã gộp vào công việc khác.' : null,
      history: [{ id: nextId('history'), at: vnDayAt(-4, 9), actor: person('u-anh'), fromStatus: null, toStatus: 'ASSIGNED', note: 'Giao việc theo kế hoạch.' }],
      overdueHistory: [], comments: [], files: [], completedAt: status === 'DONE' ? vnDayAt(-1, 18) : null,
    })
  }
  tasks.push({ ...clone(tasks[1]!), id: 'staff-task-1', clubId: 'c-volunteer', clubName: clubName('c-volunteer'), title: 'Chuẩn bị nội dung Xuân Tình Nguyện',
    scope: { type: 'SUBCOMMITTEE', id: 'sub-vol-media', name: 'Tiểu ban Truyền thông', eventId: 'evt-vol-spring', eventName: 'Chiến dịch Xuân Tình Nguyện 2027' }, status: 'ASSIGNED', dueAt: vnDayAt(7, 20), version: 1 })
  const attendance: StoredAttendance[] = []
  for (const userId of ['u-anh', 'u-mai', 'u-bao', 'u-ha']) {
    for (let i = 0; i < 28; i++) attendance.push({ id: `${userId}-att-${i}`, userId, clubId: i % 3 === 0 ? 'c-english' : 'c-guitar',
      activity: { type: i % 4 === 0 ? 'EVENT' : 'SESSION', id: `past-${i}`, title: `${i % 4 === 0 ? 'Giao lưu' : 'Sinh hoạt'} tuần ${28 - i}` },
      date: toVnDateKey(vnDayAt(-i - 1, 18)), status: (['PRESENT', 'PRESENT', 'LATE', 'EXCUSED', 'ABSENT'] as const)[i % 5]!, method: i % 2 === 0 ? 'QR' : 'MANUAL', edited: i % 9 === 0 })
  }
  const dues: Array<MyDuesItem & { userId: string }> = []
  const contributions: Array<ContributionRecord & { clubId: string }> = []
  for (const m of mockDb.memberships.filter((row) => ['ACTIVE', 'PROBATION', 'ON_LEAVE'].includes(row.status))) {
    const { fee, paidRatio, pointCount, pointValue } = CLUB_FINANCE[m.clubId] ?? DEFAULT_CLUB_FINANCE
    for (let i = 0; i < 4; i++) {
      const amountDue = i === 3 ? 0 : i === 2 ? fee / 2 : fee
      const paidAmount = i < 2 ? fee * paidRatio[i]! : 0
      dues.push({ id: `${m.id}-dues-${i}`, userId: m.userId, campaign: { id: `dues-${m.clubId}-${i}`, clubId: m.clubId, clubName: clubName(m.clubId), name: ['Quỹ sinh hoạt tháng này', 'Quỹ hoạt động học kỳ', 'Quỹ giao lưu CLB', 'Quỹ hỗ trợ sự kiện'][i]!, amount: fee, dueOn: toVnDateKey(vnDayAt(i === 0 ? -3 : i + 3, 12)), status: 'OPEN' },
        amountDue, paidAmount, remaining: amountDue - paidAmount, status: amountDue === 0 ? 'EXEMPT' : paidAmount === amountDue ? 'PAID' : paidAmount > 0 ? 'PARTIAL' : 'UNPAID', overdue: i === 0 && paidAmount < amountDue,
        exemption: i === 3 ? { kind: 'EXEMPT', reason: 'Hỗ trợ thành viên theo quyết định CLB.' } : i === 2 ? { kind: 'REDUCED', reason: 'Hỗ trợ 50% mức đóng.' } : null,
        payments: paidAmount > 0 ? [{ id: nextId('payment'), amount: paidAmount, paidOn: toVnDateKey(vnDayAt(-5, 12)), confirmedBy: person('u-mai'), confirmedAt: vnDayAt(-5, 12), transactionId: nextId('tx') }] : [] })
    }
    const sources: ContributionSource[] = ['ATTENDANCE', 'ATTENDANCE_EDIT', 'TASK', 'EVENT_ROLE', 'MANUAL']
    const labels = ['Tham gia sinh hoạt', 'Cập nhật điểm danh', 'Hoàn thành công việc', 'Hỗ trợ ban tổ chức', 'Điều chỉnh điểm đóng góp']
    for (let i = 0; i < pointCount; i++) {
      const index = i % sources.length
      const source = sources[index]!
      const adjusted = source === 'MANUAL' || source === 'ATTENDANCE_EDIT'
      contributions.push({
        id: nextId('point'), clubId: m.clubId, person: person(m.userId), source, ref: null,
        refLabel: labels[index]!, detail: labels[index]!, points: i % 7 === 0 ? -2 : pointValue, at: vnDayAt(-i, 18),
        adjustedBy: adjusted ? person('u-anh') : null,
        reason: source === 'MANUAL' ? 'Hỗ trợ quay dựng video recap của CLB.' : source === 'ATTENDANCE_EDIT' ? 'Cập nhật theo biên bản điểm danh.' : null,
      })
    }
  }
  // Snapshot lịch sử: vẫn xem được báo cáo cá nhân sau khi rời CLB.
  const historical = mockDb.memberships.map((m): ClubHistory & { userId: string } => ({ userId: m.userId, clubId: m.clubId, clubName: clubName(m.clubId), status: m.status, departmentName: m.departmentName, joinedOn: m.joinedOn, leftOn: null }))
  historical.push({ userId: 'u-ha', clubId: 'c-photo', clubName: clubName('c-photo'), status: 'LEFT', departmentName: 'Hậu kỳ', joinedOn: '2025-01-10', leftOn: '2026-09-01' })
  attendance.push({ id: 'ha-photo-old', userId: 'u-ha', clubId: 'c-photo', activity: { type: 'SESSION', id: 'old-photo', title: 'Workshop chỉnh màu ảnh' }, date: '2026-08-15', status: 'PRESENT', method: 'MANUAL', edited: false })
  return { activities, registrations, tasks, attendance, dues, contributions, historical }
}
let state: ReturnType<typeof createState> | undefined
function db() { return state ??= createState() }
/** Chỉ dùng để cô lập dữ liệu giữa các ca kiểm thử. */
export function resetMemberFeaturesMock() { state = undefined; absences = []; sequence = 500 }

function assertClub(user: MockUser, clubId: string, history = false) {
  if (currentMember(user.id, clubId)) return
  if (history && (db().historical.some((m) => m.userId === user.id && m.clubId === clubId && m.status !== 'PENDING') || mockDb.memberships.some((m) => m.userId === user.id && m.clubId === clubId && m.status === 'LEFT'))) return
  fail(403, 'NOT_A_MEMBER', 'Bạn không có quyền xem dữ liệu thành viên của CLB này.')
}
function findActivity(type: 'SESSION' | 'EVENT', clubId: string, id: string, user: MockUser) {
  if (!currentMember(user.id, clubId) && !(type === 'EVENT' && staffFor(user.id, id))) fail(403, 'FORBIDDEN', 'Bạn không có quyền xem hoạt động này.')
  const activity = db().activities.find((a) => a.type === type && a.detail.clubId === clubId && a.detail.id === id)
  if (!activity) fail(404, 'ACTIVITY_NOT_FOUND', 'Không tìm thấy hoạt động.')
  return activity!
}
function isCancelled(a: Activity) { return a.type === 'SESSION' ? a.detail.cancelled : a.detail.status === 'CANCELLED' }
function registrationOpenForChanges(a: Activity) { return !isCancelled(a) && future(a.detail.startAt) && (a.type === 'SESSION' || ['APPROVED', 'REGISTRATION_OPEN'].includes(a.detail.status)) }
function canRegister(a: Activity) {
  return !isCancelled(a) && future(a.detail.startAt) && future(a.detail.registrationDeadline ?? a.detail.startAt)
    && (a.type === 'EVENT' ? a.detail.status === 'REGISTRATION_OPEN' : a.detail.capacity !== null)
}
function promote(a: Activity) {
  const regs = db().registrations.filter((r) => r.activityId === a.detail.id && r.type === a.type && r.status !== 'CANCELLED')
  let taken = regs.filter((r) => r.status === 'CONFIRMED' || r.status === 'RECONFIRM_PENDING').length
  const waiting = regs.filter((r) => r.status === 'WAITLISTED').sort((a, b) => a.registeredAt.localeCompare(b.registeredAt))
  if (registrationOpenForChanges(a)) for (const r of waiting) {
    if (a.detail.capacity !== null && taken >= a.detail.capacity) break
    r.status = 'CONFIRMED'; r.waitlistPosition = null; r.promotedAt = nowIso(); taken++
    notify(r.userId, a.detail.clubId, a.type, `Bạn đã được nhận chỗ: ${a.type === 'SESSION' ? a.detail.title : a.detail.name}`, a.detail.id, a.type)
  }
  waiting.filter((r) => r.status === 'WAITLISTED').forEach((r, i) => { r.waitlistPosition = i + 1 })
}
function syncRegistrations(a: Activity) {
  if (isCancelled(a)) return
  for (const r of db().registrations.filter((r) => r.type === a.type && r.activityId === a.detail.id)) {
    if (r.status === 'RECONFIRM_PENDING' && r.reconfirmDeadline && !future(r.reconfirmDeadline)) {
      r.status = 'CANCELLED'
      notify(r.userId, a.detail.clubId, a.type, 'Đăng ký đã bị hủy vì quá hạn xác nhận lại.', a.detail.id, a.type)
    }
  }
  promote(a)
}
function registrationView(a: Activity, userId: string): Registration | null {
  const r = db().registrations.find((r) => r.activityId === a.detail.id && r.type === a.type && r.userId === userId && r.status !== 'CANCELLED')
  if (!r) return null
  const cancelDeadline = r.status === 'RECONFIRM_PENDING' ? r.reconfirmDeadline! : r.status === 'WAITLISTED' ? a.detail.startAt : new Date(Date.parse(a.detail.startAt) - 24 * 3600000).toISOString()
  const allowedActions: Registration['allowedActions'] = []
  if (registrationOpenForChanges(a)) {
    if (future(cancelDeadline)) allowedActions.push('CANCEL')
    if (r.status === 'RECONFIRM_PENDING' && r.reconfirmDeadline && future(r.reconfirmDeadline)) allowedActions.push('RECONFIRM')
  }
  const { userId: _userId, type: _type, activityId: _id, ...result } = r
  return { ...result, cancelDeadline, allowedActions }
}
function activityView(a: Activity, user: MockUser) {
  syncRegistrations(a)
  const registrations = db().registrations.filter((r) => r.type === a.type && r.activityId === a.detail.id)
  const taken = registrations.filter((r) => r.status === 'CONFIRMED' || r.status === 'RECONFIRM_PENDING').length
  const waitlist = registrations.filter((r) => r.status === 'WAITLISTED').length
  const myRegistration = registrationView(a, user.id)
  const allowedActions = activeMember(user.id, a.detail.clubId) && !myRegistration && canRegister(a) ? ['REGISTER'] : []
  if (a.type === 'EVENT') return clone({ ...a.detail, confirmedCount: taken, waitlistCount: waitlist, myRegistration, allowedActions })
  const absence = absences.find((r) => r.userId === user.id && r.sessionId === a.detail.id && r.request.status !== 'WITHDRAWN')?.request ?? null
  if (activeMember(user.id, a.detail.clubId) && !isCancelled(a) && future(a.detail.startAt) && !a.detail.attendanceClosed && (a.detail.capacity === null || myRegistration?.status === 'CONFIRMED') && (!absence || absence.status === 'REJECTED')) allowedActions.push('REQUEST_ABSENCE')
  return clone({ ...a.detail, seats: a.detail.capacity === null ? null : { capacity: a.detail.capacity, taken, waitlist }, myRegistration, allowedActions,
    myAbsenceRequest: absence ? { ...absence, allowedActions: future(a.detail.startAt) && !isCancelled(a) && (absence.status === 'PENDING' || absence.status === 'APPROVED') ? ['WITHDRAW'] : [] } : null })
}
let absences: Array<{ userId: string; sessionId: string; request: NonNullable<SessionDetail['myAbsenceRequest']> }> = []
function taskAccess(t: StoredTask, user: MockUser) {
  const inScope = t.scope.type === 'SUBCOMMITTEE' ? staffFor(user.id, t.scope.eventId!) || currentMember(user.id, t.clubId) : currentMember(user.id, t.clubId)
  if (!inScope || (t.owner.id !== user.id && !t.collaborators.some((p) => p.id === user.id) && t.assigner.id !== user.id)) fail(403, 'FORBIDDEN', 'Bạn không còn quyền truy cập công việc này.')
}
function taskView(t: StoredTask, user: MockUser): TaskDetail {
  const { files: _files, comments: _comments, completedAt: _completedAt, ...result } = t
  const locked = t.readOnlyReason || (t.scope.eventId && db().activities.some((a) => a.type === 'EVENT' && a.detail.id === t.scope.eventId && ['CLOSED', 'CANCELLED'].includes(a.detail.status)))
  const open = !['DONE', 'CANCELLED'].includes(t.status)
  const overdue = open && !future(t.dueAt)
  if (overdue && !t.overdueHistory.some((m) => m.dueAt === t.dueAt)) t.overdueHistory.push({ dueAt: t.dueAt, flaggedAt: nowIso() })
  return clone({ ...result, overdue, dueSoon: open && future(t.dueAt) && Date.parse(t.dueAt) - Date.now() <= 86400000,
    readOnlyReason: locked ? 'Sự kiện đã đóng hoặc hủy; công việc chỉ được xem.' : null,
    allowedActions: !locked && t.owner.id === user.id ? t.status === 'ASSIGNED' ? ['START'] : t.status === 'IN_PROGRESS' ? ['SUBMIT'] : [] : [] })
}
function periodOptions(): ReportPeriods {
  const today = toVnDateKey(new Date()), year = Number(today.slice(0, 4))
  const months: PeriodOption[] = Array.from({ length: 12 }, (_, i) => {
    const start = new Date(Date.UTC(year, Number(today.slice(5, 7)) - 1 - i, 1)), end = new Date(Date.UTC(start.getUTCFullYear(), start.getUTCMonth() + 1, 0))
    const from = start.toISOString().slice(0, 10)
    return { kind: 'MONTH', key: from.slice(0, 7), label: `Tháng ${Number(from.slice(5, 7))}/${from.slice(0, 4)}`, from, to: end.toISOString().slice(0, 10) }
  })
  return { months, semesters: [{ kind: 'SEMESTER', key: `${year}-S1`, label: `Học kỳ I ${year}–${year + 1}`, from: `${year}-09-01`, to: `${year + 1}-01-31` }], terms: [{ kind: 'TERM', key: 'term-current', label: `Nhiệm kỳ ${year}–${year + 1}`, from: `${year}-01-01`, to: `${year + 1}-12-31` }] }
}
function reportRange(query: URLSearchParams) {
  const options = periodOptions()
  const kind = query.get('period') ?? 'MONTH'
  if (kind === 'CUSTOM') {
    const from = query.get('from') ?? '', to = query.get('to') ?? ''
    const valid = (s: string) => /^\d{4}-\d{2}-\d{2}$/.test(s) && !Number.isNaN(Date.parse(s)) && new Date(s).toISOString().slice(0, 10) === s
    if (!valid(from) || !valid(to) || from > to || Date.parse(to) - Date.parse(from) > 5 * 366 * 86400000) fail(400, 'VALIDATION', 'Khoảng ngày không hợp lệ; ngày kết thúc phải sau ngày bắt đầu và tối đa 5 năm.')
    return { from, to, label: 'Khoảng ngày tự chọn' }
  }
  const option = [...options.months, ...options.semesters, ...options.terms].find((p) => p.kind === kind && p.key === query.get('key'))
  if (!option) fail(400, 'VALIDATION', 'Vui lòng chọn kỳ báo cáo hợp lệ.')
  return { from: option!.from, to: option!.to, label: option!.label }
}
function history(userId: string) {
  const rows = [...db().historical.filter((r) => r.userId === userId)]
  for (const m of mockDb.memberships.filter((r) => r.userId === userId && r.status !== 'PENDING')) {
    const row: ClubHistory & { userId: string } = { userId, clubId: m.clubId, clubName: clubName(m.clubId), status: m.status, departmentName: m.departmentName, joinedOn: m.joinedOn, leftOn: m.status === 'LEFT' ? toVnDateKey(new Date()) : null }
    const index = rows.findIndex((r) => r.clubId === m.clubId)
    if (index < 0) rows.push(row); else rows[index] = row
  }
  return rows.filter((r) => r.status !== 'PENDING').map(({ userId: _id, ...r }) => r)
}
function tally(rows: AttendanceRow[]) {
  const present = rows.filter((r) => r.status === 'PRESENT').length, late = rows.filter((r) => r.status === 'LATE').length
  const excused = rows.filter((r) => r.status === 'EXCUSED').length, absent = rows.filter((r) => r.status === 'ABSENT').length
  return { present, late, excused, absent, total: rows.length, rate: rows.length === excused ? null : (present + late) / (rows.length - excused) }
}

/** Handler riêng của Người 2: không trộn dữ liệu hoặc sửa handler nền tảng. */
function contributionsIn(userId: string, clubId: string, range: { from: string; to: string }): ContributionRecord[] {
  return db().contributions.filter((r) => r.person.id === userId && r.clubId === clubId && toVnDateKey(r.at) >= range.from && toVnDateKey(r.at) <= range.to)
    .sort((a, b) => b.at.localeCompare(a.at)).map(({ clubId: _club, ...record }) => record)
}
function contributionTotals(records: ContributionRecord[]): Pick<ContributionSummary, 'total' | 'bySource'> {
  const totals = new Map<ContributionSource, ContributionSummary['bySource'][number]>()
  let total = 0
  for (const record of records) {
    const row = totals.get(record.source) ?? { source: record.source, points: 0, count: 0 }
    row.points += record.points
    row.count++
    totals.set(record.source, row)
    total += record.points
  }
  return { total, bySource: [...totals.values()] }
}
export function dispatchMemberFeatureMock(method: string, path: string, query: URLSearchParams, body: unknown, currentUser: MockUser): unknown | undefined {
  const user = currentUser
  const req = (body ?? {}) as Record<string, unknown>
  if (path === '/me/tasks' && method === 'GET') {
    const filters = query as URLSearchParams
    const rows = db().tasks.filter((t) => {
      try { taskAccess(t, user); return t.owner.id === user.id || t.collaborators.some((p) => p.id === user.id) } catch { return false }
    }).map((t) => taskView(t, user)).filter((t) =>
      (!filters.get('clubId') || t.clubId === filters.get('clubId')) && (!filters.get('eventId') || t.scope.eventId === filters.get('eventId')) &&
      (filters.getAll('status').length === 0 || filters.getAll('status').includes(t.status)) && (filters.getAll('priority').length === 0 || filters.getAll('priority').includes(t.priority)) && matchesKeyword(`${t.title} ${t.description}`, filters.get('q')) &&
      (!filters.get('due') || (filters.get('due') === 'OVERDUE' ? t.overdue : filters.get('due') === 'THIS_WEEK' ? future(t.dueAt) && Date.parse(t.dueAt) <= Date.now() + 7 * 86400000 : Date.parse(t.dueAt) > Date.now() + 7 * 86400000)))
    return page(rows.sort((a, b) => Number(b.overdue) - Number(a.overdue) || a.dueAt.localeCompare(b.dueAt)), query)
  }
  if (path === '/me/tasks/facets' && method === 'GET') {
    const rows = db().tasks.filter((t) => { try { taskAccess(t, user); return t.owner.id === user.id || t.collaborators.some((p) => p.id === user.id) } catch { return false } })
    return { clubs: [...new Map(rows.map((t) => [t.clubId, { id: t.clubId, name: t.clubName }])).values()], events: [...new Map(rows.filter((t) => t.scope.eventId).map((t) => [t.scope.eventId, { id: t.scope.eventId, name: t.scope.eventName, clubName: t.clubName }])).values()] }
  }
  const taskMatch = /^\/clubs\/([^/]+)\/tasks\/([^/]+)(.*)$/.exec(path)
  if (taskMatch) {
    const [, clubId, id, suffix] = taskMatch
    const t = db().tasks.find((r) => r.id === id && r.clubId === clubId)
    if (!t) fail(404, 'TASK_NOT_FOUND', 'Không tìm thấy công việc.')
    const task = t!; taskAccess(task, user)
    const view = taskView(task, user)
    if (!suffix && method === 'GET') return view
    if (suffix === '/transitions' && method === 'POST') {
      const action = req.action
      if (task.owner.id !== user.id) fail(403, 'FORBIDDEN', 'Chỉ người chính được cập nhật và nộp kết quả.')
      if (view.readOnlyReason) fail(422, 'EVENT_READ_ONLY', view.readOnlyReason)
      if (req.version !== task.version) fail(409, 'VERSION_CONFLICT', 'Công việc vừa thay đổi. Đã tải lại dữ liệu; hãy kiểm tra trước khi thử lại.')
      if (!view.allowedActions.includes(action as 'START' | 'SUBMIT')) fail(422, 'INVALID_TRANSITION', 'Không thể chuyển trạng thái công việc ở bước này.')
      const note = typeof req.note === 'string' ? req.note.trim() : ''
      const ids = Array.isArray(req.attachmentIds) ? req.attachmentIds : []
      if (note.length > 2000 || (action === 'SUBMIT' && note.length === 0 && ids.length === 0)) fail(400, 'VALIDATION', 'Nhập ghi chú hoặc đính kèm kết quả; ghi chú tối đa 2.000 ký tự.')
      const attachments = task.files.filter((f) => ids.includes(f.id) && f.uploaderId === user.id)
      if (attachments.length !== ids.length) fail(400, 'VALIDATION', 'Tệp đính kèm không thuộc công việc hoặc người gửi.')
      const fromStatus = task.status
      task.status = action === 'START' ? 'IN_PROGRESS' : 'PENDING_REVIEW'; task.version++
      if (action === 'SUBMIT') task.submission = { note, attachments: attachments.map(({ uploaderId: _id, ...f }) => f), submittedAt: nowIso() }
      task.history.unshift({ id: nextId('history'), at: nowIso(), actor: person(user.id), fromStatus, toStatus: task.status, note: note || null })
      if (action === 'SUBMIT') notify(task.assigner.id, task.clubId, 'TASK', `Công việc chờ nghiệm thu: ${task.title}`, task.id, 'TASK')
      return taskView(task, user)
    }
    const canComment = !view.readOnlyReason && task.status !== 'CANCELLED'
    if (suffix === '/attachments' && method === 'POST') {
      if (!canComment) fail(403, 'FORBIDDEN', 'Công việc đã khóa, không thể đính kèm tệp.')
      const file = body as PickedFile
      if (!file || typeof file.name !== 'string' || typeof file.size !== 'number' || file.size < 0) fail(400, 'VALIDATION', 'Không đọc được thông tin tệp.')
      const result = validateUploadFile({ ...file, size: file.size === 0 ? undefined : file.size })
      if (!result.ok) fail(422, 'INVALID_FILE', result.message)
      const saved = { id: nextId('file'), name: file.name, size: file.size, contentType: file.mimeType }
      task.files.push({ ...saved, uploaderId: user.id }); return saved
    }
    const comments = () => task.comments.map((c) => ({ ...c, body: c.hidden ? null : c.body, attachments: c.hidden ? [] : c.attachments, allowedActions: !c.hidden && canComment && (c.author.id === user.id || task.assigner.id === user.id) ? ['HIDE'] : [] }))
    if (suffix === '/comments' && method === 'GET') return clone({ comments: comments(), canComment })
    if (suffix === '/comments' && method === 'POST') {
      if (!canComment) fail(403, 'FORBIDDEN', 'Bạn không thể bình luận vào công việc đã khóa.')
      const text = typeof req.body === 'string' ? req.body.trim() : ''
      if (!text || text.length > 2000) fail(400, 'VALIDATION', 'Bình luận cần từ 1 đến 2.000 ký tự.')
      const ids = Array.isArray(req.attachmentIds) ? req.attachmentIds : []
      const files = task.files.filter((f) => ids.includes(f.id) && f.uploaderId === user.id)
      if (files.length !== ids.length) fail(400, 'VALIDATION', 'Tệp bình luận không hợp lệ.')
      const saved: TaskComment = { id: nextId('comment'), author: person(user.id), body: text, attachments: files.map(({ uploaderId: _id, ...f }) => f), createdAt: nowIso(), hidden: null, allowedActions: ['HIDE'] }
      task.comments.push(saved); return clone(saved)
    }
    const hiding = /^\/comments\/([^/]+)\/hiding$/.exec(suffix!)
    if (hiding && method === 'POST') {
      const c = task.comments.find((c) => c.id === hiding[1])
      if (!c) fail(404, 'COMMENT_NOT_FOUND', 'Không tìm thấy bình luận.')
      if (!canComment || (c!.author.id !== user.id && task.assigner.id !== user.id)) fail(403, 'FORBIDDEN', 'Chỉ người viết hoặc người giao được ẩn bình luận.')
      c!.hidden ??= { by: person(user.id), at: nowIso() }
      return clone(comments().find((row) => row.id === c!.id))
    }
  }
  if (method === 'GET' && path === '/me/calendar') {
    const from = query.get('from') ?? '', to = query.get('to') ?? '', clubId = query.get('clubId') ?? ''
    if (!/^\d{4}-\d{2}-\d{2}$/.test(from) || !/^\d{4}-\d{2}-\d{2}$/.test(to) || from > to || !Number.isFinite(Date.parse(from)) || !Number.isFinite(Date.parse(to)) || Date.parse(to) - Date.parse(from) > 61 * 86400000) fail(400, 'VALIDATION', 'Lịch chỉ nhận khoảng ngày hợp lệ, tối đa 62 ngày.')
    const items: CalendarItem[] = []
    for (const a of db().activities) {
      if (clubId && a.detail.clubId !== clubId) continue
      const d = a.detail
      const active = activeMember(user.id, d.clubId)
      const staff = a.type === 'EVENT' && staffFor(user.id, d.id)
      if (!active && !staff && !currentMember(user.id, d.clubId)) continue
      syncRegistrations(a)
      const reg = registrationView(a, user.id)
      if (!active && !staff && !reg) continue
      const relations: CalendarItem['relations'] = []
      if (active && a.type === 'SESSION') relations.push('AUDIENCE')
      if (staff) relations.push('STAFF')
      if (reg) relations.push(reg.status === 'WAITLISTED' ? 'WAITLISTED' : 'REGISTERED')
      else if ((active || (staff && !currentMember(user.id, d.clubId))) && canRegister(a)) relations.push('OPEN')
      if (a.type === 'EVENT' && relations.length === 0) continue
      const item: CalendarItem = { type: a.type, id: d.id, clubId: d.clubId, clubName: clubName(d.clubId), title: a.type === 'SESSION' ? a.detail.title : a.detail.name, startAt: d.startAt, endAt: d.endAt, location: d.location ?? '', cancelled: isCancelled(a), relations }
      if (toVnDateKey(d.startAt) <= to && toVnDateKey(new Date(Date.parse(d.endAt) - 1)) >= from) items.push(item)
    }
    return { from, to, items: items.sort((a, b) => a.startAt.localeCompare(b.startAt)), clubs: mockDb.clubs.filter((c) => currentMember(user.id, c.id)).map((c) => ({ id: c.id, name: c.name })) }
  }
  const activityMatch = /^\/clubs\/([^/]+)\/(sessions|events)\/([^/]+)(.*)$/.exec(path)
  if (activityMatch) {
    const [, clubId, kind, id, suffix] = activityMatch
    const a = findActivity(kind === 'sessions' ? 'SESSION' : 'EVENT', clubId!, id!, user)
    syncRegistrations(a)
    if (!suffix && method === 'GET') return activityView(a, user)
    if (suffix === '/registrations' && method === 'POST') {
      if (!activeMember(user.id, clubId!)) fail(403, 'FORBIDDEN', 'Chỉ thành viên Thử việc hoặc Chính thức được đăng ký.')
      if (registrationView(a, user.id)) fail(409, 'ALREADY_REGISTERED', 'Bạn đã có đăng ký đang hoạt động.')
      if (!canRegister(a)) fail(422, 'REGISTRATION_CLOSED', 'Hoạt động đã đóng đăng ký, đã bắt đầu hoặc không yêu cầu đăng ký.')
      const regs = db().registrations.filter((r) => r.type === a.type && r.activityId === id && r.status !== 'CANCELLED')
      const taken = regs.filter((r) => r.status === 'CONFIRMED' || r.status === 'RECONFIRM_PENDING').length
      const full = a.detail.capacity !== null && taken >= a.detail.capacity
      db().registrations.push({ id: nextId('reg'), activityId: id!, type: a.type, userId: user.id, status: full ? 'WAITLISTED' : 'CONFIRMED', registeredAt: nowIso(), promotedAt: null, waitlistPosition: full ? regs.filter((r) => r.status === 'WAITLISTED').length + 1 : null, cancelDeadline: '', reconfirmDeadline: null, allowedActions: [] })
      return a.type === 'SESSION' ? activityView(a, user) : registrationView(a, user.id)
    }
    const regAction = /^\/registrations\/([^/]+)\/(cancellation|reconfirmation)$/.exec(suffix!)
    if (regAction && method === 'POST') {
      const reg = db().registrations.find((r) => r.id === regAction[1] && r.userId === user.id && r.type === a.type && r.activityId === id)
      if (!reg) fail(404, 'REGISTRATION_NOT_FOUND', 'Không tìm thấy đăng ký của bạn.')
      const view = registrationView(a, user.id)
      const action = regAction[2] === 'cancellation' ? 'CANCEL' : 'RECONFIRM'
      if (!view || !view.allowedActions.includes(action)) fail(422, 'REGISTRATION_LOCKED', 'Đăng ký đã hủy, hoạt động đã bắt đầu hoặc đã quá hạn thao tác. Vui lòng tải lại.')
      reg!.status = action === 'CANCEL' ? 'CANCELLED' : 'CONFIRMED'; reg!.reconfirmDeadline = null
      promote(a)
      return a.type === 'SESSION' ? activityView(a, user) : action === 'CANCEL' ? { ...view, status: 'CANCELLED', allowedActions: [] } : registrationView(a, user.id)
    }
    if (a.type === 'SESSION' && suffix === '/absence-requests' && method === 'POST') {
      const view = activityView(a, user) as SessionDetail
      if (!view.allowedActions.includes('REQUEST_ABSENCE')) fail(422, 'ABSENCE_NOT_ALLOWED', 'Chỉ người thuộc đối tượng điểm danh được xin vắng trước giờ bắt đầu; không gửi trùng đơn.')
      const text = reason(req.reason)
      absences = absences.filter((r) => !(r.userId === user.id && r.sessionId === id && r.request.status === 'REJECTED'))
      absences.push({ userId: user.id, sessionId: id!, request: { id: nextId('absence'), reason: text, status: 'PENDING', createdAt: nowIso(), decision: null, version: 1, allowedActions: ['WITHDRAW'] } })
      notify('u-anh', clubId!, 'SESSION', `Đơn xin phép vắng: ${a.detail.title}`, id!, 'SESSION')
      return activityView(a, user)
    }
    const withdraw = /^\/absence-requests\/([^/]+)\/withdrawal$/.exec(suffix!)
    if (a.type === 'SESSION' && withdraw && method === 'POST') {
      const row = absences.find((r) => r.userId === user.id && r.sessionId === id && r.request.id === withdraw[1])
      if (!row) fail(404, 'ABSENCE_NOT_FOUND', 'Không tìm thấy đơn xin phép.')
      if (row!.request.version !== req.version) fail(409, 'VERSION_CONFLICT', 'Đơn xin phép vừa thay đổi, vui lòng tải lại.')
      if (!future(a.detail.startAt) || isCancelled(a) || !['PENDING', 'APPROVED'].includes(row!.request.status)) fail(422, 'ABSENCE_NOT_WITHDRAWABLE', 'Đơn không còn được rút.')
      row!.request.status = 'WITHDRAWN'; row!.request.version++; return activityView(a, user)
    }
  }
  if (path === '/me/club-history' && method === 'GET') return history(user.id)
  if (path === '/me/report-periods' && method === 'GET') { assertClub(user, query.get('clubId') ?? '', true); return periodOptions() }
  if (path === '/me/dues' && method === 'GET') {
    const clubId = query.get('clubId') ?? ''; assertClub(user, clubId)
    return clone(db().dues.filter((d) => d.userId === user.id && d.campaign.clubId === clubId).map(({ userId: _id, ...d }) => ({ ...d, overdue: d.campaign.status === 'OPEN' && d.remaining > 0 && d.campaign.dueOn < toVnDateKey(new Date()) })))
  }
  if ((path === '/me/attendance' || path === '/me/report') && method === 'GET') {
    const clubId = query.get('clubId') ?? ''; assertClub(user, clubId, true)
    const range = reportRange(query), within = (date: string) => date.slice(0, 10) >= range.from && date.slice(0, 10) <= range.to
    const rows = db().attendance.filter((r) => r.userId === user.id && r.clubId === clubId && within(r.date)).sort((a, b) => b.date.localeCompare(a.date))
    // QR dùng chung kho điểm danh nền tảng, không tạo bản ghi lịch sử thứ hai.
    for (const r of mockDb.checkIns.filter((r) => r.userId === user.id)) {
      const a = db().activities.find((a) => a.type === r.activityType && a.detail.id === r.activityId && a.detail.clubId === clubId)
      const date = r.day ?? toVnDateKey(r.recordedAt)
      if (a && within(date)) rows.unshift({ id: `qr-${r.activityId}-${date}`, userId: user.id, clubId, activity: { type: a.type, id: a.detail.id, title: a.type === 'SESSION' ? a.detail.title : a.detail.name }, date, status: r.status, method: 'QR', edited: false })
    }
    const publicRows = rows.map(({ userId: _user, clubId: _club, ...r }) => r)
    if (path === '/me/attendance') return { ...page(publicRows, query), range, tally: tally(rows) }
    const tasks = db().tasks.filter((t) => t.owner.id === user.id && t.clubId === clubId)
    return { club: { id: clubId, name: clubName(clubId) }, range, attendance: tally(rows), tasks: {
      doneOnTime: tasks.filter((t) => t.status === 'DONE' && t.completedAt && within(t.completedAt) && t.completedAt <= t.dueAt).length,
      doneLate: tasks.filter((t) => t.status === 'DONE' && t.completedAt && within(t.completedAt) && t.completedAt > t.dueAt).length,
      open: tasks.filter((t) => !['DONE', 'CANCELLED'].includes(t.status)).length,
      overdue: tasks.filter((t) => !['DONE', 'CANCELLED'].includes(t.status) && !future(t.dueAt)).length,
    }, dues: db().dues.filter((d) => d.userId === user.id && d.campaign.clubId === clubId && within(d.campaign.dueOn)).map((d) => ({ campaignId: d.campaign.id, name: d.campaign.name, dueOn: d.campaign.dueOn, amountDue: d.amountDue, paid: d.paidAmount, status: d.status })), contribution: contributionTotals(contributionsIn(user.id, clubId, range)) }
  }
  if (method === 'GET' && path === '/me/contributions') {
    const clubId = query.get('clubId') ?? ''
    if (!clubId) fail(400, 'VALIDATION', 'Thiếu mã CLB.')
    assertClub(user, clubId)
    const range = reportRange(query)
    const records = contributionsIn(user.id, clubId, range)
    return { person: person(user.id), range, ...contributionTotals(records), records } satisfies ContributionSummary
  }
  return undefined
}
