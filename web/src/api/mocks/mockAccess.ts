import type { RoleScopeType } from '@/shared/lib/permissionCatalog'
import { db, type DbPosition, type DbRole, type PositionRole } from './db'
import { problem } from './mockHttp'
import { EVENT_STAFF_ACTIVE, isPositionEffective, isPositionListed, positionsIn } from './mockPermissions'

/** Phạm vi của tài nguyên đang thao tác (SRS 3.1); mặc định là cả CLB. */
export type AccessScope =
  | { type: 'RECRUITMENT'; id: string }
  | { type: 'CLUB' }
  | { type: 'DEPARTMENT'; id: string }
  | { type: 'EVENT'; id: string }
  | { type: 'SUBCOMMITTEE'; id: string }

const CLUB_SCOPE: AccessScope = { type: 'CLUB' }

export const MATRIX_ROLES: PositionRole[] = ['PRESIDENT', 'VICE_PRESIDENT', 'TREASURER', 'DEPARTMENT_HEAD', 'DEPARTMENT_VICE_HEAD', 'EVENT_LEAD', 'SUBCOMMITTEE_LEAD']

export type PermissionRef = `${string}-${string}`

export const roleOf = (position: Pick<DbPosition, 'roleId'>): DbRole | undefined => db.roles.find((role) => role.id === position.roleId && role.archivedAt === null)

export const clubRoles = (clubId: string) => db.roles.filter((role) => role.clubId === clubId && role.archivedAt === null)

export function roleHasAny(role: DbRole | undefined, codes: readonly string[]): boolean {
  return role !== undefined && codes.some((code) => role.permissions.includes(code))
}

/** Gỡ hoặc bật lại các quyền nhỏ ở role mẫu của CLB (dùng ở test). */
export function setTemplatePermission(clubId: string, kind: PositionRole, codes: readonly string[], enabled: boolean): void {
  const role = clubRoles(clubId).find((candidate) => candidate.templateKey === kind)
  if (!role) return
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
  if (scope.type === 'RECRUITMENT') return db.recruitments.some((row) => row.id === scope.id && row.clubId === clubId)
  if (scope.type === 'CLUB') return true
  if (scope.type === 'DEPARTMENT') return db.departments.some((department) => department.id === scope.id && department.clubId === clubId)
  const eventId = scope.type === 'EVENT' ? scope.id : eventOfSubcommittee(scope.id)
  return eventOf(eventId)?.clubId === clubId
}

/** Quyền ở phạm vi cha có hiệu lực xuống phạm vi con, không ngược lại hay ngang hàng (SRS 3.1, BR-ACL-02). */
function covers(scopeType: RoleScopeType, position: DbPosition, scope: AccessScope): boolean {
  if (scopeType === 'RECRUITMENT') return scope.type === 'RECRUITMENT' && scope.id === position.scopeId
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
export function can(userId: string, clubId: string, permission: PermissionRef, scope: AccessScope = CLUB_SCOPE): boolean {
  if (!scopeInClub(clubId, scope)) return false
  return positionsIn(userId, clubId).some((position) => positionAllows(position, [permission], scope))
}

/** Có quyền ở bất kỳ phạm vi nào của CLB, có thể giới hạn theo chức vụ (ví dụ Trưởng ban, Phó ban đề xuất chi từ Quỹ chung). */
export function canAnywhere(userId: string, clubId: string, permission: PermissionRef, roles: PositionRole[] = [...MATRIX_ROLES, 'EVENT_CUSTOM']): boolean {
  return positionsIn(userId, clubId).some((position) => {
    const role = roleOf(position)
    return roles.includes(position.role) && role !== undefined && roleHasAny(role, [permission]) && live(role.scopeType, position)
  })
}

export const canAny = (userId: string, clubId: string, codes: readonly PermissionRef[], scope?: AccessScope) => codes.some((code) => can(userId, clubId, code, scope))

/** Những người đang có quyền ở phạm vi, để gửi thông báo cần duyệt, chờ ghi sổ. */
export function holdersOf(clubId: string, permission: PermissionRef, scope: AccessScope = CLUB_SCOPE): string[] {
  if (!scopeInClub(clubId, scope)) return []
  const userIds = db.positions
    .filter((position) => position.clubId === clubId && isPositionEffective(position) && positionAllows(position, [permission], scope))
    .map((position) => position.userId)
  return [...new Set(userIds)]
}

const BOARD_TEMPLATES: PositionRole[] = ['PRESIDENT', 'VICE_PRESIDENT', 'TREASURER']

const SCOPES_REACHING: Record<AccessScope['type'], RoleScopeType[]> = {
  RECRUITMENT: ['CLUB', 'RECRUITMENT'],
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
export function forbidden(clubId: string, permission: PermissionRef, what: string, scope: AccessScope = CLUB_SCOPE): Response {
  const reaching = clubRoles(clubId)
    .filter((role) => SCOPES_REACHING[scope.type].includes(role.scopeType) && roleHasAny(role, [permission]))
    .toSorted((a, b) => a.level - b.level)
  const board = BOARD_TEMPLATES.every((key) => reaching.some((role) => role.templateKey === key))
  const names = [...(board ? ['ban chủ nhiệm'] : []), ...reaching.filter((role) => !board || !BOARD_TEMPLATES.includes(role.templateKey as PositionRole)).map((role) => role.name)]
  const detail = names.length === 0 ? `Hiện không role nào ở CLB được ${what}.` : `Chỉ ${rolesPhrase(names)} được ${what}.`
  return problem(403, detail, 'FORBIDDEN')
}

/** Thẩm quyền khi dùng một quyền: cấp nhỏ nhất trong các role còn hiệu lực có quyền đó (BR-ACL-04); null là không có quyền. */
export function authorityOf(userId: string, clubId: string, permission: PermissionRef, scope?: AccessScope): number | null {
  const levels = positionsIn(userId, clubId)
    .filter((position) => scope === undefined || positionAllows(position, [permission], scope))
    .map((position) => roleOf(position))
    .filter((role): role is DbRole => role !== undefined && roleHasAny(role, [permission]))
    .map((role) => role.level)
  return levels.length === 0 ? null : Math.min(...levels)
}

/** Cấp của một người trong CLB: cấp nhỏ nhất trong các role họ đang hoặc sắp giữ (BR-ACL-06); null là không giữ role nào. */
export function personLevelOf(userId: string, clubId: string, scope?: AccessScope): number | null {
  const levels = db.positions
    .filter((position) => position.userId === userId && position.clubId === clubId && isPositionListed(position))
    .filter((position) => scope === undefined || (() => { const role = roleOf(position); return role !== undefined && covers(role.scopeType, position, scope) })())
    .map((position) => roleOf(position)?.level)
    .filter((level): level is number => level !== undefined)
  return levels.length === 0 ? null : Math.min(...levels)
}

/** Người thao tác có thẩm quyền cao hơn hẳn cấp đích (số nhỏ hơn hẳn); đích không giữ role nào thì luôn được. */
export function outranks(actorId: string, clubId: string, permission: PermissionRef, targetLevel: number | null, scope?: AccessScope): boolean {
  const authority = authorityOf(actorId, clubId, permission, scope)
  return authority !== null && (targetLevel === null || targetLevel > authority)
}

export function levelBlocked(clubId: string, actorId: string, permission: PermissionRef, what: string): Response {
  const authority = authorityOf(actorId, clubId, permission)
  return problem(403, `Chỉ ${what} được với người hoặc role có cấp thấp hơn cấp của bạn${authority === null ? '' : ` (cấp ${authority})`}.`, 'LEVEL_TOO_HIGH')
}

export const templateRoleOfClub = (clubId: string, kind: PositionRole) => clubRoles(clubId).find((role) => role.templateKey === kind)
