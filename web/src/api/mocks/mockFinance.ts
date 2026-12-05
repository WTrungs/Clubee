import type { TransactionFlow, TransactionStatus } from '@/features/finance/model/financeTypes'
import { transactionAuditLabel } from './auditLabels'
import { db, type DbFund, type DbTransaction } from './db'
import { can, canAnywhere, holdersOf, type AccessScope } from './mockAccess'
import { audit } from './mockAudit'
import { newId } from './mockHttp'
import { canAccessClub } from './mockMembers'
import { DEPARTMENT_ROLES, positionsIn } from './mockPermissions'
import { isCoHostBoard, isEventLead, isEventStaff } from './mockStaffEvents'
import { nowIso } from './mockTime'
import { eventFundId, generalFundId } from './seed/financeSeed'

/** Khoản chưa xong: còn chờ duyệt hoặc đã duyệt mà chưa ghi sổ. */
export const PENDING_STATUSES: DbTransaction['status'][] = ['PROPOSED', 'APPROVED']

export type NewTransactionFields = Pick<DbTransaction, 'clubId' | 'fundId' | 'type' | 'direction' | 'amount' | 'category' | 'description' | 'proposerId' | 'attachmentIds'> &
  Partial<DbTransaction>

/** Tạo giao dịch (mặc định Đề xuất) và ghi nhật ký, vì mọi giao dịch quỹ đều phải có dấu vết (BR-DATA-03). */
export function recordTransaction(fields: NewTransactionFields, actorId: string): DbTransaction {
  const transaction: DbTransaction = {
    id: newId('tx'),
    occurredOn: null,
    status: 'PROPOSED',
    approverId: null,
    posterId: null,
    originalId: null,
    targetFundId: null,
    rejectionReason: null,
    createdAt: nowIso(),
    decidedAt: null,
    postedAt: null,
    cancelledBy: null,
    cancelledAt: null,
    cancellationReason: null,
    version: 1,
    ...fields,
  }
  db.transactions.push(transaction)
  audit({
    actorId,
    clubId: transaction.clubId,
    action: 'CREATE_TRANSACTION',
    objectType: 'TRANSACTION',
    objectId: transaction.id,
    objectLabel: transactionAuditLabel(db, transaction),
    before: null,
    after: { status: transaction.status, amount: transaction.amount },
    reason: null,
  })
  return transaction
}

/** Ghi nhật ký một lần đổi trạng thái giao dịch: duyệt, từ chối, rút, ghi sổ, hủy. */
export function logTransactionChange(transaction: DbTransaction, fromStatus: TransactionStatus, actorId: string, reason: string | null): void {
  if (fromStatus === transaction.status) return
  audit({
    actorId,
    clubId: transaction.clubId,
    action: 'CHANGE_TRANSACTION_STATUS',
    objectType: 'TRANSACTION',
    objectId: transaction.id,
    objectLabel: transactionAuditLabel(db, transaction),
    before: { status: fromStatus },
    after: { status: transaction.status },
    reason,
  })
}

/** Số dư bằng tiền vào trừ tiền ra của các giao dịch Đã ghi sổ, tính lại mỗi lần đọc (BR-FIN-02). */
export function fundBalance(fundId: string): number {
  let balance = 0
  for (const transaction of db.transactions) {
    if (transaction.status !== 'POSTED') continue
    if (transaction.fundId === fundId) balance += transaction.direction === 'IN' ? transaction.amount : -transaction.amount
    else if (transaction.targetFundId === fundId) balance += transaction.amount
  }
  return balance
}

/** Chiều tiền nhìn từ một quỹ: giao dịch chuyển quỹ là tiền vào với quỹ nhận. */
export function flowFor(transaction: DbTransaction, fundId?: string): TransactionFlow {
  return fundId !== undefined && transaction.targetFundId === fundId ? 'IN' : transaction.direction
}

export function pendingCountOf(fundId: string): number {
  return db.transactions.filter((transaction) => transaction.fundId === fundId && PENDING_STATUSES.includes(transaction.status)).length
}

/** Mỗi CLB có đúng một Quỹ chung, tạo cùng CLB. */
export function createGeneralFund(clubId: string): DbFund {
  const fund: DbFund = {
    id: generalFundId(clubId),
    clubId,
    kind: 'GENERAL',
    eventId: null,
    status: 'OPEN',
    createdAt: nowIso(),
    settledAt: null,
    settledBy: null,
    version: 1,
  }
  db.funds.push(fund)
  return fund
}

export function eventFundOf(eventId: string): DbFund | undefined {
  return db.funds.find((fund) => fund.eventId === eventId)
}

/** Quỹ sự kiện có từ khi sự kiện sang Đã duyệt; gọi lại thì trả quỹ sẵn có. */
export function ensureEventFund(eventId: string, clubId: string): DbFund {
  const existing = eventFundOf(eventId)
  if (existing) return existing
  const fund: DbFund = {
    id: eventFundId(eventId),
    clubId,
    kind: 'EVENT',
    eventId,
    status: 'OPEN',
    createdAt: nowIso(),
    settledAt: null,
    settledBy: null,
    version: 1,
  }
  db.funds.push(fund)
  return fund
}

export function eventOfFund(fund: DbFund) {
  return fund.eventId ? db.events.find((event) => event.id === fund.eventId) : undefined
}

export const refundOnly = (fund: DbFund) => fund.kind === 'EVENT' && fund.status === 'OPEN' && eventOfFund(fund)?.status === 'CANCELLED'

export function fundName(fund: DbFund): string {
  return fund.kind === 'GENERAL' ? 'Quỹ chung' : `Quỹ ${eventOfFund(fund)?.name ?? 'sự kiện'}`
}

/** Phạm vi của quỹ: Quỹ chung thuộc cả CLB, quỹ sự kiện thuộc sự kiện đó (SRS 3.1). */
export function fundScope(fund: Pick<DbFund, 'kind' | 'eventId'>): AccessScope {
  return fund.kind === 'EVENT' && fund.eventId ? { type: 'EVENT', id: fund.eventId } : { type: 'CLUB' }
}

export type FinanceCode = `FIN-${string}`

export const approvalCodeOf = (transaction: Pick<DbTransaction, 'type' | 'direction'>): FinanceCode =>
  transaction.type === 'ADJUSTMENT' && transaction.direction === 'OUT' ? 'FIN-06' : 'FIN-04'

/** Ghi thu, ghi sổ chi, điều chỉnh, quyết toán; mặc định chỉ Thủ quỹ (SRS 3.2). */
export function keepsLedger(userId: string, clubId: string, code: FinanceCode): boolean {
  return can(userId, clubId, code)
}

/** Duyệt, từ chối khoản chi và điều chỉnh giảm ở quỹ này; người đề xuất không tự duyệt được (BR-ACL-01, kiểm ở handler). */
export function canApproveIn(userId: string, fund: DbFund, code: FinanceCode = 'FIN-04'): boolean {
  return can(userId, fund.clubId, code, fundScope(fund))
}

/** Người nhận thông báo khoản cần duyệt ở quỹ này. */
export function approversOf(fund: DbFund, code: FinanceCode = 'FIN-04'): string[] {
  return holdersOf(fund.clubId, code, fundScope(fund))
}

/** Người nhận thông báo khoản chờ ghi sổ. */
export function ledgerKeepersOf(clubId: string, code: FinanceCode = 'FIN-03'): string[] {
  return holdersOf(clubId, code)
}

/** Trưởng ban, Phó ban đang giữ chức ở CLB (được đề xuất chi từ Quỹ chung, FR-FIN-02). */
export function isDepartmentLead(userId: string, clubId: string): boolean {
  return positionsIn(userId, clubId).some((position) => position.role === 'DEPARTMENT_HEAD' || position.role === 'DEPARTMENT_VICE_HEAD')
}

/** Quỹ chung: mọi thành viên; quỹ sự kiện: ban chủ nhiệm và BTC của sự kiện (SRS 3.5), ban chủ nhiệm CLB đồng tổ chức chỉ xem (FR-EVT-09). */
export function canViewFund(userId: string, fund: DbFund): boolean {
  if (fund.kind === 'GENERAL') return canAccessClub(userId, fund.clubId)
  if (can(userId, fund.clubId, 'FIN-15')) return true
  const event = eventOfFund(fund)
  return event !== undefined && (isEventLead(userId, event) || isEventStaff(userId, event) || isCoHostBoard(userId, event))
}

/** Xem được mọi khoản chưa ghi sổ của quỹ: ban chủ nhiệm, và Trưởng BTC với quỹ sự kiện của mình. */
export function canViewRequests(userId: string, fund: DbFund): boolean {
  if (can(userId, fund.clubId, 'FIN-15')) return true
  const event = eventOfFund(fund)
  return event !== undefined && isEventLead(userId, event)
}

/** Người được biết có CLB này: thành viên, hoặc BTC của một sự kiện còn hoạt động (CTV, CLB đồng tổ chức). */
export function canReachClubFinance(userId: string, clubId: string): boolean {
  return canAccessClub(userId, clubId) || db.funds.some((fund) => fund.clubId === clubId && fund.kind === 'EVENT' && canViewFund(userId, fund))
}

/** Giao dịch Đã ghi sổ: ai xem được quỹ (một trong hai quỹ với chuyển quỹ); khoản chưa ghi sổ: ban chủ nhiệm, người tạo, Trưởng BTC của quỹ sự kiện đó. */
export function canViewTransaction(userId: string, transaction: DbTransaction): boolean {
  const fund = db.funds.find((candidate) => candidate.id === transaction.fundId)
  if (!fund) return false
  if (transaction.status === 'POSTED') {
    const target = transaction.targetFundId ? db.funds.find((candidate) => candidate.id === transaction.targetFundId) : undefined
    return canViewFund(userId, fund) || (target !== undefined && canViewFund(userId, target))
  }
  if (canViewRequests(userId, fund)) return true
  return transaction.proposerId === userId && canAccessClub(userId, fund.clubId)
}

/** FR-FIN-02 theo mặc định: ban chủ nhiệm ở mọi quỹ, Trưởng ban và Phó ban ở Quỹ chung, Trưởng BTC ở quỹ sự kiện của mình. */
export function canProposeIn(userId: string, fund: DbFund, code: FinanceCode = 'FIN-01'): boolean {
  // Quỹ chung không thuộc ban nào, nên Trưởng ban, Phó ban có quyền đề xuất ở ban mình thì đề xuất được từ Quỹ chung.
  if (fund.kind === 'GENERAL') return can(userId, fund.clubId, code) || canAnywhere(userId, fund.clubId, code, DEPARTMENT_ROLES)
  return can(userId, fund.clubId, code, fundScope(fund))
}

/** Ai có thể tạo giao dịch ở CLB, hoặc đang giữ tiền tạm ứng cần nộp chứng từ quyết toán (FR-FIN-08), thì được tải chứng từ lên trước. */
export function canUploadVoucher(userId: string, clubId: string): boolean {
  // Liệt kê lại trạng thái giữ tiền thay vì dùng `HELD_STATUSES`: mockAdvances đã import file này, import ngược sẽ thành vòng.
  const holdsAdvance = db.advances.some(
    (advance) => advance.clubId === clubId && advance.requesterId === userId && (advance.status === 'DISBURSED' || advance.status === 'PARTIALLY_SETTLED'),
  )
  return (['FIN-02', 'FIN-03', 'FIN-05'] as const).some((code) => can(userId, clubId, code)) || canAnywhere(userId, clubId, 'FIN-01') || canAnywhere(userId, clubId, 'FIN-07') || (holdsAdvance && canAccessClub(userId, clubId))
}
