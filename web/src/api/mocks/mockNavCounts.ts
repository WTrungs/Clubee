import { NAV_COUNT_DETAIL_KEYS, NAV_COUNT_KEYS, type NavCountDetailKey, type NavCountKey, type NavCounts } from '@/features/account/model/navCountTypes'
import { db } from './db'
import { loanActions } from './mockAssetLoans'
import {
  absenceNeedsAction,
  applicationNeedsAction,
  backlogNeedsAction,
  coHostInviteNeedsAction,
  eventApprovalNeedsAction,
  handoverItemNeedsAction,
  joinRequestNeedsAction,
  leaveRequestNeedsAction,
  loanNeedsAction,
  myTaskNeedsAction,
  taskNeedsAction,
} from './mockAttention'
import { canAccessClub } from './mockMembers'
import { fundActionCounts } from './handlers/financeHandlers'

type ClubCountKey = Exclude<NavCountKey, 'myTasks'>

interface ClubCounts {
  items: Record<ClubCountKey, number>
  detail: Record<NavCountDetailKey, number>
}

const countOf = <T>(rows: readonly T[], matches: (row: T) => boolean) => rows.filter(matches).length

function clubCounts(userId: string, clubId: string): ClubCounts {
  const inClub = <T extends { clubId: string }>(rows: readonly T[], matches: (row: T) => boolean) => countOf(rows, (row) => row.clubId === clubId && matches(row))
  const fundTotals = db.funds
    .filter((fund) => fund.clubId === clubId)
    .map((fund) => {
      const counts = fundActionCounts(userId, fund)
      return { kind: fund.kind, total: counts.requests + counts.advances }
    })
  const fundSum = (kind: 'GENERAL' | 'EVENT') => fundTotals.filter((fund) => fund.kind === kind).reduce((sum, fund) => sum + fund.total, 0)
  const detail: Record<NavCountDetailKey, number> = {
    joinRequests: inClub(db.memberships, (membership) => joinRequestNeedsAction(userId, membership)),
    leaveRequests: inClub(db.leaveRequests, (request) => leaveRequestNeedsAction(userId, request)),
    backlog: inClub(db.backlogItems, (item) => backlogNeedsAction(userId, item)),
    eventApprovals: inClub(db.events, (event) => eventApprovalNeedsAction(userId, event)),
    coHostInvites: inClub(db.eventCoHosts, (coHost) => coHostInviteNeedsAction(userId, coHost)),
    loans: inClub(db.assetLoans, (loan) => loanNeedsAction(loanActions(loan, userId))),
    generalFund: fundSum('GENERAL'),
    eventFunds: fundSum('EVENT'),
  }
  const sessions = countOf(db.absenceRequests, (request) => db.sessions.some((session) => session.id === request.sessionId && session.clubId === clubId) && absenceNeedsAction(userId, request))
  const recruitments = countOf(
    db.applications,
    (application) => db.recruitments.some((recruitment) => recruitment.id === application.recruitmentId && recruitment.clubId === clubId) && applicationNeedsAction(userId, application),
  )
  const terms = countOf(db.handoverItems, (item) => db.handovers.some((handover) => handover.id === item.handoverId && handover.clubId === clubId) && handoverItemNeedsAction(userId, item))
  const items: Record<ClubCountKey, number> = {
    members: detail.joinRequests + detail.leaveRequests + detail.backlog,
    events: detail.eventApprovals + detail.coHostInvites,
    sessions,
    tasks: inClub(db.tasks, (task) => taskNeedsAction(userId, task)),
    assets: detail.loans,
    finance: detail.generalFund + detail.eventFunds,
    recruitments,
    terms,
  }
  return { items, detail }
}

const sum = (counts: Record<ClubCountKey, number>) => Object.values(counts).reduce((total, value) => total + value, 0)

const zeroOf = <K extends string>(keys: readonly K[]) => Object.fromEntries(keys.map((key) => [key, 0])) as Record<K, number>

export function navCountsOf(userId: string, clubId: string | null): NavCounts {
  const current = clubId && canAccessClub(userId, clubId) ? clubCounts(userId, clubId) : null
  const myTasks = countOf(db.tasks, (task) => myTaskNeedsAction(userId, task) && canAccessClub(userId, task.clubId))
  const clubs = db.clubs
    .filter((club) => canAccessClub(userId, club.id))
    .map((club) => ({ clubId: club.id, total: sum(club.id === clubId && current ? current.items : clubCounts(userId, club.id).items) }))
    .filter((club) => club.total > 0)
  return {
    items: { ...zeroOf(NAV_COUNT_KEYS), ...current?.items, myTasks },
    detail: { ...zeroOf(NAV_COUNT_DETAIL_KEYS), ...current?.detail },
    clubs,
  }
}
