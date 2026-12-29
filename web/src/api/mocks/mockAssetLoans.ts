import type { AssetLoan, LoanAction, LoanBlocker, LoanPriority, LoanProgram } from '@/features/asset/model/assetTypes'
import type { ResignBlocker } from '@/features/member/model/memberTypes'
import { db } from './db'
import type { DbAssetLoan } from './seed/assetSeed'
import { approvalConflicts, planPending } from './assetLoanSchedule'
import { holdersOf } from './mockAccess'
import { loanNeedsAction } from './mockAttention'
import { heldLoansOf, isLoanOverdue, managesAssets, pendingLoansOf } from './mockAssets'
import { personRef } from './mockMembers'
import { assetLoanTarget, notify } from './mockNotifications'
import { registerJob, SYSTEM_ACTOR } from './mockSchedule'
import { nowIso, vnToday } from './mockTime'

export function loanActions(loan: DbAssetLoan, viewerId: string): LoanAction[] {
  if (loan.status === 'PENDING') return [...(managesAssets(viewerId, loan.clubId, 'AST-02') ? (['APPROVE', 'REJECT'] as const) : []), ...(loan.borrowerId === viewerId ? (['WITHDRAW'] as const) : [])]
  return loan.status === 'ON_LOAN' && managesAssets(viewerId, loan.clubId, 'AST-03') ? ['RECEIVE_RETURN'] : []
}

export const programOf = (loan: DbAssetLoan): LoanProgram | null => (loan.programType && loan.programId ? { type: loan.programType, id: loan.programId, name: loan.programName ?? '' } : null)

const goodOf = (assetId: string) => db.assets.find((asset) => asset.id === assetId)?.quantities.good ?? 0

function blockerOf(id: string): LoanBlocker | null {
  const loan = db.assetLoans.find((candidate) => candidate.id === id)
  return loan ? { id: loan.id, borrower: { id: loan.borrowerId, fullName: loan.borrowerName }, quantity: loan.quantity, borrowOn: loan.borrowOn, dueOn: loan.dueOn, status: loan.status, program: programOf(loan) } : null
}

const blockersOf = (ids: readonly string[]) => ids.map(blockerOf).filter((blocker) => blocker !== null)

export function loanPriority(loan: DbAssetLoan, today = vnToday()): LoanPriority | null {
  if (loan.status !== 'PENDING') return null
  const plan = planPending(goodOf(loan.assetId), heldLoansOf(loan.assetId), pendingLoansOf(loan.assetId), today).get(loan.id)
  return plan ? { rank: plan.rank, total: plan.total, enough: plan.enough, blockers: blockersOf(plan.blockers) } : null
}

export function loanApproveConflicts(loan: DbAssetLoan, today = vnToday()): LoanBlocker[] {
  if (loan.status !== 'PENDING') return []
  return blockersOf(approvalConflicts(goodOf(loan.assetId), heldLoansOf(loan.assetId), pendingLoansOf(loan.assetId), loan.id, today))
}

export function toAssetLoan(loan: DbAssetLoan, viewerId: string): AssetLoan {
  const approver = loan.status === 'PENDING' && managesAssets(viewerId, loan.clubId, 'AST-02')
  const manager = managesAssets(viewerId, loan.clubId, 'AST-04')
  return {
    id: loan.id,
    asset: { id: loan.assetId, name: loan.assetName },
    borrower: { id: loan.borrowerId, fullName: loan.borrowerName },
    borrowerDepartment: loan.borrowerDepartment,
    program: programOf(loan),
    quantity: loan.quantity,
    purpose: loan.purpose,
    borrowOn: loan.borrowOn,
    dueOn: loan.dueOn,
    status: loan.status,
    overdue: isLoanOverdue(loan),
    awaitingPickup: loan.status === 'ON_LOAN' && loan.borrowOn > vnToday(),
    requestedAt: loan.requestedAt,
    decidedBy: loan.decidedBy ? personRef(loan.decidedBy) : null,
    decidedAt: loan.decidedAt,
    rejectReason: loan.rejectReason,
    returnedAt: loan.returnedAt,
    returnedBy: loan.returnedBy ? personRef(loan.returnedBy) : null,
    returned: loan.returned,
    returnNote: loan.returnNote,
    withdrawnAt: loan.withdrawnAt,
    priority: approver ? loanPriority(loan) : null,
    approveConflicts: approver ? loanApproveConflicts(loan) : [],
    incidentCount: manager ? db.assetIncidents.filter((incident) => incident.loanId === loan.id).length : 0,
    actionRequired: loanNeedsAction(loanActions(loan, viewerId)),
    allowedActions: loanActions(loan, viewerId),
    version: loan.version,
  }
}

/** BR-MEM-03: tài sản đang mượn chưa trả chặn tự xin rời. */
export function assetLoanResignBlockers(userId: string, clubId: string): ResignBlocker[] {
  return db.assetLoans
    .filter((loan) => loan.clubId === clubId && loan.borrowerId === userId && loan.status === 'ON_LOAN')
    .map((loan) => ({ kind: 'ASSET_LOAN', refId: loan.id, clubId, title: `${loan.quantity} ${loan.assetName}` }))
}

/** Người nhận tin về tài sản: những người đang có quyền Quản lý tài sản. */
export const assetManagersOf = (clubId: string) => holdersOf(clubId, 'AST-02')

/** Thứ tự danh sách: chờ duyệt trước, rồi đang mượn quá hạn, đang mượn, còn lại mới nhất trước. */
export function loanSortKey(loan: DbAssetLoan): number {
  if (loan.status === 'PENDING') return 0
  if (isLoanOverdue(loan)) return 1
  return loan.status === 'ON_LOAN' ? 2 : 3
}

/** FR-AST-04: nhắc quá hạn trả một lần cho người mượn và người quản lý tài sản. */
export function runLoanDeadlines(): void {
  const today = vnToday()
  for (const loan of db.assetLoans) {
    if (loan.overdueNotifiedAt || !isLoanOverdue(loan, today)) continue
    loan.overdueNotifiedAt = nowIso()
    const target = assetLoanTarget(loan.clubId, loan.id)
    notify([loan.borrowerId], { clubId: loan.clubId, category: 'ASSET', title: `Đã quá hạn trả ${loan.quantity} ${loan.assetName}`, body: 'Hãy trả tài sản cho CLB sớm nhất có thể.', target, actorId: SYSTEM_ACTOR })
    notify(assetManagersOf(loan.clubId).filter((userId) => userId !== loan.borrowerId), {
      clubId: loan.clubId,
      category: 'ASSET',
      title: `${loan.borrowerName} quá hạn trả ${loan.quantity} ${loan.assetName}`,
      body: `Hạn trả là ngày ${loan.dueOn.split('-').toReversed().join('/')}.`,
      target,
      actorId: SYSTEM_ACTOR,
    })
  }
}

registerJob('assetLoanDeadlines', runLoanDeadlines)
