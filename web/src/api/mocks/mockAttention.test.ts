import { describe, expect, it } from 'vitest'
import { ApiError } from '@/api/apiError'
import { httpClient, type QueryParams } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type { NavCounts } from '@/features/account/model/navCountTypes'
import type { AssetLoan } from '@/features/asset/model/assetTypes'
import type { AbsenceRequestRow, SessionSummary } from '@/features/attendance/model/sessionTypes'
import type { EventSummary, SharedEvent } from '@/features/event/model/eventTypes'
import type { AdvanceSummary } from '@/features/finance/model/advanceTypes'
import type { FundDetail, FundSummary, TransactionSummary } from '@/features/finance/model/financeTypes'
import type { BacklogItem } from '@/features/member/model/backlogTypes'
import type { JoinRequest, LeaveRequest } from '@/features/member/model/memberTypes'
import type { ApplicationSummary, RecruitmentSummary } from '@/features/recruitment/model/recruitmentTypes'
import type { TaskSummary } from '@/features/task/model/taskTypes'
import type { Handover, HandoverItem } from '@/features/term/model/handoverTypes'
import { memberRepository } from '@/features/member/model/memberRepository'
import type { Term, TermListItem } from '@/features/term/model/termTypes'
import { termRepository } from '@/features/term/model/termRepository'
import { signInAs } from '@/testUtils'
import { db } from './db'
import { demoAccounts } from './demoAccounts'
import { canAccessClub } from './mockMembers'
import { vnDate } from './mockTime'

const ALL = { size: 200 }

async function readOr<T>(path: string, fallback: T, query: QueryParams = ALL): Promise<T> {
  try {
    return await httpClient.get<T>(path, { query })
  } catch (error) {
    if (error instanceof ApiError && error.status === 403) return fallback
    throw error
  }
}

const emptyPage = <T>(): Page<T> => ({ content: [], page: 0, size: 0, totalElements: 0, totalPages: 0 })
const flagged = (rows: Array<{ actionRequired: boolean }>) => rows.filter((row) => row.actionRequired).length
const total = (rows: Array<{ actionCount: number }>) => rows.reduce((sum, row) => sum + row.actionCount, 0)

async function listedCounts(clubId: string) {
  const base = `/clubs/${clubId}`
  const joinRequests = flagged((await readOr(`${base}/join-requests`, emptyPage<JoinRequest>())).content)
  const leaveRequests = flagged((await readOr(`${base}/leave-requests`, emptyPage<LeaveRequest>())).content)
  const backlog = flagged((await readOr(`${base}/backlog-items`, emptyPage<BacklogItem>())).content)
  const eventApprovals = flagged((await readOr(`${base}/events`, emptyPage<EventSummary>())).content)
  const coHostInvites = flagged(await readOr<SharedEvent[]>(`${base}/co-host-invitations`, []))
  const tasks = flagged((await readOr(`${base}/tasks`, emptyPage<TaskSummary>())).content)
  const loans = flagged((await readOr(`${base}/asset-loans`, emptyPage<AssetLoan>())).content)

  const sessions = [
    ...(await readOr(`${base}/sessions`, emptyPage<SessionSummary>())).content,
    ...(await readOr(`${base}/sessions`, emptyPage<SessionSummary>(), { ...ALL, when: 'PAST' })).content,
  ]
  for (const session of sessions.filter((row) => row.actionCount > 0)) {
    const rows = await readOr<AbsenceRequestRow[]>(`${base}/sessions/${session.id}/absence-requests`, [])
    expect(flagged(rows), `đơn xin vắng của ${session.id}`).toBe(session.actionCount)
  }

  const recruitments = (await readOr(`${base}/recruitments`, emptyPage<RecruitmentSummary>())).content
  expect(recruitments.every((row) => row.actionCount !== null), 'Mock có nguồn đơn đầy đủ phải trả số lượng thực tế').toBe(true)
  for (const recruitment of recruitments.filter((row) => row.actionCount !== null && row.actionCount > 0)) {
    const rows = (await readOr(`${base}/recruitments/${recruitment.id}/applications`, emptyPage<ApplicationSummary>())).content
    expect(flagged(rows), `đơn ứng tuyển của ${recruitment.id}`).toBe(recruitment.actionCount)
  }

  const funds = (await readOr(`${base}/funds`, emptyPage<FundSummary>())).content
  for (const fund of funds.filter((row) => row.actionCount > 0)) {
    const detail = await httpClient.get<FundDetail>(`${base}/funds/${fund.id}`)
    expect(detail.actionCounts.requests + detail.actionCounts.advances, `quỹ ${fund.id}`).toBe(fund.actionCount)
    const transactions = (await readOr(`${base}/transactions`, emptyPage<TransactionSummary>(), { ...ALL, fundId: fund.id })).content
    expect(flagged(transactions.filter((row) => row.fundId === fund.id)), `khoản chi của ${fund.id}`).toBe(detail.actionCounts.requests)
    const advances = (await readOr(`${base}/advances`, emptyPage<AdvanceSummary>(), { ...ALL, fundId: fund.id })).content
    expect(flagged(advances), `tạm ứng của ${fund.id}`).toBe(detail.actionCounts.advances)
  }

  let terms = 0
  const handingOverTerm = (await readOr<TermListItem[]>(`${base}/terms`, [])).find((term) => term.status === 'HANDING_OVER')
  const handoverId = handingOverTerm ? (await httpClient.get<Term>(`${base}/terms/${handingOverTerm.id}`)).handoverId : null
  if (handoverId) {
    const handover = await readOr<Handover | null>(`${base}/handovers/${handoverId}`, null)
    const items = (await readOr(`${base}/handovers/${handoverId}/items`, emptyPage<HandoverItem>())).content
    terms = handover?.actionCounts.total ?? 0
    expect(flagged(items), `mục bàn giao ${handoverId}`).toBe(terms)
    for (const [kind, count] of Object.entries(handover?.actionCounts.byKind ?? {})) {
      expect(flagged(items.filter((item) => item.kind === kind)), `mục ${kind}`).toBe(count)
    }
  }

  return {
    detail: {
      joinRequests,
      leaveRequests,
      backlog,
      eventApprovals,
      coHostInvites,
      loans,
      generalFund: total(funds.filter((fund) => fund.kind === 'GENERAL')),
      eventFunds: total(funds.filter((fund) => fund.kind === 'EVENT')),
    },
    items: {
      members: joinRequests + leaveRequests + backlog,
      events: eventApprovals + coHostInvites,
      sessions: total(sessions),
      tasks,
      assets: loans,
      finance: total(funds),
      recruitments: recruitments.reduce((sum, row) => sum + (row.actionCount ?? 0), 0),
      terms,
    },
  }
}

const userIdOf = (email: string) => db.users.find((user) => user.email === email)?.id ?? ''

async function expectMatchingCounts(userId: string, clubId: string): Promise<NavCounts> {
  signInAs(userId)
  const listed = await listedCounts(clubId)
  const counts = await httpClient.get<NavCounts>('/me/nav-counts', { query: { clubId } })
  expect(counts.detail, clubId).toEqual(listed.detail)
  expect(counts.items, clubId).toMatchObject(listed.items)
  return counts
}

describe('chấm đỏ khớp số trên menu', () => {
  it.each(demoAccounts.map((account) => [account.email]))('%s: mục có cờ cần xử lý bằng số trên menu', async (email) => {
    const userId = userIdOf(email)
    for (const club of db.clubs.filter((candidate) => canAccessClub(userId, candidate.id))) {
      await expectMatchingCounts(userId, club.id)
    }
    signInAs(userId)
    const myTasks = (await httpClient.get<Page<TaskSummary>>('/me/tasks', { query: ALL })).content
    expect(flagged(myTasks)).toBe((await httpClient.get<NavCounts>('/me/nav-counts')).items.myTasks)
  })

  it('tồn đọng sau khi đưa thành viên ra khỏi CLB có chấm ở từng mục', async () => {
    signInAs('u-anh')
    const membership = db.memberships.find((candidate) => candidate.userId === 'u-long' && candidate.clubId === 'c-guitar' && candidate.status !== 'LEFT')
    if (!membership) throw new Error('missing membership')
    await memberRepository.transition('c-guitar', membership.id, { action: 'REMOVE', reason: 'Vi phạm nội quy nhiều lần.', version: membership.version })
    const counts = await expectMatchingCounts('u-anh', 'c-guitar')
    expect(counts.detail.backlog).toBeGreaterThan(0)
  })

  it('mục bàn giao chờ xác nhận có chấm với người được bầu vào ban chủ nhiệm', async () => {
    signInAs('u-anh')
    const next = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ 2027–2028', startOn: vnDate(301), endOn: vnDate(665) })
    const started = await termRepository.startHandover('c-guitar', { fromTermId: 't-guitar-2026', toTermId: next.id })
    await termRepository.saveAppointments('c-guitar', started.id, { appointments: [{ role: 'PRESIDENT', departmentId: null, userId: 'u-linh' }], version: started.version })
    const counts = await expectMatchingCounts('u-linh', 'c-guitar')
    expect(counts.items.terms).toBeGreaterThan(0)
    expect((await expectMatchingCounts('u-ha', 'c-guitar')).items.terms).toBe(0)
  })
})
