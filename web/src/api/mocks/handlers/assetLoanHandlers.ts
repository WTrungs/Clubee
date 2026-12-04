import { http, HttpResponse } from 'msw'
import type { FieldError } from '@/api/apiError'
import type { AssetLoanStatus, LoanRequest, ReturnIncidentInput, ReturnLoanRequest } from '@/features/asset/model/assetTypes'
import { isValidCount, LOAN_MAX_DAYS } from '@/shared/lib/assetRules'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { db } from '../db'
import type { DbAssetLoan } from '../seed/assetSeed'
import { availableOf, isLoanOverdue, managesAssets, pushAssetHistory } from '../mockAssets'
import { assetManagersOf, loanSortKey, toAssetLoan } from '../mockAssetLoans'
import { incidentExtrasErrors, recordIncident } from '../mockAssetIncidents'
import { API, currentUser, networkDelay, newId, paginate, problem, writer } from '../mockHttp'
import { canAccessClub, isActiveMember, personRef } from '../mockMembers'
import { assetLoanTarget, notify } from '../mockNotifications'
import { isRealDate, nowIso, shiftDate, vnToday } from '../mockTime'
import { assetNotFound, assetOf, notAssetManager, notMember } from './assetHandlers'

const STATUSES: AssetLoanStatus[] = ['PENDING', 'ON_LOAN', 'RETURNED', 'REJECTED']
const loanNotFound = () => problem(404, 'Không tìm thấy lượt mượn.', 'LOAN_NOT_FOUND')
const conflict = () => problem(409, 'Lượt mượn vừa được người khác xử lý. Tải lại để xem trạng thái mới nhất.', 'VERSION_CONFLICT')
const notEnough = (available: number) => problem(422, available === 0 ? 'Tài sản hiện không còn chiếc nào mượn được.' : `Chỉ còn ${available} chiếc mượn được.`, 'NOT_ENOUGH_AVAILABLE')

const reasonOk = (text: string) => text.length >= REASON_MIN && text.length <= REASON_MAX

function loanErrors(body: Partial<LoanRequest>, today: string): FieldError[] {
  const purpose = (body.purpose ?? '').trim()
  const borrowOn = isRealDate(body.borrowOn) ? body.borrowOn : null
  const dueOn = isRealDate(body.dueOn) ? body.dueOn : null
  return [
    ...(!isValidCount(body.quantity) || body.quantity < 1 ? [{ field: 'quantity', message: 'Số chiếc mượn ít nhất là 1.' }] : []),
    ...(!reasonOk(purpose) ? [{ field: 'purpose', message: `Ghi mục đích mượn, từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }] : []),
    ...(!borrowOn || borrowOn < today ? [{ field: 'borrowOn', message: 'Ngày mượn từ hôm nay trở đi.' }] : []),
    ...(!dueOn || (borrowOn !== null && (dueOn < borrowOn || dueOn > shiftDate(borrowOn, LOAN_MAX_DAYS))) ? [{ field: 'dueOn', message: `Hạn trả không trước ngày mượn và không quá ${LOAN_MAX_DAYS} ngày.` }] : []),
  ]
}

type LoanTarget = { ok: true; loan: DbAssetLoan; userId: string } | { ok: false; response: Response }

/** Lệnh của người quản lý tài sản lên một lượt mượn: 403 thành viên → 404 → 403 quyền → 409. */
async function managedLoan(request: Request, params: Record<string, string | readonly string[] | undefined>): Promise<LoanTarget & { body?: Record<string, unknown> }> {
  const user = writer(request)
  if (!user.ok) return user
  const clubId = String(params.clubId)
  if (!canAccessClub(user.value.id, clubId)) return { ok: false, response: notMember() }
  const loan = db.assetLoans.find((candidate) => candidate.id === params.loanId && candidate.clubId === clubId)
  if (!loan) return { ok: false, response: loanNotFound() }
  if (!managesAssets(user.value.id, clubId, 'AST-02')) return { ok: false, response: notAssetManager(clubId, 'AST-02') }
  const body = (await request.json()) as Record<string, unknown>
  if (body.version !== loan.version) return { ok: false, response: conflict() }
  return { ok: true, loan, userId: user.value.id, body }
}

const notStatus = (status: AssetLoanStatus) =>
  problem(422, status === 'PENDING' ? 'Lượt mượn không còn ở Chờ duyệt.' : 'Lượt mượn không ở trạng thái Đang mượn.', status === 'PENDING' ? 'LOAN_NOT_PENDING' : 'LOAN_NOT_ON_LOAN')

/** Số chiếc trả theo tình trạng: chiếc hỏng, mất chuyển từ Tốt sang Hỏng, Mất (FR-AST-03). */
export function applyReturn(loan: DbAssetLoan, counts: { good: number; damaged: number; lost: number }, note: string | null, userId: string, incident: ReturnIncidentInput | null = null): void {
  const asset = db.assets.find((candidate) => candidate.id === loan.assetId)
  const at = nowIso()
  Object.assign(loan, { status: 'RETURNED', returnedAt: at, returnedBy: userId, returned: counts, returnNote: note, version: loan.version + 1 })
  if (!asset) return
  const broken = counts.damaged + counts.lost
  if (broken > 0) {
    asset.quantities = { ...asset.quantities, good: asset.quantities.good - broken, damaged: asset.quantities.damaged + counts.damaged, lost: asset.quantities.lost + counts.lost }
    asset.version += 1
  }
  const parts = [`Tốt ${counts.good}`, ...(counts.damaged > 0 ? [`Hỏng ${counts.damaged}`] : []), ...(counts.lost > 0 ? [`Mất ${counts.lost}`] : [])]
  pushAssetHistory(asset, userId, { kind: 'RETURN', summary: `${loan.borrowerName} trả ${loan.quantity} chiếc: ${parts.join(', ')}`, note }, at)
  // FR-AST-04: chiếc hỏng, mất lúc trả thành sự cố gắn lượt mượn; ảnh gắn vào sự cố đầu tiên.
  if (!incident) return
  const kinds = [...(counts.damaged > 0 ? [{ kind: 'DAMAGED' as const, quantity: counts.damaged }] : []), ...(counts.lost > 0 ? [{ kind: 'LOST' as const, quantity: counts.lost }] : [])]
  kinds.forEach((item, index) =>
    recordIncident(asset, { ...item, description: note ?? '', resolution: incident.resolution, resolutionNote: incident.resolutionNote, photoIds: index === 0 ? incident.photoIds : [], loan }, userId, at),
  )
}

export const assetLoanHandlers = [
  http.post(`${API}/clubs/:clubId/assets/:assetId/loans`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const asset = assetOf(clubId, params.assetId)
    if (!asset) return assetNotFound()
    if (!isActiveMember(user.value.id, clubId)) return problem(403, 'Chỉ thành viên Thử việc, Chính thức được mượn tài sản.', 'FORBIDDEN')
    const body = (await request.json()) as Partial<LoanRequest>
    const errors = loanErrors(body, vnToday())
    const available = availableOf(asset)
    if (!errors.some((error) => error.field === 'quantity') && (body.quantity ?? 0) > available) return notEnough(available)
    if (errors.length > 0) return problem(400, 'Yêu cầu mượn chưa hợp lệ.', 'VALIDATION', errors)
    const name = personRef(user.value.id).fullName
    const loan: DbAssetLoan = {
      id: newId('loan'),
      clubId,
      assetId: asset.id,
      assetName: asset.name,
      borrowerId: user.value.id,
      borrowerName: name,
      quantity: body.quantity as number,
      purpose: (body.purpose ?? '').trim(),
      borrowOn: body.borrowOn as string,
      dueOn: body.dueOn as string,
      status: 'PENDING',
      requestedAt: nowIso(),
      decidedBy: null,
      decidedAt: null,
      rejectReason: null,
      returnedAt: null,
      returnedBy: null,
      returned: null,
      returnNote: null,
      overdueNotifiedAt: null,
      version: 1,
    }
    db.assetLoans.push(loan)
    notify(assetManagersOf(clubId), { clubId, category: 'ASSET', title: `${name} xin mượn ${loan.quantity} ${asset.name}`, body: loan.purpose, target: assetLoanTarget(clubId, loan.id), actorId: user.value.id })
    return HttpResponse.json(toAssetLoan(loan, user.value.id), { status: 201 })
  }),

  http.get(`${API}/clubs/:clubId/asset-loans`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const url = new URL(request.url)
    const mine = url.searchParams.get('mine') === 'true' || !managesAssets(user.value.id, clubId, 'AST-05')
    const status = STATUSES.find((candidate) => candidate === url.searchParams.get('status'))
    const overdue = url.searchParams.get('overdue') === 'true'
    const assetId = url.searchParams.get('assetId')
    const rows = db.assetLoans
      .filter((loan) => loan.clubId === clubId && (!mine || loan.borrowerId === user.value.id))
      .filter((loan) => (!status || loan.status === status) && (!overdue || isLoanOverdue(loan)) && (!assetId || loan.assetId === assetId))
      .toSorted((a, b) => loanSortKey(a) - loanSortKey(b) || b.requestedAt.localeCompare(a.requestedAt))
      .map((loan) => toAssetLoan(loan, user.value.id))
    return HttpResponse.json(paginate(rows, url, 20))
  }),

  http.get(`${API}/clubs/:clubId/asset-loans/:loanId`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const loan = db.assetLoans.find((candidate) => candidate.id === params.loanId && candidate.clubId === clubId)
    // Lượt mượn của người khác coi như không có với người không quản lý tài sản.
    if (!loan || (loan.borrowerId !== user.value.id && !managesAssets(user.value.id, clubId, 'AST-05'))) return loanNotFound()
    return HttpResponse.json(toAssetLoan(loan, user.value.id))
  }),

  http.post(`${API}/clubs/:clubId/asset-loans/:loanId/approval`, async ({ request, params }) => {
    await networkDelay()
    const target = await managedLoan(request, params)
    if (!target.ok) return target.response
    const { loan, userId } = target
    if (loan.status !== 'PENDING') return notStatus('PENDING')
    if (!isActiveMember(loan.borrowerId, loan.clubId)) return problem(422, 'Người mượn không còn là thành viên Thử việc, Chính thức.', 'BORROWER_NOT_MEMBER')
    const asset = db.assets.find((candidate) => candidate.id === loan.assetId)
    const available = asset ? availableOf(asset) : 0
    if (!asset || loan.quantity > available) return notEnough(available)
    const at = nowIso()
    Object.assign(loan, { status: 'ON_LOAN', decidedBy: userId, decidedAt: at, version: loan.version + 1 })
    pushAssetHistory(asset, userId, { kind: 'LOAN_OUT', summary: `Cho ${loan.borrowerName} mượn ${loan.quantity} chiếc`, note: null }, at)
    notify([loan.borrowerId], { clubId: loan.clubId, category: 'ASSET', title: `Đã giao ${loan.quantity} ${loan.assetName} cho bạn`, body: `Hạn trả ngày ${loan.dueOn.split('-').toReversed().join('/')}.`, target: assetLoanTarget(loan.clubId, loan.id), actorId: userId })
    return HttpResponse.json(toAssetLoan(loan, userId))
  }),

  http.post(`${API}/clubs/:clubId/asset-loans/:loanId/rejection`, async ({ request, params }) => {
    await networkDelay()
    const target = await managedLoan(request, params)
    if (!target.ok) return target.response
    const { loan, userId } = target
    if (loan.status !== 'PENDING') return notStatus('PENDING')
    const reason = String(target.body?.reason ?? '').trim()
    if (!reasonOk(reason)) return problem(400, 'Lý do chưa hợp lệ.', 'VALIDATION', [{ field: 'reason', message: `Lý do từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }])
    Object.assign(loan, { status: 'REJECTED', decidedBy: userId, decidedAt: nowIso(), rejectReason: reason, version: loan.version + 1 })
    notify([loan.borrowerId], { clubId: loan.clubId, category: 'ASSET', title: `Yêu cầu mượn ${loan.assetName} bị từ chối`, body: reason, target: assetLoanTarget(loan.clubId, loan.id), actorId: userId })
    return HttpResponse.json(toAssetLoan(loan, userId))
  }),

  http.post(`${API}/clubs/:clubId/asset-loans/:loanId/return`, async ({ request, params }) => {
    await networkDelay()
    const target = await managedLoan(request, params)
    if (!target.ok) return target.response
    const { loan, userId } = target
    if (loan.status !== 'ON_LOAN') return notStatus('ON_LOAN')
    const body = target.body as Partial<ReturnLoanRequest>
    const note = (body.note ?? '').trim()
    if (!isValidCount(body.good) || !isValidCount(body.damaged) || !isValidCount(body.lost) || body.good + body.damaged + body.lost !== loan.quantity) {
      return problem(400, 'Số chiếc trả chưa khớp.', 'VALIDATION', [{ field: 'good', message: `Tổng số chiếc trả phải bằng ${loan.quantity}.` }])
    }
    const counts = { good: body.good, damaged: body.damaged, lost: body.lost }
    if (counts.damaged + counts.lost > 0 && !reasonOk(note)) {
      return problem(400, 'Thiếu mô tả tình trạng.', 'VALIDATION', [{ field: 'note', message: `Mô tả chiếc hỏng, mất từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }])
    }
    const incident = counts.damaged + counts.lost > 0 ? (body.incident ?? null) : null
    if (counts.damaged + counts.lost > 0) {
      const errors = incident ? incidentExtrasErrors(loan.clubId, userId, incident, 'incident.') : [{ field: 'incident.resolution', message: 'Chọn hướng xử lý cho chiếc hỏng, mất.' }]
      if (errors.length > 0) return problem(400, 'Sự cố chưa hợp lệ.', 'VALIDATION', errors)
    }
    applyReturn(loan, counts, note || null, userId, incident && { resolution: incident.resolution, resolutionNote: incident.resolutionNote?.trim() || null, photoIds: incident.photoIds ?? [] })
    notify([loan.borrowerId], { clubId: loan.clubId, category: 'ASSET', title: `CLB đã nhận lại ${loan.quantity} ${loan.assetName}`, target: assetLoanTarget(loan.clubId, loan.id), actorId: userId })
    return HttpResponse.json(toAssetLoan(loan, userId))
  }),
]
