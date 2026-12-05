import { NAV_COUNT_KEYS, type NavCountKey, type NavCounts } from '@/features/account/model/navCountTypes'
import { db } from './db'
import { can } from './mockAccess'
import { advanceActions } from './mockAdvances'
import { loanActions } from './mockAssetLoans'
import { managesSession } from './mockAttendance'
import { canAccessClub } from './mockMembers'
import { EVENT_STAFF_ACTIVE } from './mockPermissions'
import { recruitmentStatusOf } from './mockRecruitments'
import { isEligibleBoardAppointee } from './mockTerms'
import { transactionActions } from './handlers/financeHandlers'

type ClubCountKey = Exclude<NavCountKey, 'myTasks'>

const sessionClosed = (sessionId: string) => db.attendanceSheets.some((sheet) => sheet.activityType === 'SESSION' && sheet.activityId === sessionId && sheet.closedAt !== null)

function clubCounts(userId: string, clubId: string): Record<ClubCountKey, number> {
  const members =
    (can(userId, clubId, 'MEM-03') ? db.memberships.filter((membership) => membership.clubId === clubId && membership.status === 'PENDING').length : 0) +
    (can(userId, clubId, 'MEM-05') ? db.leaveRequests.filter((leave) => leave.clubId === clubId && leave.status === 'PENDING' && leave.userId !== userId).length : 0) +
    (can(userId, clubId, 'MEM-09') ? db.backlogItems.filter((item) => item.clubId === clubId && item.resolution === null).length : 0)
  const events =
    (can(userId, clubId, 'EVT-05') ? db.events.filter((event) => event.clubId === clubId && event.status === 'PENDING_APPROVAL').length : 0) +
    (can(userId, clubId, 'EVT-13')
      ? db.eventCoHosts.filter((coHost) => {
          const event = db.events.find((candidate) => candidate.id === coHost.eventId)
          return coHost.clubId === clubId && coHost.status === 'SENT' && event !== undefined && EVENT_STAFF_ACTIVE.includes(event.status)
        }).length
      : 0)
  const tasks = db.tasks.filter(
    (task) => task.clubId === clubId && ((task.ownerId === userId && task.status === 'ASSIGNED') || (task.assignerId === userId && task.status === 'PENDING_REVIEW')),
  ).length
  const finance =
    db.transactions.filter((transaction) => {
      if (transaction.clubId !== clubId) return false
      const actions = transactionActions(userId, transaction)
      return actions.includes('APPROVE') || actions.includes('POST')
    }).length +
    db.advances.filter((advance) => {
      if (advance.clubId !== clubId) return false
      const actions = advanceActions(userId, advance)
      return actions.includes('APPROVE') || actions.includes('DISBURSE') || actions.includes('DECIDE_LINES')
    }).length
  const assets = db.assetLoans.filter((loan) => loan.clubId === clubId && loanActions(loan, userId).includes('APPROVE')).length
  const sessions = db.absenceRequests.filter((request) => {
    if (request.status !== 'PENDING') return false
    const session = db.sessions.find((candidate) => candidate.id === request.sessionId)
    return session !== undefined && session.clubId === clubId && session.cancelledAt === null && !sessionClosed(session.id) && managesSession(userId, session)
  }).length
  const recruitments = can(userId, clubId, 'REC-04')
    ? db.applications.filter((application) => {
        const recruitment = db.recruitments.find((candidate) => candidate.id === application.recruitmentId)
        if (!recruitment || recruitment.clubId !== clubId || application.status !== 'SUBMITTED') return false
        const status = recruitmentStatusOf(recruitment)
        return status === 'OPEN' || status === 'REVIEWING'
      }).length
    : 0
  const terms = db.handovers
    .filter((handover) => handover.clubId === clubId && handover.status === 'OPEN' && isEligibleBoardAppointee(userId, handover))
    .reduce((sum, handover) => sum + db.handoverItems.filter((item) => item.handoverId === handover.id && item.status === 'PENDING').length, 0)
  return { members, events, sessions, tasks, assets, finance, recruitments, terms }
}

const sum = (counts: Record<ClubCountKey, number>) => Object.values(counts).reduce((total, value) => total + value, 0)

export function navCountsOf(userId: string, clubId: string | null): NavCounts {
  const zero = Object.fromEntries(NAV_COUNT_KEYS.map((key) => [key, 0])) as Record<NavCountKey, number>
  const current = clubId && canAccessClub(userId, clubId) ? clubCounts(userId, clubId) : null
  const myTasks = db.tasks.filter((task) => task.ownerId === userId && task.status === 'ASSIGNED' && canAccessClub(userId, task.clubId)).length
  const clubs = db.clubs
    .filter((club) => canAccessClub(userId, club.id))
    .map((club) => ({ clubId: club.id, total: club.id === clubId && current ? sum(current) : sum(clubCounts(userId, club.id)) }))
    .filter((club) => club.total > 0)
  return { items: { ...zero, ...current, myTasks }, clubs }
}
