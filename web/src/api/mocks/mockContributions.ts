import type { AttendanceStatus } from '@/features/attendance/model/attendanceTypes'
import { can } from './mockAccess'
import type {
  ContributionEventRole,
  ContributionRecord,
  ContributionRuleSet,
  ContributionRules,
  ContributionRulesView,
  ContributionSource,
  ContributionSourceTotal,
  ContributionSummary,
  ContributionMemberRow,
  Leaderboard,
  LeaderboardRow,
} from '@/features/contribution/model/contributionTypes'
import type { ReportRange } from '@/features/report/model/reportPeriodTypes'
import { db } from './db'
import type { DbAttendance } from './seed/attendanceSeed'
import { ATTENDANCE_LABELS, EVENT_ROLE_LABELS, ZERO_RULES, type DbContributionRecord, type DbContributionRuleSet } from './seed/contributionSeed'
import type { DbEvent } from './seed/eventSeed'
import type { DbTask } from './seed/taskSeed'
import { newId } from './mockHttp'
import { canAccessClub, personRef, ROSTER_STATUSES } from './mockMembers'
import { positionHolderOf } from './mockPermissions'
import { nowIso } from './mockTime'

/** Ban chủ nhiệm sửa quy tắc, điều chỉnh điểm, xem điểm mọi người (FR-KPI-01, 03, 04). */
export const managesContributions = (userId: string, clubId: string) => can(userId, clubId, 'KPI-03')

export const ruleSetsOf = (clubId: string) => db.contributionRuleSets.filter((set) => set.clubId === clubId).toSorted((a, b) => b.effectiveFrom.localeCompare(a.effectiveFrom))

/** Bộ quy tắc có hiệu lực tại một thời điểm; trước bộ đầu tiên thì mọi mức là 0. */
export function ruleSetAt(clubId: string, at: string): DbContributionRuleSet | null {
  return ruleSetsOf(clubId).find((set) => set.effectiveFrom <= at) ?? null
}

const toRuleSet = (set: DbContributionRuleSet): ContributionRuleSet => ({ id: set.id, effectiveFrom: set.effectiveFrom, createdBy: { id: set.createdBy, fullName: set.createdByName }, rules: set.rules })

export function contributionRulesView(clubId: string, viewerId: string): ContributionRulesView {
  const [current, ...history] = ruleSetsOf(clubId)
  return {
    rules: current?.rules ?? ZERO_RULES,
    current: current ? toRuleSet(current) : null,
    history: history.map(toRuleSet),
    allowedActions: managesContributions(viewerId, clubId) ? ['EDIT'] : [],
    version: ruleSetsOf(clubId).length,
  }
}

/** Chỉ người có tư cách ở CLB mới có điểm; khách, nhân sự CLB đồng tổ chức không có. */
const hasMembership = (userId: string, clubId: string) => canAccessClub(userId, clubId)

interface NewRecord {
  clubId: string
  userId: string
  source: ContributionSource
  ref: DbContributionRecord['ref']
  refLabel: string
  detail: string
  points: number
  at: string
  ruleSetId: string | null
  adjustedBy?: string
  reason?: string
}

/** Ghi một bản ghi điểm; mục 0 điểm thì bỏ qua (mặc định 0 là không tính). */
export function addContribution(input: NewRecord): DbContributionRecord | null {
  if (input.points === 0 || !hasMembership(input.userId, input.clubId)) return null
  const record: DbContributionRecord = {
    id: newId('kpi'),
    clubId: input.clubId,
    userId: input.userId,
    userName: personRef(input.userId).fullName,
    source: input.source,
    ref: input.ref,
    refLabel: input.refLabel,
    detail: input.detail,
    points: input.points,
    at: input.at,
    ruleSetId: input.ruleSetId,
    adjustedBy: input.adjustedBy ?? null,
    adjustedByName: input.adjustedBy ? personRef(input.adjustedBy).fullName : null,
    reason: input.reason ?? null,
  }
  db.contributionRecords.push(record)
  return record
}

interface ActivityRef {
  type: 'SESSION' | 'EVENT'
  id: string
  clubId: string
  name: string
}

const activityLabel = (activity: ActivityRef, day: string | null) => (day ? `${activity.name} (${day.split('-').toReversed().join('/')})` : activity.name)

/** FR-KPI-02: chốt điểm danh thì mỗi người có bản ghi nhận điểm theo trạng thái. */
export function recordAttendancePoints(activity: ActivityRef, day: string | null, records: DbAttendance[], at: string): void {
  const ruleSet = ruleSetAt(activity.clubId, at)
  if (!ruleSet) return
  for (const record of records) {
    addContribution({
      clubId: activity.clubId,
      userId: record.userId,
      source: 'ATTENDANCE',
      ref: { type: activity.type, id: activity.id },
      refLabel: activityLabel(activity, day),
      detail: ATTENDANCE_LABELS[record.status],
      points: ruleSet.rules.attendance[record.status],
      at,
      ruleSetId: ruleSet.id,
    })
  }
}

/** Sửa điểm danh sau chốt: bản ghi điều chỉnh theo quy tắc lúc chốt, không theo quy tắc hiện tại. */
export function recordAttendanceEdit(activity: ActivityRef, day: string | null, userId: string, from: AttendanceStatus | null, to: AttendanceStatus, closedAt: string, at = nowIso()): void {
  const ruleSet = ruleSetAt(activity.clubId, closedAt)
  if (!ruleSet) return
  const before = from ? ruleSet.rules.attendance[from] : 0
  addContribution({
    clubId: activity.clubId,
    userId,
    source: 'ATTENDANCE_EDIT',
    ref: { type: activity.type, id: activity.id },
    refLabel: activityLabel(activity, day),
    detail: `Sửa điểm danh: ${from ? ATTENDANCE_LABELS[from] : 'chưa ghi'} → ${ATTENDANCE_LABELS[to]}`,
    points: ruleSet.rules.attendance[to] - before,
    at,
    ruleSetId: ruleSet.id,
  })
}

/** Việc Hoàn thành: người làm chính nhận điểm, trễ hạn thì trừ thêm. */
export function recordTaskPoints(task: DbTask, at: string): void {
  const ruleSet = ruleSetAt(task.clubId, at)
  if (!ruleSet) return
  const late = Date.parse(at) > Date.parse(task.dueAt)
  addContribution({
    clubId: task.clubId,
    userId: task.ownerId,
    source: 'TASK',
    ref: { type: 'TASK', id: task.id },
    refLabel: task.title,
    detail: late ? 'Hoàn thành trễ hạn' : 'Hoàn thành đúng hạn',
    points: ruleSet.rules.taskDone - (late ? ruleSet.rules.taskLatePenalty : 0),
    at,
    ruleSetId: ruleSet.id,
  })
}

/** Vai trò BTC lúc đóng sự kiện; gọi trước khi các chức vụ sự kiện hết hiệu lực. Mỗi người tính vai trò cao nhất. */
export function eventRolesOf(event: DbEvent): Map<string, ContributionEventRole> {
  const roles = new Map<string, ContributionEventRole>()
  for (const staff of db.eventStaff.filter((item) => item.eventId === event.id && item.leftAt === null && item.kind !== 'CO_HOST')) {
    roles.set(staff.userId, staff.kind === 'MEMBER' ? 'MEMBER' : 'COLLABORATOR')
  }
  for (const subcommittee of db.subcommittees.filter((item) => item.eventId === event.id)) {
    const holder = positionHolderOf('SUBCOMMITTEE_LEAD', subcommittee.id)
    if (holder) roles.set(holder, 'SUBCOMMITTEE_LEAD')
  }
  const lead = positionHolderOf('EVENT_LEAD', event.id)
  if (lead) roles.set(lead, 'EVENT_LEAD')
  return roles
}

export function recordEventRolePoints(event: DbEvent, at: string): void {
  const ruleSet = ruleSetAt(event.clubId, at)
  if (!ruleSet) return
  for (const [userId, role] of eventRolesOf(event)) {
    addContribution({ clubId: event.clubId, userId, source: 'EVENT_ROLE', ref: { type: 'EVENT', id: event.id }, refLabel: event.name, detail: EVENT_ROLE_LABELS[role], points: ruleSet.rules.eventRoles[role], at, ruleSetId: ruleSet.id })
  }
}

export function toContributionRecord(record: DbContributionRecord): ContributionRecord {
  return {
    id: record.id,
    person: { id: record.userId, fullName: record.userName },
    source: record.source,
    ref: record.ref,
    refLabel: record.refLabel,
    detail: record.detail,
    points: record.points,
    at: record.at,
    adjustedBy: record.adjustedBy && record.adjustedByName ? { id: record.adjustedBy, fullName: record.adjustedByName } : null,
    reason: record.reason,
  }
}

const SOURCE_ORDER: ContributionSource[] = ['ATTENDANCE', 'ATTENDANCE_EDIT', 'TASK', 'EVENT_ROLE', 'MANUAL']

/** Tổng theo nguồn, chỉ nguồn có bản ghi. */
export function totalsBySource(records: DbContributionRecord[]): ContributionSourceTotal[] {
  return SOURCE_ORDER.map((source) => {
    const items = records.filter((record) => record.source === source)
    return { source, points: items.reduce((sum, record) => sum + record.points, 0), count: items.length }
  }).filter((row) => row.count > 0)
}

export const recordsInRange = (clubId: string, from: string, to: string) =>
  db.contributionRecords.filter((record) => record.clubId === clubId && record.at.slice(0, 10) >= from && record.at.slice(0, 10) <= to)

/** FR-KPI-04: điểm của một người trong kỳ, mới nhất trước. */
export function contributionSummaryOf(userId: string, clubId: string, range: ReportRange): ContributionSummary {
  const records = recordsInRange(clubId, range.from, range.to)
    .filter((record) => record.userId === userId)
    .toSorted((a, b) => b.at.localeCompare(a.at) || b.id.localeCompare(a.id))
  return { person: personRef(userId), range, total: records.reduce((sum, record) => sum + record.points, 0), bySource: totalsBySource(records), records: records.map(toContributionRecord) }
}

/** Tổng theo người của thành viên đang có tư cách (Thử việc, Chính thức, Tạm nghỉ); điểm cao trước, rồi theo tên. */
export function contributionRowsOf(clubId: string, range: ReportRange): ContributionMemberRow[] {
  const records = recordsInRange(clubId, range.from, range.to)
  return db.memberships
    .filter((membership) => membership.clubId === clubId && ROSTER_STATUSES.includes(membership.status))
    .map((membership) => {
      const own = records.filter((record) => record.userId === membership.userId)
      return {
        person: personRef(membership.userId),
        departmentName: db.departments.find((department) => department.id === membership.departmentId)?.name ?? null,
        total: own.reduce((sum, record) => sum + record.points, 0),
        bySource: totalsBySource(own),
      }
    })
    .toSorted((a, b) => b.total - a.total || a.person.fullName.localeCompare(b.person.fullName, 'vi'))
}

/** FR-KPI-05: bảng xếp hạng bật thì mọi thành viên xem; ban chủ nhiệm luôn xem. */
export const canViewLeaderboard = (userId: string, clubId: string) =>
  managesContributions(userId, clubId) || (canAccessClub(userId, clubId) && db.clubs.find((club) => club.id === clubId)?.contributionLeaderboardEnabled === true)

/** Đồng điểm thì đồng hạng (1, 1, 3); trả 50 dòng đầu và dòng của người xem. */
export function leaderboardOf(clubId: string, range: ReportRange, viewerId: string): Leaderboard {
  const rows = contributionRowsOf(clubId, range)
  let rank = 0
  const ranked: LeaderboardRow[] = rows.map((row, index) => {
    if (index === 0 || row.total !== rows[index - 1]?.total) rank = index + 1
    return { rank, person: row.person, departmentName: row.departmentName, total: row.total, isMe: row.person.id === viewerId }
  })
  return { range, rows: ranked.slice(0, 50), me: ranked.find((row) => row.isMe) ?? null }
}

export { ZERO_RULES, type ContributionRules }
