import type { AttendanceStatus } from '@/features/attendance/model/attendanceTypes'
import type { ContributionEventRole, ContributionRef, ContributionRules, ContributionSource } from '@/features/contribution/model/contributionTypes'
import type { DbAttendance, DbAttendanceSheet, DbSession } from './attendanceSeed'
import type { DbEvent, DbEventStaff, DbSubcommittee } from './eventSeed'
import type { DbMembership, DbUser } from './memberSeed'
import type { DbPosition } from './orgSeed'
import type { DbTask } from './taskSeed'
import { vnDayAt } from '../mockTime'

export interface DbContributionRuleSet {
  id: string
  clubId: string
  effectiveFrom: string
  createdBy: string
  createdByName: string
  rules: ContributionRules
}

export interface DbContributionRecord {
  id: string
  clubId: string
  userId: string
  userName: string
  source: ContributionSource
  ref: ContributionRef | null
  refLabel: string
  detail: string
  points: number
  at: string
  ruleSetId: string | null
  adjustedBy: string | null
  adjustedByName: string | null
  reason: string | null
}

export const ZERO_RULES: ContributionRules = {
  attendance: { PRESENT: 0, LATE: 0, EXCUSED: 0, ABSENT: 0 },
  taskDone: 0,
  taskLatePenalty: 0,
  eventRoles: { EVENT_LEAD: 0, SUBCOMMITTEE_LEAD: 0, MEMBER: 0, COLLABORATOR: 0 },
}

export const ATTENDANCE_LABELS: Record<AttendanceStatus, string> = { PRESENT: 'Có mặt', LATE: 'Đi muộn', EXCUSED: 'Vắng có phép', ABSENT: 'Vắng không phép' }
export const EVENT_ROLE_LABELS: Record<ContributionEventRole, string> = { EVENT_LEAD: 'Trưởng BTC', SUBCOMMITTEE_LEAD: 'Trưởng tiểu ban', MEMBER: 'Nhân sự BTC', COLLABORATOR: 'Cộng tác viên' }

/** Bộ quy tắc mẫu của CLB Guitar, có hiệu lực từ 60 ngày trước. */
export function createContributionRuleSeed(): DbContributionRuleSet[] {
  return [
    {
      id: 'kpi-rules-guitar-1',
      clubId: 'c-guitar',
      effectiveFrom: vnDayAt(-60, 8),
      createdBy: 'u-anh',
      createdByName: 'Nguyễn Minh Anh',
      rules: {
        attendance: { PRESENT: 2, LATE: 1, EXCUSED: 0, ABSENT: -2 },
        taskDone: 5,
        taskLatePenalty: 2,
        eventRoles: { EVENT_LEAD: 10, SUBCOMMITTEE_LEAD: 6, MEMBER: 3, COLLABORATOR: 2 },
      },
    },
  ]
}

interface SeedSource {
  users: DbUser[]
  memberships: DbMembership[]
  sessions: DbSession[]
  events: DbEvent[]
  subcommittees: DbSubcommittee[]
  eventStaff: DbEventStaff[]
  positions: DbPosition[]
  attendance: DbAttendance[]
  attendanceSheets: DbAttendanceSheet[]
  tasks: DbTask[]
}

/** Bản ghi điểm mẫu sinh từ dữ liệu mẫu theo đúng luật tự ghi điểm (FR-KPI-02), chỉ cho việc xảy ra sau khi quy tắc có hiệu lực. */
export function createContributionRecordSeed(seed: SeedSource, ruleSets: DbContributionRuleSet[]): DbContributionRecord[] {
  const records: DbContributionRecord[] = []
  const nameOf = (userId: string) => seed.users.find((user) => user.id === userId)?.fullName ?? ''
  const isMember = (userId: string, clubId: string) => seed.memberships.some((membership) => membership.userId === userId && membership.clubId === clubId && membership.joinedOn !== null)
  let counter = 0
  const push = (ruleSet: DbContributionRuleSet, record: Omit<DbContributionRecord, 'id' | 'clubId' | 'userName' | 'ruleSetId' | 'adjustedBy' | 'adjustedByName' | 'reason'>) => {
    if (record.points === 0 || !isMember(record.userId, ruleSet.clubId)) return
    counter += 1
    records.push({ id: `kpi-seed-${counter}`, clubId: ruleSet.clubId, userName: nameOf(record.userId), ruleSetId: ruleSet.id, adjustedBy: null, adjustedByName: null, reason: null, ...record })
  }
  for (const ruleSet of ruleSets) {
    const after = (at: string | null) => at !== null && at >= ruleSet.effectiveFrom
    for (const sheet of seed.attendanceSheets) {
      if (!after(sheet.closedAt)) continue
      const activity = sheet.activityType === 'SESSION' ? seed.sessions.find((session) => session.id === sheet.activityId) : seed.events.find((event) => event.id === sheet.activityId)
      if (!activity || activity.clubId !== ruleSet.clubId) continue
      const label = 'title' in activity ? activity.title : activity.name
      for (const record of seed.attendance.filter((item) => item.activityType === sheet.activityType && item.activityId === sheet.activityId && item.day === sheet.day)) {
        push(ruleSet, {
          userId: record.userId,
          source: 'ATTENDANCE',
          ref: { type: sheet.activityType, id: sheet.activityId },
          refLabel: label,
          detail: ATTENDANCE_LABELS[record.status],
          points: ruleSet.rules.attendance[record.status],
          at: sheet.closedAt ?? '',
        })
      }
    }
    for (const task of seed.tasks.filter((item) => item.clubId === ruleSet.clubId && item.status === 'DONE')) {
      const doneAt = task.history.filter((change) => change.toStatus === 'DONE').at(-1)?.at ?? null
      if (!after(doneAt) || doneAt === null) continue
      const late = Date.parse(doneAt) > Date.parse(task.dueAt)
      push(ruleSet, {
        userId: task.ownerId,
        source: 'TASK',
        ref: { type: 'TASK', id: task.id },
        refLabel: task.title,
        detail: late ? 'Hoàn thành trễ hạn' : 'Hoàn thành đúng hạn',
        points: ruleSet.rules.taskDone - (late ? ruleSet.rules.taskLatePenalty : 0),
        at: doneAt,
      })
    }
    for (const event of seed.events.filter((item) => item.clubId === ruleSet.clubId && item.status === 'CLOSED' && after(item.endAt))) {
      const leadId = seed.positions.find((position) => position.role === 'EVENT_LEAD' && position.scopeId === event.id)?.userId ?? null
      const subcommitteeIds = seed.subcommittees.filter((subcommittee) => subcommittee.eventId === event.id).map((subcommittee) => subcommittee.id)
      const subLeads = seed.positions.filter((position) => position.role === 'SUBCOMMITTEE_LEAD' && subcommitteeIds.includes(position.scopeId)).map((position) => position.userId)
      const roles = new Map<string, ContributionEventRole>()
      for (const staff of seed.eventStaff.filter((item) => item.eventId === event.id && item.leftAt === null && item.kind !== 'CO_HOST')) roles.set(staff.userId, staff.kind === 'MEMBER' ? 'MEMBER' : 'COLLABORATOR')
      for (const userId of subLeads) roles.set(userId, 'SUBCOMMITTEE_LEAD')
      if (leadId) roles.set(leadId, 'EVENT_LEAD')
      for (const [userId, role] of roles) {
        push(ruleSet, { userId, source: 'EVENT_ROLE', ref: { type: 'EVENT', id: event.id }, refLabel: event.name, detail: EVENT_ROLE_LABELS[role], points: ruleSet.rules.eventRoles[role], at: event.endAt })
      }
    }
  }
  return records
}
