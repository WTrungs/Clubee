import { http, HttpResponse } from 'msw'
import type { FieldError } from '@/api/apiError'
import type { FileRef } from '@/api/commonTypes'
import type { EventStatus } from '@/features/event/model/eventTypes'
import {
  EXPENSE_CATEGORIES,
  INCOME_CATEGORIES,
  type CreateTransactionRequest,
  type FundAction,
  type FundDetail,
  type FundSummary,
  type TransactionAction,
  type TransactionDetail,
  type TransactionRef,
  type TransactionStatus,
  type TransactionSummary,
  type TransactionTransitionRequest,
  type FundTransitionRequest,
  type SettleShare,
} from '@/features/finance/model/financeTypes'
import { formatMoney } from '@/shared/format/formatMoney'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { validateUploadFile } from '@/shared/lib/validateUploadFile'
import { db, type DbFund, type DbTransaction } from '../db'
import { forbidden, can } from '../mockAccess'
import {
  approvalCodeOf,
  approversOf,
  canApproveIn,
  canProposeIn,
  canReachClubFinance,
  canUploadVoucher,
  canViewFund,
  canViewRequests,
  canViewTransaction,
  eventOfFund,
  flowFor,
  fundBalance,
  fundName,
  isDepartmentLead,
  keepsLedger,
  ledgerKeepersOf,
  logTransactionChange,
  pendingCountOf,
  recordTransaction,
  refundOnly,
  type NewTransactionFields,
} from '../mockFinance'
import { API, currentUser, matchesKeyword, networkDelay, newId, paginate, problem, writer } from '../mockHttp'
import { personRef } from '../mockMembers'
import { financeTarget, notify, sharedEventsTarget } from '../mockNotifications'
import { advanceActions, canListAdvances, openAdvanceCountOf } from '../mockAdvances'
import { advanceNeedsAction, transactionNeedsAction } from '../mockAttention'
import { clubNameOf, coHostDeciders } from '../mockCoHosts'
import { isRealDate, nowIso, vnToday } from '../mockTime'
import { DEFAULT_RECEIPT_THRESHOLD, generalFundId } from '../seed/financeSeed'

const transactionStatusLabel: Record<TransactionStatus, string> = {
  PROPOSED: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  POSTED: 'Đã ghi sổ',
  REJECTED: 'Bị từ chối',
  WITHDRAWN: 'Đã rút',
  CANCELLED: 'Đã hủy',
}

const MAX_AMOUNT = 1_000_000_000
const MAX_ATTACHMENTS = 5
/** Lý do không xem được quỹ, theo loại quỹ (IF-01). */
const fundForbidden = (fund: DbFund) =>
  problem(403, fund.kind === 'GENERAL' ? 'Chỉ thành viên CLB xem được Quỹ chung.' : 'Chỉ ban chủ nhiệm và ban tổ chức sự kiện xem được quỹ sự kiện.', 'FORBIDDEN')

/** Lý do không xem được một giao dịch: theo quỹ nếu đã ghi sổ, theo người được xem khoản chưa ghi sổ nếu chưa (IF-01). */
function transactionForbidden(transaction: DbTransaction): Response {
  const fund = fundById(transaction.fundId)
  if (transaction.status === 'POSTED' && fund) return fundForbidden(fund)
  return problem(403, 'Khoản chưa ghi sổ chỉ ban chủ nhiệm, người đề xuất và Trưởng BTC của sự kiện xem được.', 'FORBIDDEN')
}

const fundById = (fundId: unknown) => db.funds.find((fund) => fund.id === fundId)
const nameOfFund = (fundId: string) => {
  const fund = fundById(fundId)
  return fund ? fundName(fund) : ''
}

function fundActions(userId: string, fund: DbFund): FundAction[] {
  const actions: FundAction[] = []
  const open = fund.status === 'OPEN'
  const proposer = canProposeIn(userId, fund)
  if (open && keepsLedger(userId, fund.clubId, 'FIN-02')) actions.push('RECORD_INCOME')
  if (open && proposer) actions.push('PROPOSE_EXPENSE')
  if (open && !refundOnly(fund) && canProposeIn(userId, fund, 'FIN-07')) actions.push('PROPOSE_ADVANCE')
  // Người đề xuất được thấy tab khoản chi để theo dõi khoản của mình.
  if (proposer || canProposeIn(userId, fund, 'FIN-07') || canViewRequests(userId, fund)) actions.push('VIEW_REQUESTS')
  if (canListAdvances(userId, fund)) actions.push('VIEW_ADVANCES')
  if (settleBlocker(fund) === null && keepsLedger(userId, fund.clubId, 'FIN-12')) actions.push('SETTLE')
  return actions
}

const SETTLEABLE_EVENT: EventStatus[] = ['ENDED', 'CANCELLED']

/** FR-FIN-11: lý do chưa quyết toán được quỹ (chưa xét người gọi); null khi đủ điều kiện. */
function settleBlocker(fund: DbFund): Response | null {
  const event = eventOfFund(fund)
  if (fund.kind !== 'EVENT' || !event) return problem(422, 'Chỉ quyết toán quỹ sự kiện; Quỹ chung không quyết toán.', 'INVALID_TRANSITION')
  if (fund.status !== 'OPEN') return problem(422, 'Quỹ đã quyết toán.', 'FUND_SETTLED')
  if (!SETTLEABLE_EVENT.includes(event.status)) return problem(422, 'Chỉ quyết toán khi sự kiện đã kết thúc hoặc đã hủy.', 'INVALID_TRANSITION')
  // Tạm ứng kiểm trước khoản chờ duyệt: chốt tạm ứng có thể sinh khoản chi bổ sung chờ duyệt (FR-FIN-08).
  const advances = openAdvanceCountOf(fund.id)
  if (advances > 0) {
    return problem(422, `Quỹ còn ${advances} tạm ứng chưa quyết toán xong; cần chốt hết tạm ứng trước khi quyết toán quỹ.`, 'FUND_HAS_OPEN_ADVANCES')
  }
  const pending = pendingCountOf(fund.id)
  if (pending > 0) {
    return problem(422, `Quỹ còn ${pending} khoản chờ duyệt hoặc chờ ghi sổ; cần xử lý xong trước khi quyết toán.`, 'FUND_HAS_PENDING')
  }
  return null
}

const SHARE_NOTE_MAX = 200

/** CLB đồng tổ chức đang Chấp nhận của sự kiện có quỹ này (FR-FIN-11). */
function coHostsOfFund(fund: DbFund): Array<{ id: string; name: string }> {
  if (fund.kind !== 'EVENT' || !fund.eventId) return []
  return db.eventCoHosts
    .filter((coHost) => coHost.eventId === fund.eventId && coHost.status === 'ACCEPTED')
    .map((coHost) => ({ id: coHost.clubId, name: clubNameOf(coHost.clubId) }))
}

/** Kiểm khoản chia: 400 theo ô khi sai từng dòng, 422 khi tổng vượt số dư (BR-FIN-08); null là hợp lệ. */
function shareProblem(fund: DbFund, shares: unknown): Response | null {
  if (shares === undefined) return null
  if (!Array.isArray(shares)) return problem(400, 'Khoản chia không hợp lệ.', 'VALIDATION', [{ field: 'shares', message: 'Danh sách khoản chia không hợp lệ.' }])
  const allowed = new Set(coHostsOfFund(fund).map((club) => club.id))
  const seen = new Set<string>()
  const errors: FieldError[] = []
  shares.forEach((raw: Partial<SettleShare>, index) => {
    const clubId = typeof raw?.clubId === 'string' ? raw.clubId : ''
    if (!allowed.has(clubId)) errors.push({ field: `shares[${index}].clubId`, message: 'Chỉ chia cho CLB đang đồng tổ chức sự kiện.' })
    else if (seen.has(clubId)) errors.push({ field: `shares[${index}].clubId`, message: 'Mỗi CLB chỉ một khoản chia.' })
    seen.add(clubId)
    if (typeof raw?.amount !== 'number' || !Number.isInteger(raw.amount) || raw.amount <= 0) {
      errors.push({ field: `shares[${index}].amount`, message: 'Số tiền chia là số nguyên dương (BR-FIN-04).' })
    }
    if (typeof raw?.note === 'string' && raw.note.trim().length > SHARE_NOTE_MAX) {
      errors.push({ field: `shares[${index}].note`, message: `Ghi chú tối đa ${SHARE_NOTE_MAX} ký tự.` })
    }
  })
  if (errors.length > 0) return problem(400, 'Khoản chia chưa hợp lệ.', 'VALIDATION', errors)
  const total = (shares as SettleShare[]).reduce((sum, share) => sum + share.amount, 0)
  const balance = fundBalance(fund.id)
  if (total > balance) {
    return problem(422, `Tổng khoản chia ${formatMoney(total)} vượt số dư quỹ ${formatMoney(balance)}.`, 'SHARE_EXCEEDS_BALANCE', [
      { field: 'shares', message: `Số dư còn ${formatMoney(balance)}.` },
    ])
  }
  return null
}

/**
 * Ghi các khoản chia cho CLB đồng tổ chức (khoản chi Đã ghi sổ, hạng mục hệ thống), rồi chuyển phần còn lại về Quỹ chung,
 * quỹ sang Đã quyết toán; quỹ vẫn thuộc CLB chủ trì (BR-FIN-07). Sự kiện giữ nguyên trạng thái, nút đóng mở theo quỹ (BR-EVT-05).
 */
function settleFund(fund: DbFund, userId: string, shares: SettleShare[]): void {
  const now = nowIso()
  const event = eventOfFund(fund)
  for (const share of shares) {
    const clubName = clubNameOf(share.clubId)
    const note = share.note.trim()
    newTransaction({
      clubId: fund.clubId,
      fundId: fund.id,
      type: 'EXPENSE',
      direction: 'OUT',
      amount: share.amount,
      category: 'CO_HOST_SHARE',
      description: `Chia cho ${clubName} khi quyết toán${note ? `: ${note}` : ''}`,
      proposerId: userId,
      attachmentIds: [],
      status: 'POSTED',
      posterId: userId,
      postedAt: now,
      occurredOn: vnToday(),
    })
    notify(coHostDeciders(share.clubId), {
      clubId: share.clubId,
      category: 'FINANCE',
      title: `${clubNameOf(fund.clubId)} chia ${formatMoney(share.amount)} cho CLB bạn khi quyết toán ${event?.name ?? fundName(fund)}`,
      body: note,
      target: sharedEventsTarget(share.clubId),
      actorId: userId,
    })
  }
  const balance = fundBalance(fund.id)
  if (balance > 0) {
    newTransaction({
      clubId: fund.clubId,
      fundId: fund.id,
      type: 'TRANSFER',
      direction: 'OUT',
      amount: balance,
      category: 'FUND_TRANSFER',
      description: `Quyết toán ${fundName(fund)}: chuyển số dư về Quỹ chung`,
      proposerId: userId,
      attachmentIds: [],
      targetFundId: generalFundId(fund.clubId),
      status: 'POSTED',
      posterId: userId,
      postedAt: now,
      occurredOn: vnToday(),
    })
  }
  Object.assign(fund, { status: 'SETTLED', settledAt: now, settledBy: userId, version: fund.version + 1 })
}

const receiptThresholdOf = (clubId: string) => db.clubs.find((club) => club.id === clubId)?.expenseReceiptThreshold ?? DEFAULT_RECEIPT_THRESHOLD

export function fundActionCounts(userId: string, fund: DbFund): FundDetail['actionCounts'] {
  return {
    requests: db.transactions.filter((transaction) => transaction.fundId === fund.id && transactionNeedsAction(transactionActions(userId, transaction))).length,
    advances: db.advances.filter((advance) => advance.fundId === fund.id && advanceNeedsAction(advanceActions(userId, advance))).length,
  }
}

function toFundSummary(fund: DbFund, userId: string): FundSummary {
  const event = eventOfFund(fund)
  const counts = fundActionCounts(userId, fund)
  return {
    id: fund.id,
    kind: fund.kind,
    name: fundName(fund),
    event: event ? { id: event.id, name: event.name, status: event.status } : null,
    status: fund.status,
    balance: fundBalance(fund.id),
    actionCount: counts.requests + counts.advances,
  }
}

function toFundDetail(fund: DbFund, userId: string): FundDetail {
  return {
    ...toFundSummary(fund, userId),
    receiptThreshold: receiptThresholdOf(fund.clubId),
    refundOnly: refundOnly(fund),
    pendingCount: canViewRequests(userId, fund) ? pendingCountOf(fund.id) : null,
    settledAt: fund.settledAt,
    settledBy: fund.settledBy ? personRef(fund.settledBy) : null,
    coHosts: coHostsOfFund(fund),
    advanceSettleDays: db.clubs.find((club) => club.id === fund.clubId)?.advanceSettleDays ?? 14,
    openAdvanceCount: canListAdvances(userId, fund) ? openAdvanceCountOf(fund.id) : null,
    actionCounts: fundActionCounts(userId, fund),
    allowedActions: fundActions(userId, fund),
    version: fund.version,
  }
}

function toSummary(transaction: DbTransaction, userId: string, perspectiveFundId?: string): TransactionSummary {
  return {
    id: transaction.id,
    fundId: transaction.fundId,
    fundName: nameOfFund(transaction.fundId),
    type: transaction.type,
    flow: flowFor(transaction, perspectiveFundId),
    amount: transaction.amount,
    category: transaction.category,
    description: transaction.description,
    occurredOn: transaction.occurredOn,
    status: transaction.status,
    proposer: personRef(transaction.proposerId),
    originalId: transaction.originalId,
    createdAt: transaction.createdAt,
    actionRequired: transactionNeedsAction(transactionActions(userId, transaction)),
  }
}

function toRef(transaction: DbTransaction): TransactionRef {
  return {
    id: transaction.id,
    type: transaction.type,
    flow: transaction.direction,
    amount: transaction.amount,
    description: transaction.description,
    status: transaction.status,
  }
}

function fileRefs(ids: string[]): FileRef[] {
  return ids.flatMap((id) => {
    const file = db.attachments.find((attachment) => attachment.id === id)
    return file ? [{ id: file.id, name: file.name, size: file.size, contentType: file.contentType }] : []
  })
}

/** Giao dịch điều chỉnh được: đã ghi sổ, thuộc quỹ đang mở, không phải chuyển quỹ (BR-FIN-01). */
function adjustable(transaction: DbTransaction): boolean {
  return transaction.status === 'POSTED' && transaction.type !== 'TRANSFER' && fundById(transaction.fundId)?.status === 'OPEN'
}

/** Hủy khoản chi đã duyệt mà chưa ghi sổ: người đề xuất hoặc ban chủ nhiệm (báo cáo 17/11, nhóm chốt ngày 17/11). */
const canCancelExpense = (userId: string, transaction: DbTransaction) => transaction.proposerId === userId || can(userId, transaction.clubId, 'FIN-04')

/** ST-EXP: rút khi còn Đề xuất (người tạo); duyệt, từ chối (ban chủ nhiệm khác người tạo, BR-ACL-01); ghi sổ khoản chi đã duyệt (Thủ quỹ) hoặc hủy (người đề xuất, ban chủ nhiệm); điều chỉnh khoản đã ghi sổ (Thủ quỹ). */
export function transactionActions(userId: string, transaction: DbTransaction): TransactionAction[] {
  const actions: TransactionAction[] = []
  if (transaction.status === 'PROPOSED') {
    if (transaction.proposerId === userId) actions.push('WITHDRAW')
    else if (canApproveTransaction(userId, transaction)) actions.push('APPROVE', 'REJECT')
  }
  const approvedExpense = transaction.status === 'APPROVED' && transaction.type === 'EXPENSE'
  if (approvedExpense && keepsLedger(userId, transaction.clubId, 'FIN-03')) actions.push('POST')
  if (approvedExpense && canCancelExpense(userId, transaction)) actions.push('CANCEL')
  if (keepsLedger(userId, transaction.clubId, 'FIN-05') && adjustable(transaction)) actions.push('ADJUST')
  return actions
}

function canApproveTransaction(userId: string, transaction: DbTransaction): boolean {
  const fund = fundById(transaction.fundId)
  return fund !== undefined && canApproveIn(userId, fund, approvalCodeOf(transaction))
}

/** Tên loại khoản trong thông báo và câu báo lỗi. */
const kindOf = (transaction: DbTransaction) => (transaction.type === 'ADJUSTMENT' ? 'Điều chỉnh giảm quỹ' : 'Khoản chi')

/** `perspectiveFundId`: quỹ người xem đang mở, để chuyển quỹ hiện là tiền vào ở quỹ nhận như trong sổ quỹ. */
function toDetail(transaction: DbTransaction, userId: string, perspectiveFundId?: string): TransactionDetail {
  const original = transaction.originalId ? db.transactions.find((candidate) => candidate.id === transaction.originalId) : undefined
  const supplementOf = transaction.supplementOfId ? db.transactions.find((candidate) => candidate.id === transaction.supplementOfId) : undefined
  return {
    ...toSummary(transaction, userId, perspectiveFundId),
    approver: transaction.approverId ? personRef(transaction.approverId) : null,
    poster: transaction.posterId ? personRef(transaction.posterId) : null,
    attachments: fileRefs(transaction.attachmentIds),
    receipts: fileRefs(transaction.receiptIds ?? []),
    approvedAmount: transaction.approvedAmount ?? null,
    actualAmount: transaction.actualAmount ?? null,
    postNote: transaction.postNote ?? null,
    supplementOf: supplementOf && canViewTransaction(userId, supplementOf) ? toRef(supplementOf) : null,
    supplements: db.transactions.filter((candidate) => candidate.supplementOfId === transaction.id && canViewTransaction(userId, candidate)).map(toRef),
    original: original && canViewTransaction(userId, original) ? toRef(original) : null,
    adjustments: db.transactions.filter((candidate) => candidate.originalId === transaction.id && canViewTransaction(userId, candidate)).map(toRef),
    counterpartFundName: transaction.targetFundId ? nameOfFund(transaction.targetFundId) : null,
    rejectionReason: transaction.rejectionReason,
    decidedAt: transaction.decidedAt,
    postedAt: transaction.postedAt,
    cancelledBy: transaction.cancelledBy ? personRef(transaction.cancelledBy) : null,
    cancelledAt: transaction.cancelledAt,
    cancellationReason: transaction.cancellationReason,
    advanceId: transaction.advanceId ?? null,
    allowedActions: transactionActions(userId, transaction),
    version: transaction.version,
  }
}

/** CLB phải tồn tại và người gọi là thành viên, hoặc BTC của một sự kiện còn hoạt động (BR-SEC-01). */
function clubGate(userId: string, clubId: string): Response | null {
  if (!db.clubs.some((club) => club.id === clubId)) return problem(404, 'Không tìm thấy CLB.', 'CLUB_NOT_FOUND')
  if (!canReachClubFinance(userId, clubId)) return problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
  return null
}

function findFund(clubId: string, fundId: unknown): DbFund | undefined {
  const fund = fundById(fundId)
  return fund?.clubId === clubId ? fund : undefined
}

/** Sổ quỹ: theo ngày tiền vào, ra giảm dần; trùng ngày thì xét thời điểm ghi sổ, rồi mã (mốc thời gian mock chỉ tới giây). */
function byLedgerOrder(a: DbTransaction, b: DbTransaction): number {
  const day = (b.occurredOn ?? b.createdAt.slice(0, 10)).localeCompare(a.occurredOn ?? a.createdAt.slice(0, 10))
  if (day !== 0) return day
  const at = (b.postedAt ?? b.createdAt).localeCompare(a.postedAt ?? a.createdAt)
  return at !== 0 ? at : b.id.localeCompare(a.id)
}

/** Lỗi chung của mọi giao dịch: số tiền (BR-FIN-04), nội dung, chứng từ do chính người gọi tải lên cho CLB này và chưa dùng ở giao dịch khác. */
function commonErrors(body: Partial<CreateTransactionRequest>, userId: string, clubId: string): FieldError[] {
  const errors: FieldError[] = []
  const amount = body.amount
  if (typeof amount !== 'number' || !Number.isInteger(amount) || amount <= 0 || amount > MAX_AMOUNT) {
    errors.push({ field: 'amount', message: 'Số tiền là số nguyên dương, tối đa 1.000.000.000 đ.' })
  }
  const description = (body.description ?? '').trim()
  if (description.length < 3 || description.length > 200) errors.push({ field: 'description', message: 'Nội dung cần từ 3 đến 200 ký tự.' })
  const attachmentIds = body.attachmentIds ?? []
  const attachmentsOk =
    Array.isArray(attachmentIds) &&
    attachmentIds.length <= MAX_ATTACHMENTS &&
    attachmentIds.every(
      (id) =>
        db.attachments.some((attachment) => attachment.id === id && attachment.uploadedBy === userId && attachment.voucherClubId === clubId) &&
        !voucherInUse(id),
    )
  if (!attachmentsOk) errors.push({ field: 'attachmentIds', message: `Chứng từ không hợp lệ (tối đa ${MAX_ATTACHMENTS} tệp, mỗi tệp dùng cho một giao dịch).` })
  return errors
}

const voucherInUse = (id: string) =>
  db.transactions.some((transaction) => transaction.attachmentIds.includes(id) || (transaction.receiptIds ?? []).includes(id)) ||
  db.advances.some((advance) => advance.lines.some((line) => line.attachmentIds.includes(id)))

function receiptsOnChain(transaction: DbTransaction): number {
  let count = 0
  let current: DbTransaction | undefined = transaction
  const seen = new Set<string>()
  while (current && !seen.has(current.id)) {
    seen.add(current.id)
    count += (current.receiptIds ?? []).length
    const parentId: string | undefined = current.supplementOfId
    current = parentId ? db.transactions.find((other) => other.id === parentId) : undefined
  }
  return count
}

function receiptErrors(ids: unknown, userId: string, clubId: string, existing: number): FieldError[] {
  const ok =
    Array.isArray(ids) &&
    ids.length + existing <= MAX_ATTACHMENTS &&
    new Set(ids).size === ids.length &&
    ids.every((id) => typeof id === 'string' && db.attachments.some((attachment) => attachment.id === id && attachment.uploadedBy === userId && attachment.voucherClubId === clubId) && !voucherInUse(id))
  return ok ? [] : [{ field: 'receiptIds', message: `Hóa đơn không hợp lệ (tối đa ${MAX_ATTACHMENTS} tệp, mỗi tệp dùng cho một giao dịch).` }]
}

const supplementDescription = (description: string) => `Chi vượt: ${description}`.slice(0, 200)

/** Ở các route của sổ quỹ, người tạo giao dịch luôn là người đề xuất. */
const newTransaction = (fields: NewTransactionFields) => recordTransaction(fields, fields.proposerId)

/** FR-FIN-01: Thủ quỹ ghi khoản thu, ghi thẳng vào Đã ghi sổ. */
function recordIncome(body: Partial<CreateTransactionRequest>, fund: DbFund, userId: string): Response {
  if (!keepsLedger(userId, fund.clubId, 'FIN-02')) return forbidden(fund.clubId, 'FIN-02', 'ghi khoản thu')
  if (fund.status !== 'OPEN') return problem(422, 'Quỹ đã quyết toán, không ghi thêm giao dịch.', 'FUND_SETTLED')
  const errors = commonErrors(body, userId, fund.clubId)
  const category = INCOME_CATEGORIES.find((candidate) => candidate === body.category)
  if (!category) errors.push({ field: 'category', message: 'Chọn hạng mục thu.' })
  if (!isRealDate(body.occurredOn) || body.occurredOn > vnToday()) errors.push({ field: 'occurredOn', message: 'Ngày thu không hợp lệ hoặc sau hôm nay.' })
  if (errors.length > 0 || !category) return problem(400, 'Thông tin khoản thu chưa hợp lệ.', 'VALIDATION', errors)
  const now = nowIso()
  const transaction = newTransaction({
    clubId: fund.clubId,
    fundId: fund.id,
    type: 'INCOME',
    direction: 'IN',
    amount: body.amount as number,
    category,
    description: (body.description ?? '').trim(),
    proposerId: userId,
    attachmentIds: body.attachmentIds ?? [],
    occurredOn: body.occurredOn as string,
    status: 'POSTED',
    posterId: userId,
    postedAt: now,
  })
  return HttpResponse.json(toDetail(transaction, userId), { status: 201 })
}

/** FR-FIN-02: đề xuất chi vào trạng thái Đề xuất với số tiền dự kiến, báo giá không bắt buộc; báo ban chủ nhiệm để duyệt (FR-NOT-02). */
function proposeExpense(body: Partial<CreateTransactionRequest>, fund: DbFund, userId: string): Response {
  if (!canProposeIn(userId, fund)) {
    const reason =
      fund.kind === 'EVENT' && isDepartmentLead(userId, fund.clubId)
        ? 'Trưởng ban, Phó ban chỉ đề xuất chi từ Quỹ chung; quỹ sự kiện do Trưởng BTC hoặc ban chủ nhiệm đề xuất.'
        : 'Chỉ ban chủ nhiệm, Trưởng ban, Phó ban (Quỹ chung) và Trưởng BTC (quỹ sự kiện của mình) được đề xuất chi.'
    return problem(403, reason, 'FORBIDDEN')
  }
  if (fund.status !== 'OPEN') return problem(422, 'Quỹ đã quyết toán, không ghi thêm giao dịch.', 'FUND_SETTLED')
  const errors = commonErrors(body, userId, fund.clubId)
  const category = EXPENSE_CATEGORIES.find((candidate) => candidate === body.category)
  if (!category) errors.push({ field: 'category', message: 'Chọn hạng mục chi.' })
  if (errors.length > 0 || !category) return problem(400, 'Thông tin khoản chi chưa hợp lệ.', 'VALIDATION', errors)
  if (refundOnly(fund) && category !== 'REFUND') return problem(422, 'Sự kiện đã hủy nên quỹ chỉ nhận khoản chi Hoàn trả.', 'EVENT_CANCELLED')
  const transaction = newTransaction({
    clubId: fund.clubId,
    fundId: fund.id,
    type: 'EXPENSE',
    direction: 'OUT',
    amount: body.amount as number,
    category,
    description: (body.description ?? '').trim(),
    proposerId: userId,
    attachmentIds: body.attachmentIds ?? [],
  })
  notifyFinance(approversOf(fund), transaction, `Khoản chi cần duyệt: ${transaction.description}`, userId, `${formatMoney(transaction.amount)} từ ${fundName(fund)}, đề xuất bởi ${personRef(userId).fullName}.`)
  return HttpResponse.json(toDetail(transaction, userId), { status: 201 })
}

/** FR-FIN-05: Thủ quỹ điều chỉnh giao dịch đã ghi sổ kèm lý do (BR-FIN-01); tăng quỹ ghi sổ ngay, giảm quỹ chờ ban chủ nhiệm khác duyệt. */
function createAdjustment(body: Partial<CreateTransactionRequest>, fund: DbFund, userId: string): Response {
  if (!keepsLedger(userId, fund.clubId, 'FIN-05')) return forbidden(fund.clubId, 'FIN-05', 'tạo giao dịch điều chỉnh')
  if (fund.status !== 'OPEN') return problem(422, 'Quỹ đã quyết toán, không ghi thêm giao dịch.', 'FUND_SETTLED')
  const original = db.transactions.find((candidate) => candidate.id === body.originalTransactionId && candidate.fundId === fund.id)
  if (!original || !adjustable(original)) {
    return problem(422, 'Chỉ điều chỉnh được giao dịch đã ghi sổ của quỹ này, không gồm giao dịch chuyển quỹ.', 'INVALID_ORIGINAL')
  }
  const reason = (body.description ?? '').trim()
  const errors = commonErrors(body, userId, fund.clubId).filter((error) => error.field !== 'description')
  if (reason.length < 5 || reason.length > 200) errors.push({ field: 'description', message: 'Lý do điều chỉnh cần từ 5 đến 200 ký tự.' })
  if (body.direction !== 'IN' && body.direction !== 'OUT') errors.push({ field: 'direction', message: 'Chọn tăng hay giảm quỹ.' })
  if (errors.length > 0) return problem(400, 'Thông tin điều chỉnh chưa hợp lệ.', 'VALIDATION', errors)
  const increase = body.direction === 'IN'
  const now = nowIso()
  const transaction = newTransaction({
    clubId: fund.clubId,
    fundId: fund.id,
    type: 'ADJUSTMENT',
    direction: increase ? 'IN' : 'OUT',
    amount: body.amount as number,
    category: original.category,
    description: reason,
    proposerId: userId,
    attachmentIds: body.attachmentIds ?? [],
    originalId: original.id,
    ...(increase ? { status: 'POSTED' as const, posterId: userId, postedAt: now, occurredOn: vnToday() } : {}),
  })
  if (!increase) {
    notifyFinance(
      approversOf(fund, 'FIN-06'),
      transaction,
      `Điều chỉnh giảm quỹ cần duyệt: ${original.description}`,
      userId,
      `Giảm ${formatMoney(transaction.amount)} ở ${fundName(fund)}. Lý do: ${reason}`,
    )
  }
  return HttpResponse.json(toDetail(transaction, userId), { status: 201 })
}

/** FR-NOT-02: khoản chi cần duyệt hoặc đã xử lý; mở thông báo thì máy chủ kiểm tra lại quyền xem giao dịch (BR-SEC-02). */
function notifyFinance(userIds: Iterable<string>, transaction: DbTransaction, title: string, actorId: string, body?: string) {
  notify(userIds, { clubId: transaction.clubId, category: 'FINANCE', title, body, target: financeTarget(transaction.clubId, transaction.id), actorId })
}

type Posting = { ok: true; actual: number; spentOn: string; receiptIds: string[]; note: string | null } | { ok: false; response: Response }

function postingOf(transaction: DbTransaction, body: Partial<TransactionTransitionRequest>, userId: string): Posting {
  const actual = body.actualAmount ?? transaction.amount
  const spentOn = body.spentOn ?? vnToday()
  const receiptIds = body.receiptIds ?? []
  const note = typeof body.note === 'string' ? body.note.trim() : ''
  const existing = (transaction.receiptIds ?? []).length
  const errors: FieldError[] = [
    ...(!Number.isInteger(actual) || actual <= 0 || actual > MAX_AMOUNT ? [{ field: 'actualAmount', message: 'Số thực chi là số nguyên dương, tối đa 1.000.000.000 đ.' }] : []),
    ...(!isRealDate(spentOn) || spentOn > vnToday() || spentOn < transaction.createdAt.slice(0, 10) ? [{ field: 'spentOn', message: 'Ngày chi không sau hôm nay và không trước ngày đề xuất.' }] : []),
    ...receiptErrors(receiptIds, userId, transaction.clubId, existing),
    ...(note.length > REASON_MAX ? [{ field: 'note', message: `Ghi chú tối đa ${REASON_MAX} ký tự.` }] : []),
  ]
  const threshold = receiptThresholdOf(transaction.clubId)
  if (errors.length === 0 && actual > threshold && receiptsOnChain(transaction) + receiptIds.length === 0) {
    errors.push({ field: 'receiptIds', message: `Số thực chi trên ${formatMoney(threshold)} phải có hóa đơn, chứng từ.` })
  }
  if (errors.length > 0) return { ok: false, response: problem(400, 'Thông tin ghi sổ chưa hợp lệ.', 'VALIDATION', errors) }
  return { ok: true, actual, spentOn, receiptIds, note: note || null }
}

function recordSupplement(original: DbTransaction, excess: number, userId: string): void {
  const fund = fundById(original.fundId)
  if (!fund) return
  const supplement = recordTransaction(
    {
      clubId: original.clubId,
      fundId: original.fundId,
      type: 'EXPENSE',
      direction: 'OUT',
      amount: excess,
      category: original.category,
      description: supplementDescription(original.description),
      proposerId: original.proposerId,
      attachmentIds: [],
      receiptIds: [],
      supplementOfId: original.id,
    },
    userId,
  )
  const body = `Chi thực tế vượt ${formatMoney(excess)} so với số đã duyệt của "${original.description}".`
  notifyFinance(approversOf(fund).filter((id) => id !== original.proposerId), supplement, `Khoản chi bổ sung cần duyệt: ${original.description}`, userId, body)
  notifyFinance([original.proposerId].filter((id) => id !== userId), supplement, `Khoản chi của bạn vượt số đã duyệt: ${original.description}`, userId, `${body} Phần vượt chờ duyệt bổ sung.`)
}

/** ST-EXP: Đề xuất → Đã duyệt → Đã ghi sổ; Đề xuất → Bị từ chối, Đã rút; Đã duyệt → Đã hủy. Kiểm quyền trước, rồi phiên bản, rồi trạng thái. */
function transitionTransaction(transaction: DbTransaction, body: Partial<TransactionTransitionRequest>, userId: string): Response {
  const approver = canApproveTransaction(userId, transaction)
  const invalid = () => problem(422, `Không thể thực hiện khi khoản này đang ở trạng thái ${transactionStatusLabel[transaction.status]}.`, 'INVALID_TRANSITION')
  const settled = fundById(transaction.fundId)?.status !== 'OPEN'
  const fundSettled = () => problem(422, 'Quỹ đã quyết toán, không ghi thêm giao dịch.', 'FUND_SETTLED')
  const conflict = () => problem(409, 'Khoản này vừa được người khác xử lý. Tải lại để xem trạng thái mới nhất.', 'VERSION_CONFLICT')
  const reason = (body.reason ?? '').trim()
  const badReason = (title: string) =>
    reason.length < REASON_MIN || reason.length > REASON_MAX
      ? problem(400, title, 'VALIDATION', [{ field: 'reason', message: `Lý do cần từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }])
      : null
  const now = nowIso()
  const fromStatus = transaction.status

  switch (body.action) {
    case 'WITHDRAW':
      if (transaction.proposerId !== userId) return problem(403, 'Chỉ người đề xuất được rút khoản này.', 'FORBIDDEN')
      if (body.version !== transaction.version) return conflict()
      if (transaction.status !== 'PROPOSED') return invalid()
      transaction.status = 'WITHDRAWN'
      break
    case 'APPROVE':
    case 'REJECT': {
      if (!approver) return forbidden(transaction.clubId, approvalCodeOf(transaction), `duyệt hoặc từ chối ${kindOf(transaction).toLowerCase()}`)
      if (transaction.proposerId === userId) return problem(403, 'Người đề xuất không được tự duyệt hay từ chối khoản của mình, kể cả Chủ nhiệm.', 'SELF_APPROVAL')
      if (body.version !== transaction.version) return conflict()
      if (transaction.status !== 'PROPOSED') return invalid()
      if (body.action === 'REJECT') {
        const rejected = badReason('Vui lòng nhập lý do từ chối.')
        if (rejected) return rejected
        Object.assign(transaction, { status: 'REJECTED', approverId: userId, decidedAt: now, rejectionReason: reason })
        notifyFinance([transaction.proposerId], transaction, `${kindOf(transaction)} bị từ chối: ${transaction.description}`, userId, `Lý do: ${reason}`)
        break
      }
      if (transaction.type === 'ADJUSTMENT') {
        if (settled) return fundSettled()
        // Điều chỉnh không có tiền chi thật nên duyệt là ghi sổ luôn; kiểm số dư ngay lúc này (BR-FIN-08).
        const balance = fundBalance(transaction.fundId)
        if (transaction.amount > balance) {
          return problem(422, `Quỹ chỉ còn ${formatMoney(balance)}, không đủ cho điều chỉnh giảm ${formatMoney(transaction.amount)}.`, 'INSUFFICIENT_FUNDS')
        }
        Object.assign(transaction, { status: 'POSTED', approverId: userId, decidedAt: now, posterId: transaction.proposerId, postedAt: now, occurredOn: vnToday() })
        notifyFinance([transaction.proposerId], transaction, `Điều chỉnh giảm quỹ đã được duyệt và ghi sổ: ${transaction.description}`, userId)
        break
      }
      Object.assign(transaction, { status: 'APPROVED', approverId: userId, decidedAt: now })
      notifyFinance([transaction.proposerId], transaction, `Khoản chi đã được duyệt: ${transaction.description}`, userId)
      notifyFinance(
        ledgerKeepersOf(transaction.clubId).filter((id) => id !== transaction.proposerId),
        transaction,
        `Khoản chi chờ ghi sổ: ${transaction.description}`,
        userId,
        `${formatMoney(transaction.amount)}, duyệt bởi ${personRef(userId).fullName}.`,
      )
      break
    }
    case 'POST': {
      if (!keepsLedger(userId, transaction.clubId, 'FIN-03')) return forbidden(transaction.clubId, 'FIN-03', 'ghi sổ khoản chi')
      if (body.version !== transaction.version) return conflict()
      if (transaction.status !== 'APPROVED' || transaction.type !== 'EXPENSE') return invalid()
      if (settled) return fundSettled()
      const posting = postingOf(transaction, body, userId)
      if (!posting.ok) return posting.response
      const { actual, spentOn, receiptIds, note } = posting
      const approved = transaction.amount
      const recorded = Math.min(actual, approved)
      const balance = fundBalance(transaction.fundId)
      if (recorded > balance) {
        return problem(422, `Quỹ chỉ còn ${formatMoney(balance)}, không đủ ghi sổ khoản chi ${formatMoney(recorded)}.`, 'INSUFFICIENT_FUNDS')
      }
      Object.assign(transaction, {
        status: 'POSTED',
        posterId: userId,
        postedAt: now,
        occurredOn: spentOn,
        amount: recorded,
        approvedAmount: approved,
        actualAmount: actual,
        postNote: note,
        receiptIds: [...(transaction.receiptIds ?? []), ...receiptIds],
      })
      notifyFinance([transaction.proposerId], transaction, `Khoản chi đã được ghi sổ: ${transaction.description}`, userId)
      if (actual > approved) recordSupplement(transaction, actual - approved, userId)
      break
    }
    case 'CANCEL': {
      if (!canCancelExpense(userId, transaction)) return problem(403, 'Chỉ người đề xuất hoặc ban chủ nhiệm được hủy khoản chi đã duyệt.', 'FORBIDDEN')
      if (body.version !== transaction.version) return conflict()
      if (transaction.status !== 'APPROVED' || transaction.type !== 'EXPENSE') return invalid()
      const rejected = badReason('Vui lòng nhập lý do hủy.')
      if (rejected) return rejected
      Object.assign(transaction, { status: 'CANCELLED', cancelledBy: userId, cancelledAt: now, cancellationReason: reason })
      // Người đề xuất, người duyệt và Thủ quỹ (đang chờ ghi sổ) đều cần biết khoản này không chi nữa.
      const recipients = new Set([transaction.proposerId, transaction.approverId ?? '', ...ledgerKeepersOf(transaction.clubId)])
      recipients.delete(userId)
      recipients.delete('')
      notifyFinance(recipients, transaction, `Khoản chi đã bị hủy: ${transaction.description}`, userId, `Lý do: ${reason}`)
      break
    }
    default:
      return problem(400, 'Thao tác không hợp lệ.', 'VALIDATION')
  }
  const loggedReason = body.action === 'REJECT' || body.action === 'CANCEL' ? reason : null
  logTransactionChange(transaction, fromStatus, userId, loggedReason)
  transaction.version += 1
  return HttpResponse.json(toDetail(transaction, userId))
}

export const financeHandlers = [
  http.get(`${API}/clubs/:clubId/funds`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const denied = clubGate(user.value.id, clubId)
    if (denied) return denied
    const url = new URL(request.url)
    const kind = url.searchParams.get('kind')
    const status = url.searchParams.get('status')
    const startOf = (fund: DbFund) => eventOfFund(fund)?.startAt ?? ''
    const visible = db.funds
      .filter((fund) => fund.clubId === clubId && canViewFund(user.value.id, fund))
      .filter((fund) => (!kind || fund.kind === kind) && (!status || fund.status === status))
      .toSorted((a, b) => (a.kind === b.kind ? startOf(b).localeCompare(startOf(a)) : a.kind === 'GENERAL' ? -1 : 1))
    const page = paginate(visible, url, 20)
    return HttpResponse.json({ ...page, content: page.content.map((fund) => toFundSummary(fund, user.value.id)) })
  }),

  http.get(`${API}/clubs/:clubId/funds/:fundId`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const denied = clubGate(user.value.id, clubId)
    if (denied) return denied
    const fund = findFund(clubId, params.fundId)
    if (!fund) return problem(404, 'Không tìm thấy quỹ.', 'FUND_NOT_FOUND')
    if (!canViewFund(user.value.id, fund)) return fundForbidden(fund)
    return HttpResponse.json(toFundDetail(fund, user.value.id))
  }),

  http.get(`${API}/clubs/:clubId/transactions`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const denied = clubGate(user.value.id, clubId)
    if (denied) return denied
    const url = new URL(request.url)
    const fundId = url.searchParams.get('fundId') ?? undefined
    if (fundId !== undefined) {
      const fund = findFund(clubId, fundId)
      if (!fund) return problem(404, 'Không tìm thấy quỹ.', 'FUND_NOT_FOUND')
      if (!canViewFund(user.value.id, fund)) return fundForbidden(fund)
    }
    const statuses = url.searchParams.getAll('status')
    const types = url.searchParams.getAll('type')
    const category = url.searchParams.get('category')
    const from = url.searchParams.get('from')
    const to = url.searchParams.get('to')
    const keyword = url.searchParams.get('q')
    const mine = url.searchParams.get('mine') === 'true'
    const rows = db.transactions
      .filter((transaction) => transaction.clubId === clubId)
      .filter((transaction) => fundId === undefined || transaction.fundId === fundId || transaction.targetFundId === fundId)
      .filter((transaction) => (statuses.length === 0 || statuses.includes(transaction.status)) && (types.length === 0 || types.includes(transaction.type)))
      .filter((transaction) => !category || transaction.category === category)
      .filter((transaction) => !isRealDate(from) || (transaction.occurredOn !== null && transaction.occurredOn >= from))
      .filter((transaction) => !isRealDate(to) || (transaction.occurredOn !== null && transaction.occurredOn <= to))
      .filter((transaction) => !mine || transaction.proposerId === user.value.id)
      .filter((transaction) => matchesKeyword(`${transaction.description} ${personRef(transaction.proposerId).fullName}`, keyword))
      .filter((transaction) => canViewTransaction(user.value.id, transaction))
      .toSorted(byLedgerOrder)
    const page = paginate(rows, url, 20)
    return HttpResponse.json({ ...page, content: page.content.map((transaction) => toSummary(transaction, user.value.id, fundId)) })
  }),

  http.get(`${API}/clubs/:clubId/transactions/:transactionId`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const denied = clubGate(user.value.id, clubId)
    if (denied) return denied
    const transaction = db.transactions.find((candidate) => candidate.id === params.transactionId && candidate.clubId === clubId)
    if (!transaction) return problem(404, 'Không tìm thấy giao dịch.', 'TRANSACTION_NOT_FOUND')
    if (!canViewTransaction(user.value.id, transaction)) return transactionForbidden(transaction)
    const perspective = new URL(request.url).searchParams.get('fundId') ?? undefined
    return HttpResponse.json(toDetail(transaction, user.value.id, perspective))
  }),

  http.post(`${API}/clubs/:clubId/funds/:fundId/transitions`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const denied = clubGate(user.value.id, clubId)
    if (denied) return denied
    const fund = findFund(clubId, params.fundId)
    if (!fund) return problem(404, 'Không tìm thấy quỹ.', 'FUND_NOT_FOUND')
    if (!canViewFund(user.value.id, fund)) return fundForbidden(fund)
    const body = (await request.json()) as Partial<FundTransitionRequest>
    if (body.action !== 'SETTLE') return problem(400, 'Thao tác không hợp lệ.', 'VALIDATION')
    if (!keepsLedger(user.value.id, fund.clubId, 'FIN-12')) return forbidden(fund.clubId, 'FIN-12', 'quyết toán quỹ sự kiện')
    if (body.version !== fund.version) return problem(409, 'Quỹ vừa được người khác cập nhật. Tải lại để xem số dư mới nhất.', 'VERSION_CONFLICT')
    const blocked = settleBlocker(fund)
    if (blocked) return blocked
    const invalidShares = shareProblem(fund, body.shares)
    if (invalidShares) return invalidShares
    settleFund(fund, user.value.id, (body.shares ?? []).map((share) => ({ clubId: share.clubId, amount: share.amount, note: share.note ?? '' })))
    return HttpResponse.json(toFundDetail(fund, user.value.id))
  }),

  http.post(`${API}/clubs/:clubId/transactions`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const denied = clubGate(user.value.id, clubId)
    if (denied) return denied
    const body = (await request.json()) as Partial<CreateTransactionRequest>
    const fund = findFund(clubId, body.fundId)
    if (!fund) return problem(404, 'Không tìm thấy quỹ.', 'FUND_NOT_FOUND')
    switch (body.type) {
      case 'INCOME':
        return recordIncome(body, fund, user.value.id)
      case 'EXPENSE':
        return proposeExpense(body, fund, user.value.id)
      case 'ADJUSTMENT':
        return createAdjustment(body, fund, user.value.id)
      default:
        return problem(400, 'Loại giao dịch không hợp lệ.', 'VALIDATION', [{ field: 'type', message: 'Loại giao dịch không hợp lệ.' }])
    }
  }),

  http.post(`${API}/clubs/:clubId/transactions/:transactionId/transitions`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const denied = clubGate(user.value.id, clubId)
    if (denied) return denied
    const transaction = db.transactions.find((candidate) => candidate.id === params.transactionId && candidate.clubId === clubId)
    if (!transaction) return problem(404, 'Không tìm thấy giao dịch.', 'TRANSACTION_NOT_FOUND')
    if (!canViewTransaction(user.value.id, transaction)) return transactionForbidden(transaction)
    return transitionTransaction(transaction, (await request.json()) as Partial<TransactionTransitionRequest>, user.value.id)
  }),

  http.post(`${API}/clubs/:clubId/transaction-attachments`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const denied = clubGate(user.value.id, clubId)
    if (denied) return denied
    // Kiểm tra quyền trước khi đọc tệp để người không có quyền không đẩy được dữ liệu lên.
    if (!canUploadVoucher(user.value.id, clubId)) return problem(403, 'Bạn không có quyền ghi thu, chi ở CLB này nên không tải được chứng từ.', 'FORBIDDEN')
    const file = (await request.formData()).get('file')
    if (!(file instanceof File)) return problem(400, 'Thiếu tệp chứng từ.', 'VALIDATION')
    const check = validateUploadFile(file)
    if (!check.ok) return problem(400, check.message, 'INVALID_FILE')
    const stored = { id: newId('f'), name: file.name, size: file.size, contentType: file.type, uploadedBy: user.value.id, uploadedAt: nowIso(), voucherClubId: clubId }
    db.attachments.push(stored)
    const ref: FileRef = { id: stored.id, name: stored.name, size: stored.size, contentType: stored.contentType }
    return HttpResponse.json(ref, { status: 201 })
  }),
]
