import type { PermissionKey } from '@/features/org/model/permissionTypes'
import type { RoleScopeType } from '@/shared/lib/permissionCatalog'
import { db, type DbPosition, type DbRole, type PositionRole } from './db'
import { problem } from './mockHttp'
import { EVENT_STAFF_ACTIVE, positionsIn, isPositionEffective } from './mockPermissions'

/** Phạm vi của tài nguyên đang thao tác (SRS 3.1); mặc định là cả CLB. */
export type AccessScope =
  | { type: 'CLUB' }
  | { type: 'DEPARTMENT'; id: string }
  | { type: 'EVENT'; id: string }
  | { type: 'SUBCOMMITTEE'; id: string }

const CLUB_SCOPE: AccessScope = { type: 'CLUB' }

export const MATRIX_ROLES: PositionRole[] = ['PRESIDENT', 'VICE_PRESIDENT', 'TREASURER', 'DEPARTMENT_HEAD', 'DEPARTMENT_VICE_HEAD', 'EVENT_LEAD', 'SUBCOMMITTEE_LEAD']

export const COARSE_PERMISSIONS: Record<PermissionKey, string[]> = {
  CONFIGURE_CLUB: ['CLB-01', 'CLB-02'],
  MANAGE_TERMS: ['TERM-01', 'TERM-02', 'TERM-03', 'TERM-04', 'TERM-05', 'TERM-06'],
  MANAGE_DEPARTMENTS: ['ORG-01', 'ORG-02'],
  ASSIGN_POSITIONS: ['ORG-11', 'ORG-12'],
  EDIT_PERMISSIONS: ['ORG-05', 'ORG-06', 'ORG-07', 'ORG-08', 'ORG-09', 'ORG-10'],
  MANAGE_MEMBERS: ['MEM-02', 'MEM-03', 'MEM-05', 'MEM-06', 'MEM-07', 'MEM-08', 'MEM-09', 'MEM-10', 'REC-02', 'REC-03', 'REC-04', 'REC-05', 'REC-06', 'REC-07', 'REC-08'],
  CREATE_EVENT: ['EVT-01', 'EVT-03'],
  APPROVE_EVENT: ['EVT-05'],
  RUN_EVENT: ['EVT-02', 'EVT-04', 'EVT-09', 'EVT-10'],
  MANAGE_EVENT_STAFF: ['EVT-06', 'EVT-07', 'EVT-08', 'EVT-11', 'EVT-12'],
  ASSIGN_TASK: ['TASK-01', 'TASK-02', 'TASK-03', 'TASK-04', 'TASK-05', 'TASK-06', 'TASK-07'],
  MANAGE_SESSIONS: ['ATT-01', 'ATT-02', 'ATT-03', 'ATT-04', 'ATT-05', 'ATT-06', 'ATT-07', 'ATT-08'],
  SEND_ANNOUNCEMENT: ['NOT-01', 'NOT-02'],
  MANAGE_DOCUMENTS: ['DOC-01', 'DOC-02', 'DOC-03'],
  MANAGE_ASSETS: ['AST-01', 'AST-02', 'AST-03', 'AST-04', 'AST-05'],
  PROPOSE_EXPENSE: ['FIN-01', 'FIN-07'],
  APPROVE_EXPENSE: ['FIN-04', 'FIN-06', 'FIN-08'],
  RECORD_LEDGER: ['FIN-02', 'FIN-03', 'FIN-05', 'FIN-09', 'FIN-10', 'FIN-11', 'FIN-12'],
}

export const roleOf = (position: Pick<DbPosition, 'roleId'>): DbRole | undefined => db.roles.find((role) => role.id === position.roleId && role.archivedAt === null)

export const clubRoles = (clubId: string) => db.roles.filter((role) => role.clubId === clubId && role.archivedAt === null)

export function roleHasAny(role: DbRole | undefined, codes: readonly string[]): boolean {
  return role !== undefined && codes.some((code) => role.permissions.includes(code))
}

/** Role mẫu của CLB có quyền này hay không (đọc theo danh sách quyền nhỏ đang bật của role). */
export function roleAllows(clubId: string, kind: PositionRole, permission: PermissionKey): boolean {
  return roleHasAny(
    clubRoles(clubId).find((role) => role.templateKey === kind),
    COARSE_PERMISSIONS[permission],
  )
}

/** Gỡ hoặc bật lại các quyền nhỏ của một khóa quyền cũ ở role mẫu của CLB (dùng ở test). */
export function setTemplatePermission(clubId: string, kind: PositionRole, permission: PermissionKey, enabled: boolean): void {
  const role = clubRoles(clubId).find((candidate) => candidate.templateKey === kind)
  if (!role) return
  const codes = COARSE_PERMISSIONS[permission]
  role.permissions = enabled ? [...new Set([...role.permissions, ...codes])] : role.permissions.filter((code) => !codes.includes(code))
}

const eventOf = (eventId: string | undefined) => db.events.find((event) => event.id === eventId)
const eventOfSubcommittee = (subcommitteeId: string) => db.subcommittees.find((subcommittee) => subcommittee.id === subcommitteeId)?.eventId
const eventActive = (eventId: string | undefined) => {
  const event = eventOf(eventId)
  return event !== undefined && EVENT_STAFF_ACTIVE.includes(event.status)
}

/** Phạm vi phải thuộc đúng CLB đang xét, để ban chủ nhiệm CLB A không chạm được ban, sự kiện của CLB B (BR-SEC-01). */
function scopeInClub(clubId: string, scope: AccessScope): boolean {
  if (scope.type === 'CLUB') return true
  if (scope.type === 'DEPARTMENT') return db.departments.some((department) => department.id === scope.id && department.clubId === clubId)
  const eventId = scope.type === 'EVENT' ? scope.id : eventOfSubcommittee(scope.id)
  return eventOf(eventId)?.clubId === clubId
}

/** Quyền ở phạm vi cha có hiệu lực xuống phạm vi con, không ngược lại hay ngang hàng (SRS 3.1, BR-ACL-02). */
function covers(scopeType: RoleScopeType, position: DbPosition, scope: AccessScope): boolean {
  if (scopeType === 'CLUB') return true
  if (scopeType === 'DEPARTMENT') return scope.type === 'DEPARTMENT' && scope.id === position.scopeId
  if (scopeType === 'EVENT') {
    if (!eventActive(position.scopeId)) return false
    return (scope.type === 'EVENT' && scope.id === position.scopeId) || (scope.type === 'SUBCOMMITTEE' && eventOfSubcommittee(scope.id) === position.scopeId)
  }
  return scope.type === 'SUBCOMMITTEE' && scope.id === position.scopeId && eventActive(eventOfSubcommittee(position.scopeId))
}

function live(scopeType: RoleScopeType, position: DbPosition): boolean {
  if (scopeType === 'EVENT') return eventActive(position.scopeId)
  if (scopeType === 'SUBCOMMITTEE') return eventActive(eventOfSubcommittee(position.scopeId))
  return true
}

function positionAllows(position: DbPosition, codes: readonly string[], scope: AccessScope): boolean {
  const role = roleOf(position)
  return role !== undefined && roleHasAny(role, codes) && covers(role.scopeType, position, scope)
}

/** Một chức vụ còn hiệu lực của người này có role chứa quyền và phạm vi chứa tài nguyên (hợp quyền các role). */
export function can(userId: string, clubId: string, permission: PermissionKey, scope: AccessScope = CLUB_SCOPE): boolean {
  if (!scopeInClub(clubId, scope)) return false
  return positionsIn(userId, clubId).some((position) => positionAllows(position, COARSE_PERMISSIONS[permission], scope))
}

/** Có quyền ở bất kỳ phạm vi nào của CLB, có thể giới hạn theo chức vụ (ví dụ Trưởng ban, Phó ban đề xuất chi từ Quỹ chung). */
export function canAnywhere(userId: string, clubId: string, permission: PermissionKey, roles: PositionRole[] = MATRIX_ROLES): boolean {
  return positionsIn(userId, clubId).some((position) => {
    const role = roleOf(position)
    return roles.includes(position.role) && role !== undefined && roleHasAny(role, COARSE_PERMISSIONS[permission]) && live(role.scopeType, position)
  })
}

/** Những người đang có quyền ở phạm vi, để gửi thông báo cần duyệt, chờ ghi sổ. */
export function holdersOf(clubId: string, permission: PermissionKey, scope: AccessScope = CLUB_SCOPE): string[] {
  if (!scopeInClub(clubId, scope)) return []
  const userIds = db.positions
    .filter((position) => position.clubId === clubId && isPositionEffective(position) && positionAllows(position, COARSE_PERMISSIONS[permission], scope))
    .map((position) => position.userId)
  return [...new Set(userIds)]
}

const BOARD_TEMPLATES: PositionRole[] = ['PRESIDENT', 'VICE_PRESIDENT', 'TREASURER']

const SCOPES_REACHING: Record<AccessScope['type'], RoleScopeType[]> = {
  CLUB: ['CLUB'],
  DEPARTMENT: ['CLUB', 'DEPARTMENT'],
  EVENT: ['CLUB', 'EVENT'],
  SUBCOMMITTEE: ['CLUB', 'EVENT', 'SUBCOMMITTEE'],
}

/** Tên các role, ví dụ "Chủ nhiệm, Phó chủ nhiệm hoặc Trưởng ban". */
export function rolesPhrase(names: string[]): string {
  if (names.length <= 1) return names[0] ?? ''
  return `${names.slice(0, -1).join(', ')} hoặc ${names.at(-1) ?? ''}`
}

/** Câu 403 nêu đúng các role của CLB đang có quyền, trong số role với tới được loại phạm vi (IF-01). */
export function forbidden(clubId: string, permission: PermissionKey, what: string, scope: AccessScope = CLUB_SCOPE): Response {
  const reaching = clubRoles(clubId)
    .filter((role) => SCOPES_REACHING[scope.type].includes(role.scopeType) && roleHasAny(role, COARSE_PERMISSIONS[permission]))
    .toSorted((a, b) => a.level - b.level)
  const board = BOARD_TEMPLATES.every((key) => reaching.some((role) => role.templateKey === key))
  const names = [...(board ? ['ban chủ nhiệm'] : []), ...reaching.filter((role) => !board || !BOARD_TEMPLATES.includes(role.templateKey as PositionRole)).map((role) => role.name)]
  const detail = names.length === 0 ? `Hiện không role nào ở CLB được ${what}.` : `Chỉ ${rolesPhrase(names)} được ${what}.`
  return problem(403, detail, 'FORBIDDEN')
}
