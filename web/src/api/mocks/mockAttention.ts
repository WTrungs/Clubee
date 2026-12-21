import type { HandoverItemKind } from '@/features/term/model/handoverTypes'
import { db, type DbAbsenceRequest, type DbApplication, type DbBacklogItem, type DbHandover, type DbHandoverItem, type DbLeaveRequest, type DbMembership, type DbRecruitment, type DbSession } from './db'
import { can } from './mockAccess'
import { managesSession } from './mockAttendance'
import { backlogState } from './mockBacklog'
import { EVENT_STAFF_ACTIVE } from './mockPermissions'
import { recruitmentStatusOf } from './mockRecruitments'
import { isEligibleBoardAppointee } from './mockTerms'
import type { DbEvent, DbEventCoHost } from './seed/eventSeed'
import type { DbTask } from './seed/taskSeed'

export const taskNeedsAction = (userId: string, task: DbTask) =>
  (task.ownerId === userId && task.status === 'ASSIGNED') || (task.assignerId === userId && task.status === 'PENDING_REVIEW')

export const myTaskNeedsAction = (userId: string, task: DbTask) => task.ownerId === userId && task.status === 'ASSIGNED'

export const joinRequestNeedsAction = (userId: string, membership: DbMembership) => membership.status === 'PENDING' && can(userId, membership.clubId, 'MEM-03')

export const leaveRequestNeedsAction = (userId: string, request: DbLeaveRequest) =>
  request.status === 'PENDING' && request.userId !== userId && can(userId, request.clubId, 'MEM-05')

export const backlogNeedsAction = (userId: string, item: DbBacklogItem) => backlogState(item).status === 'OPEN' && can(userId, item.clubId, 'MEM-09')

export const eventApprovalNeedsAction = (userId: string, event: DbEvent) => event.status === 'PENDING_APPROVAL' && can(userId, event.clubId, 'EVT-05')

export function coHostInviteNeedsAction(userId: string, coHost: DbEventCoHost): boolean {
  if (coHost.status !== 'SENT' || !can(userId, coHost.clubId, 'EVT-13')) return false
  const event = db.events.find((candidate) => candidate.id === coHost.eventId)
  return event !== undefined && EVENT_STAFF_ACTIVE.includes(event.status)
}

const sessionClosed = (sessionId: string) => db.attendanceSheets.some((sheet) => sheet.activityType === 'SESSION' && sheet.activityId === sessionId && sheet.closedAt !== null)

export function absenceNeedsAction(userId: string, request: DbAbsenceRequest): boolean {
  if (request.status !== 'PENDING') return false
  const session = db.sessions.find((candidate) => candidate.id === request.sessionId)
  return session !== undefined && session.cancelledAt === null && !sessionClosed(session.id) && managesSession(userId, session)
}

export const sessionActionCount = (userId: string, session: DbSession) =>
  db.absenceRequests.filter((request) => request.sessionId === session.id && absenceNeedsAction(userId, request)).length

export function applicationNeedsAction(userId: string, application: DbApplication): boolean {
  if (application.status !== 'SUBMITTED') return false
  const recruitment = db.recruitments.find((candidate) => candidate.id === application.recruitmentId)
  if (!recruitment || !can(userId, recruitment.clubId, 'REC-04')) return false
  const status = recruitmentStatusOf(recruitment)
  return status === 'OPEN' || status === 'REVIEWING'
}

export const recruitmentActionCount = (userId: string, recruitment: DbRecruitment) =>
  db.applications.filter((application) => application.recruitmentId === recruitment.id && applicationNeedsAction(userId, application)).length

export function handoverItemNeedsAction(userId: string, item: DbHandoverItem): boolean {
  if (item.status !== 'PENDING') return false
  const handover = db.handovers.find((candidate) => candidate.id === item.handoverId)
  return handover !== undefined && handover.status === 'OPEN' && isEligibleBoardAppointee(userId, handover)
}

export function handoverActionCounts(userId: string, handover: DbHandover): { total: number; byKind: Record<HandoverItemKind, number> } {
  const byKind: Record<HandoverItemKind, number> = { FUND: 0, ADVANCE: 0, EVENT: 0, TASK: 0, DOCUMENTS: 0, ASSETS: 0 }
  for (const item of db.handoverItems) if (item.handoverId === handover.id && handoverItemNeedsAction(userId, item)) byKind[item.kind] += 1
  return { total: Object.values(byKind).reduce((sum, count) => sum + count, 0), byKind }
}

export const transactionNeedsAction = (actions: readonly string[]) => actions.includes('APPROVE') || actions.includes('POST')

export const advanceNeedsAction = (actions: readonly string[]) => actions.includes('APPROVE') || actions.includes('DISBURSE') || actions.includes('DECIDE_LINES')

export const loanNeedsAction = (actions: readonly string[]) => actions.includes('APPROVE')
