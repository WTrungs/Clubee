import type { PresidencyTransferRequest } from '@/features/account/model/presidencyTransferTypes'
import { presidencyTransferSchema } from '@/features/account/viewModel/presidencyTransferSchema'
import { db } from './db'
import { audit } from './mockAudit'
import { problem, newId } from './mockHttp'
import { currentTermOf, endPositions, grantPosition, holdsRoleAdmin, isPositionEffective } from './mockPermissions'
import { nowIso, vnToday } from './mockTime'
import { templateRolesFor } from './seed/roleSeed'

export const officialIn = (clubId: string, userId: string) => db.memberships.some((member) => member.clubId === clubId && member.userId === userId && member.status === 'ACTIVE')
export const officialProblem = () => problem(422, 'Người gửi và người được chọn phải là thành viên Chính thức của đúng CLB.', 'PRESIDENCY_OFFICIAL_REQUIRED')
export const inconsistentProblem = () => problem(422, 'Dữ liệu chức vụ hoặc ảnh chụp lịch sử chưa đủ căn cứ; cần kiểm tra dữ liệu trước khi tiếp tục.', 'ORG_DATA_INCONSISTENT')

export function presidencyEligibility(clubId: string): Response | null {
  const term = currentTermOf(clubId)
  if (!term || db.terms.filter((item) => item.clubId === clubId && ['RUNNING', 'HANDING_OVER'].includes(item.status)).length !== 1 || term.startOn > vnToday() || term.endOn <= term.startOn) return inconsistentProblem()
  const effective = db.positions.filter((position) => position.clubId === clubId && isPositionEffective(position))
  if (db.positions.some((position) => position.clubId === clubId && position.role === 'PRESIDENT' && position.startOn > vnToday() && position.revokedAt === null)) return inconsistentProblem()
  if (effective.some((position) => !db.roles.some((role) => role.id === position.roleId && role.clubId === clubId && role.archivedAt === null))) return inconsistentProblem()
  const holders = [...new Set(effective.filter((position) => {
    const role = db.roles.find((item) => item.id === position.roleId)
    return role?.scopeType === 'CLUB' && position.scopeId === clubId && holdsRoleAdmin(position)
  }).map((position) => position.userId))]
  if (holders.length === 0 || effective.filter((position) => position.role === 'PRESIDENT').length > 1) return inconsistentProblem()
  for (const id of holders) {
    const user = db.users.find((item) => item.id === id)
    const at = user ? Date.parse(user.lastLoginAt ?? user.createdAt) : NaN
    if (!Number.isFinite(at)) return inconsistentProblem()
    if (at >= Date.now() - 30 * 86400000) return problem(422, 'Chưa đủ điều kiện chuyển quyền: có người giữ quyền đã đăng nhập trong 30 ngày qua.', 'PRESIDENCY_TRANSFER_TOO_EARLY')
  }
  return null
}

export function createPresidencyRequest(clubId: string, userId: string, reason: unknown): PresidencyTransferRequest | Response {
  const parsed = presidencyTransferSchema.safeParse({ reason })
  if (!parsed.success) return problem(400, 'Dữ liệu không hợp lệ, vui lòng kiểm tra lại các trường được đánh dấu.', 'VALIDATION', [{ field: 'reason', message: 'Lý do cần từ 5 đến 500 ký tự.' }])
  if (!officialIn(clubId, userId)) return officialProblem()
  const denied = presidencyEligibility(clubId)
  if (denied) return denied
  const request: PresidencyTransferRequest = { id: newId('ptr'), clubId, requestedBy: userId, reason: parsed.data.reason, status: 'PENDING', createdAt: nowIso(), resolvedBy: null, successorId: null, resolvedAt: null }
  db.presidencyTransferRequests.push(request)
  return request
}

export function completePresidencyRequest(request: PresidencyTransferRequest, accountId: string, adminId: string): PresidencyTransferRequest | Response {
  if (request.status !== 'PENDING') return problem(409, 'Dữ liệu đã được người khác cập nhật, vui lòng tải lại rồi thử lại.', 'VERSION_CONFLICT')
  if (!officialIn(request.clubId, request.requestedBy) || !officialIn(request.clubId, accountId)) return officialProblem()
  const denied = presidencyEligibility(request.clubId)
  if (denied) return denied
  const term = currentTermOf(request.clubId)
  if (!term) return inconsistentProblem()
  if (term.status === 'HANDING_OVER') return problem(422, 'CLB đang bàn giao; chức vụ nhiệm kỳ mới cần ghi trong kết quả bầu.', 'HANDOVER_IN_PROGRESS')
  if (term.endOn < vnToday()) return problem(422, 'Nhiệm kỳ đã quá hạn; cần bắt đầu bàn giao trước khi gán chức vụ mới.', 'TERM_OVERDUE')
  const before = db.positions.find((position) => position.clubId === request.clubId && position.role === 'PRESIDENT' && isPositionEffective(position))
  if (before?.userId === accountId) return problem(422, 'CLB đang ở trạng thái không cho phép thao tác này.', 'INVALID_TRANSITION')
  let role = db.roles.find((item) => item.clubId === request.clubId && item.templateKey === 'PRESIDENT' && item.archivedAt === null)
  if (role && (role.level !== 1 || role.scopeType !== 'CLUB' || !role.permissions.includes('ORG-06') || !role.permissions.includes('ORG-11'))) return inconsistentProblem()
  if (!role) {
    const template = templateRolesFor(request.clubId, nowIso(), adminId).find((item) => item.templateKey === 'PRESIDENT')
    if (!template || db.roles.some((item) => item.clubId === request.clubId && item.archivedAt === null && item.name.toLowerCase() === template.name.toLowerCase())) return inconsistentProblem()
    role = { ...template, id: newId('role') }
    db.roles.push(role)
    audit({ actorId: adminId, clubId: request.clubId, action: 'RESTORE_ROLE_TEMPLATE', objectType: 'ROLE', objectId: role.id, objectLabel: role.name, before: null, after: { name: role.name }, reason: request.reason })
  }
  if (before) endPositions((position) => position.id === before.id, { reason: request.reason, actorId: adminId })
  const after = grantPosition({ userId: accountId, clubId: request.clubId, role: 'PRESIDENT', roleId: role.id, scopeId: request.clubId, assignedBy: adminId, endOn: term.endOn })
  audit({ actorId: adminId, clubId: request.clubId, action: 'FORCE_TRANSFER_PRESIDENT', objectType: 'POSITION', objectId: after.id, objectLabel: 'Chuyển quyền chủ nhiệm', before: before ? { accountId: before.userId, positionId: before.id } : null, after: { accountId, positionId: after.id }, reason: request.reason })
  const notificationId = newId('n')
  db.notifications.push({ id: notificationId, clubId: request.clubId, kind: 'SYSTEM', category: 'POSITION', title: 'Thay đổi chủ nhiệm CLB', body: 'CLB đã được chuyển quyền chủ nhiệm.', senderId: null, target: { type: 'CLUB', clubId: request.clubId, id: null }, sendEmail: false, createdAt: nowIso() })
  const audience = new Set(db.memberships.filter((member) => member.clubId === request.clubId && ['ACTIVE', 'PROBATION', 'ON_LEAVE'].includes(member.status)).map((member) => member.userId))
  db.notificationRecipients.push(...[...audience].map((userId) => ({ notificationId, userId, readAt: null, email: false, push: false })))
  Object.assign(request, { status: 'COMPLETED', resolvedBy: adminId, successorId: accountId, resolvedAt: nowIso() })
  return request
}
