import type { PermissionGroupView, RoleAction, RoleLockReason, RoleView } from '@/features/org/model/roleTypes'
import { permissionOf, withDependencies, type RoleScopeType } from '@/shared/lib/permissionCatalog'
import { db, type DbPermissionGroup, type DbRole } from './db'
import { authorityOf, can, clubRoles, type PermissionRef } from './mockAccess'
import { isPositionListed, isPositionOpen, positionsIn, presidentsCoverTerm } from './mockPermissions'
import { personRef } from './mockMembers'

export const roleAdminCodes = ['ORG-06', 'ORG-11']

export const activeGroups = (clubId: string) => db.permissionGroups.filter((group) => group.clubId === clubId && group.archivedAt === null)

export const roleById = (clubId: string, roleId: unknown) => clubRoles(clubId).find((role) => role.id === roleId)

export const holderIdsOf = (role: DbRole) => [...new Set(db.positions.filter((position) => position.roleId === role.id && isPositionListed(position)).map((position) => position.userId))]

export const roleScopeInUse = (role: DbRole) => db.positions.some((position) => position.roleId === role.id && (isPositionListed(position) || isPositionOpen(position)))

export const heldBy = (userId: string, role: DbRole) => positionsIn(userId, role.clubId).some((position) => position.roleId === role.id)

export function grantableCodes(userId: string, clubId: string): Set<string> {
  const codes = new Set<string>()
  for (const position of positionsIn(userId, clubId)) {
    const role = db.roles.find((candidate) => candidate.id === position.roleId && candidate.archivedAt === null)
    if (role?.scopeType === 'CLUB') role.permissions.forEach((code) => codes.add(code))
  }
  return codes
}

export function outranksRole(userId: string, clubId: string, code: PermissionRef, level: number): boolean {
  const authority = authorityOf(userId, clubId, code)
  return authority !== null && level > authority
}

export function roleActions(userId: string, role: DbRole): RoleAction[] {
  const mine = heldBy(userId, role)
  const editable = can(userId, role.clubId, 'ORG-06') && outranksRole(userId, role.clubId, 'ORG-06', role.level)
  const deletable = can(userId, role.clubId, 'ORG-07') && outranksRole(userId, role.clubId, 'ORG-07', role.level) && !mine && holderIdsOf(role).length === 0
  return [...(editable ? (['EDIT'] as const) : []), ...(deletable ? (['DELETE'] as const) : [])]
}

export function lockReasonOf(code: string, scopeType: RoleScopeType, grantable: Set<string>, ownRole: boolean, enabled: boolean): RoleLockReason | null {
  const permission = permissionOf(code)
  if (!permission) return 'NOT_GRANTABLE'
  if (!enabled && !permission.scopes.includes(scopeType)) return 'SCOPE'
  if (!grantable.has(code)) return 'NOT_GRANTABLE'
  if (ownRole && enabled) return 'OWN_ROLE'
  return null
}

export function toRoleView(role: DbRole, viewerId: string): RoleView {
  return {
    id: role.id,
    name: role.name,
    color: role.color,
    level: role.level,
    scopeType: role.scopeType,
    templateKey: role.templateKey,
    permissions: [...role.permissions],
    holderCount: holderIdsOf(role).length,
    heldByMe: heldBy(viewerId, role),
    createdBy: role.createdBy ? personRef(role.createdBy) : null,
    createdAt: role.createdAt,
    allowedActions: roleActions(viewerId, role),
    version: role.version,
    periodEditable: !db.positions.some((position) => position.roleId === role.id && position.userId === viewerId && isPositionListed(position)),
    validFrom: role.validFrom ?? null,
    validUntil: role.validUntil ?? null,
    scopeEditable: role.templateKey === null && !heldBy(viewerId, role) && !roleScopeInUse(role),
  }
}

export function toGroupView(group: DbPermissionGroup, viewerId: string): PermissionGroupView {
  const grantable = grantableCodes(viewerId, group.clubId)
  const editable = can(viewerId, group.clubId, 'ORG-09')
  return {
    id: group.id,
    name: group.name,
    permissions: [...group.permissions],
    createdBy: group.createdBy ? personRef(group.createdBy) : null,
    createdAt: group.createdAt,
    allowedActions: [...(editable ? (['EDIT'] as const) : []), ...(can(viewerId, group.clubId, 'ORG-10') ? (['DELETE'] as const) : [])],
    usableCodes: group.permissions.filter((code) => grantable.has(code)),
    version: group.version,
  }
}

export function roleAdminsRemain(clubId: string, roleId: string, nextPermissions: readonly string[] | null): boolean {
  const role = db.roles.find((candidate) => candidate.id === roleId)
  if (!role) return false
  const previous = role.permissions
  role.permissions = nextPermissions === null ? [] : [...nextPermissions]
  try {
    return presidentsCoverTerm(clubId, () => false)
  } finally {
    role.permissions = previous
  }
}

export function invalidPermissions(codes: readonly string[], scopeType: RoleScopeType): { unknown: string[]; scope: string[]; missingDependencies: string[] } {
  const unknown = codes.filter((code) => !permissionOf(code))
  const scope = codes.filter((code) => permissionOf(code) && !permissionOf(code)?.scopes.includes(scopeType))
  const missingDependencies = withDependencies(codes).filter((code) => !codes.includes(code))
  return { unknown, scope, missingDependencies }
}

export const sortRoles = (roles: DbRole[]) => roles.toSorted((a, b) => a.level - b.level || a.name.localeCompare(b.name, 'vi'))
