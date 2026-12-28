import { http, HttpResponse } from 'msw'
import type { FieldError } from '@/api/apiError'
import type { EffectivePermissions, PermissionCatalog, PermissionGroupRequest, RoleList, RoleRequest, UpdateRoleRequest } from '@/features/org/model/roleTypes'
import { PERMISSION_MODULE_LABELS, PERMISSIONS, permissionOf, withDependencies, type PermissionModule, type RoleScopeType } from '@/shared/lib/permissionCatalog'
import { ROLE_COLORS, ROLE_TEMPLATES, type RoleColor } from '@/shared/lib/roleTemplates'
import { db, type DbPermissionGroup, type DbRole } from '../db'
import { authorityOf, can, clubRoles, forbidden, type PermissionRef } from '../mockAccess'
import { audit } from '../mockAudit'
import { API, currentUser, networkDelay, newId, problem, writer } from '../mockHttp'
import { canAccessClub, personRef } from '../mockMembers'
import { rolesTarget, notify } from '../mockNotifications'
import { isPositionListed, positionsIn } from '../mockPermissions'
import {
  activeGroups,
  grantableCodes,
  heldBy,
  holderIdsOf,
  invalidPermissions,
  outranksRole,
  roleAdminsRemain,
  roleScopeInUse,
  roleById,
  roleAdminCodes,
  sortRoles,
  toGroupView,
  toRoleView,
} from '../mockRoles'
import { templateRoleId } from '../seed/roleSeed'
import { nowIso } from '../mockTime'

const NAME_MIN = 2
const NAME_MAX = 50
const SCOPE_TYPES: RoleScopeType[] = ['CLUB', 'DEPARTMENT', 'EVENT', 'SUBCOMMITTEE', 'RECRUITMENT']
const LEVEL_MAX = 9

const notMember = () => problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
const roleNotFound = () => problem(404, 'Không tìm thấy role.', 'ROLE_NOT_FOUND')
const groupNotFound = () => problem(404, 'Không tìm thấy nhóm quyền.', 'GROUP_NOT_FOUND')
const conflict = (what: string) => problem(409, `${what} vừa được người khác cập nhật. Tải lại để xem bản mới nhất.`, 'VERSION_CONFLICT')
const levelTooHigh = (clubId: string, userId: string, code: PermissionRef, what: string) => {
  const authority = authorityOf(userId, clubId, code)
  return problem(403, `Chỉ ${what} có cấp thấp hơn cấp của bạn${authority === null ? '' : ` (cấp ${authority})`}.`, 'LEVEL_TOO_HIGH')
}

const text = (value: unknown) => (typeof value === 'string' ? value.trim() : '')
const codesOf = (value: unknown): string[] => (Array.isArray(value) ? [...new Set(value.filter((code): code is string => typeof code === 'string'))] : [])
const labelsOf = (codes: readonly string[]) => codes.map((code) => `${code} ${permissionOf(code)?.label ?? ''}`.trim()).join(', ')

function nameErrors(name: string, exceptId: string | null, list: Array<{ id: string; name: string }>): FieldError[] {
  if (name.length < NAME_MIN || name.length > NAME_MAX) return [{ field: 'name', message: `Tên từ ${NAME_MIN} đến ${NAME_MAX} ký tự.` }]
  const taken = list.some((item) => item.id !== exceptId && item.name.localeCompare(name, 'vi', { sensitivity: 'base' }) === 0)
  return taken ? [{ field: 'name', message: 'CLB đã có tên này.' }] : []
}

function catalog(): PermissionCatalog {
  return {
    modules: (Object.keys(PERMISSION_MODULE_LABELS) as PermissionModule[]).map((key) => ({ key, label: PERMISSION_MODULE_LABELS[key] })),
    permissions: PERMISSIONS,
  }
}

function roleList(clubId: string, userId: string): RoleList {
  const seesAll = can(userId, clubId, 'ORG-04')
  const roles = sortRoles(clubRoles(clubId).filter((role) => seesAll || heldBy(userId, role)))
  const present = new Set(clubRoles(clubId).map((role) => role.templateKey))
  const restorable = can(userId, clubId, 'ORG-07') ? ROLE_TEMPLATES.filter((template) => !present.has(template.key) && outranksRole(userId, clubId, 'ORG-07', template.level)) : []
  return {
    roles: roles.map((role) => toRoleView(role, userId)),
    missingTemplates: restorable.map((template) => template.name),
    grantable: seesAll ? [...grantableCodes(userId, clubId)] : [],
    authority: { create: authorityOf(userId, clubId, 'ORG-05'), edit: authorityOf(userId, clubId, 'ORG-06'), delete: authorityOf(userId, clubId, 'ORG-07') },
    allowedActions: [
      ...(can(userId, clubId, 'ORG-05') ? (['CREATE_ROLE'] as const) : []),
      ...(restorable.length > 0 ? (['RESTORE_TEMPLATES'] as const) : []),
      ...(can(userId, clubId, 'ORG-08') ? (['CREATE_GROUP'] as const) : []),
    ],
    seesAll,
  }
}

function permissionErrors(codes: string[], scopeType: RoleScopeType, changed: string[], grantable: Set<string>): FieldError[] {
  const invalid = invalidPermissions(codes, scopeType)
  const notMine = changed.filter((code) => !grantable.has(code))
  return [
    ...(invalid.unknown.length > 0 ? [{ field: 'permissions', message: `Không có trong danh mục quyền: ${invalid.unknown.join(', ')}.` }] : []),
    ...(invalid.scope.length > 0 ? [{ field: 'permissions', message: `Không gán được ở loại phạm vi này (BR-ACL-05): ${labelsOf(invalid.scope)}.` }] : []),
    ...(invalid.missingDependencies.length > 0 ? [{ field: 'permissions', message: `Thiếu quyền phụ thuộc: ${labelsOf(invalid.missingDependencies)}.` }] : []),
    ...(notMine.length > 0 ? [{ field: 'permissions', message: `Bạn chỉ bật, tắt được quyền mình đang có (BR-ACL-02): ${labelsOf(notMine)}.` }] : []),
  ]
}

function periodErrors(body: { validFrom?: string | null; validUntil?: string | null }): FieldError[] {
  const valid = (value: string | null | undefined) => value == null || (/^\d{4}-\d{2}-\d{2}$/.test(value) && !Number.isNaN(Date.parse(value)) && new Date(value).toISOString().slice(0, 10) === value)
  if (!valid(body.validFrom) || !valid(body.validUntil) || (body.validFrom && body.validUntil && body.validUntil < body.validFrom)) return [{ field: 'validUntil', message: 'Khoảng ngày hiệu lực role chưa hợp lệ.' }]
  return []
}

function snapshot(role: DbRole) {
  return { name: role.name, color: role.color, level: role.level, scopeType: role.scopeType, validFrom: role.validFrom ?? null, validUntil: role.validUntil ?? null, permissions: [...role.permissions] }
}

function notifyHolders(role: DbRole, actorId: string, title: string, body?: string) {
  const recipients = holderIdsOf(role).filter((userId) => userId !== actorId)
  if (recipients.length > 0) notify(recipients, { clubId: role.clubId, category: 'POSITION', title, body, target: rolesTarget(role.clubId), actorId })
}

function scopeNameOf(clubId: string, role: DbRole, scopeId: string): string {
  if (role.scopeType === 'RECRUITMENT') return db.recruitments.find((row) => row.id === scopeId && row.clubId === clubId)?.name ?? 'Đợt tuyển'
  if (role.scopeType === 'CLUB') return db.clubs.find((club) => club.id === clubId)?.name ?? 'CLB'
  if (role.scopeType === 'DEPARTMENT') return `Ban ${db.departments.find((department) => department.id === scopeId)?.name ?? ''}`.trim()
  if (role.scopeType === 'EVENT') return db.events.find((event) => event.id === scopeId)?.name ?? 'Sự kiện'
  return `Tiểu ban ${db.subcommittees.find((subcommittee) => subcommittee.id === scopeId)?.name ?? ''}`.trim()
}

function effectivePermissions(clubId: string, userId: string): EffectivePermissions {
  const held = positionsIn(userId, clubId)
    .map((position) => ({ position, role: db.roles.find((role) => role.id === position.roleId && role.archivedAt === null) }))
    .filter((entry): entry is { position: (typeof entry)['position']; role: DbRole } => entry.role !== undefined)
  const byCode = new Map<string, Set<string>>()
  for (const { role } of held) for (const code of role.permissions) byCode.set(code, (byCode.get(code) ?? new Set()).add(role.id))
  return {
    member: personRef(userId),
    roles: held
      .toSorted((a, b) => a.role.level - b.role.level)
      .map(({ position, role }) => ({ id: role.id, name: role.name, color: role.color, level: role.level, scopeType: role.scopeType, scopeName: scopeNameOf(clubId, role, position.scopeId) })),
    permissions: PERMISSIONS.filter((permission) => byCode.has(permission.code)).map((permission) => ({ code: permission.code, roleIds: [...(byCode.get(permission.code) ?? [])] })),
  }
}

export const roleHandlers = [
  http.get(`${API}/permission-catalog`, async () => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    return HttpResponse.json(catalog())
  }),

  http.get(`${API}/clubs/:clubId/roles`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    return HttpResponse.json(roleList(clubId, user.value.id))
  }),

  http.post(`${API}/clubs/:clubId/roles`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const userId = user.value.id
    const clubId = String(params.clubId)
    if (!canAccessClub(userId, clubId)) return notMember()
    if (!can(userId, clubId, 'ORG-05')) return forbidden(clubId, 'ORG-05', 'tạo role')
    const body = (await request.json()) as Partial<RoleRequest>
    const level = Number(body.level)
    const scopeType = body.scopeType as RoleScopeType
    const name = text(body.name)
    const permissions = codesOf(body.permissions)
    const shapeErrors: FieldError[] = [
      ...nameErrors(name, null, clubRoles(clubId)),
      ...periodErrors(body),
      ...(!ROLE_COLORS.includes(body.color as RoleColor) ? [{ field: 'color', message: 'Chọn một màu.' }] : []),
      ...(!Number.isInteger(level) || level < 1 || level > LEVEL_MAX ? [{ field: 'level', message: `Cấp là số nguyên từ 1 đến ${LEVEL_MAX}.` }] : []),
      ...(!SCOPE_TYPES.includes(scopeType) ? [{ field: 'scopeType', message: 'Chọn loại phạm vi.' }] : []),
    ]
    if (scopeType === 'RECRUITMENT') return problem(400, 'Phạm vi đợt tuyển hiện dùng cho mẫu Giám khảo.', 'VALIDATION')
    if (shapeErrors.length > 0) return problem(400, 'Thông tin role chưa hợp lệ.', 'VALIDATION', shapeErrors)
    if (!outranksRole(userId, clubId, 'ORG-05', level)) return levelTooHigh(clubId, userId, 'ORG-05', 'tạo role')
    const errors = permissionErrors(permissions, scopeType, permissions, grantableCodes(userId, clubId))
    if (errors.length > 0) return problem(400, 'Danh sách quyền chưa hợp lệ.', 'VALIDATION', errors)
    const role: DbRole = {
      id: newId('role'),
      clubId,
      templateKey: null,
      validFrom: body.validFrom ?? null,
      validUntil: body.validUntil ?? null,
      name,
      color: body.color as RoleColor,
      level,
      scopeType,
      permissions: withDependencies(permissions),
      createdBy: userId,
      createdAt: nowIso(),
      archivedAt: null,
      version: 1,
    }
    db.roles.push(role)
    audit({ actorId: userId, clubId, action: 'CREATE_ROLE', objectType: 'ROLE', objectId: role.id, objectLabel: role.name, before: null, after: snapshot(role), reason: null })
    return HttpResponse.json(toRoleView(role, userId), { status: 201 })
  }),

  http.patch(`${API}/clubs/:clubId/roles/:roleId`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const userId = user.value.id
    const clubId = String(params.clubId)
    if (!canAccessClub(userId, clubId)) return notMember()
    if (!can(userId, clubId, 'ORG-06')) return forbidden(clubId, 'ORG-06', 'sửa role')
    const role = roleById(clubId, params.roleId)
    if (!role) return roleNotFound()
    if (!outranksRole(userId, clubId, 'ORG-06', role.level)) return levelTooHigh(clubId, userId, 'ORG-06', 'sửa role')
    const body = (await request.json()) as Partial<UpdateRoleRequest>
    if (body.version !== role.version) return conflict('Role')
    const name = text(body.name)
    const level = Number(body.level)
    const permissions = codesOf(body.permissions)
    const shapeErrors: FieldError[] = [
      ...nameErrors(name, role.id, clubRoles(clubId)),
      ...periodErrors(body),
      ...(!ROLE_COLORS.includes(body.color as RoleColor) ? [{ field: 'color', message: 'Chọn một màu.' }] : []),
      ...(!Number.isInteger(level) || level < 1 || level > LEVEL_MAX ? [{ field: 'level', message: `Cấp là số nguyên từ 1 đến ${LEVEL_MAX}.` }] : []),
    ]
    if (shapeErrors.length > 0) return problem(400, 'Thông tin role chưa hợp lệ.', 'VALIDATION', shapeErrors)
    const nextScope = body.scopeType ?? role.scopeType
    const scopeChanged = nextScope !== role.scopeType
    const periodChanged = (body.validFrom ?? null) !== (role.validFrom ?? null) || (body.validUntil ?? null) !== (role.validUntil ?? null)
    if (!SCOPE_TYPES.includes(nextScope)) return problem(400, 'Chọn loại phạm vi hợp lệ.', 'VALIDATION')
    if (scopeChanged && nextScope === 'RECRUITMENT') return problem(400, 'Phạm vi đợt tuyển chỉ dành cho role Giám khảo mẫu.', 'VALIDATION')
    const own = heldBy(userId, role)
    const removed = role.permissions.filter((code) => !permissions.includes(code))
    const added = permissions.filter((code) => !role.permissions.includes(code))
    if ((own && (removed.length > 0 || level !== role.level)) || ((scopeChanged || periodChanged) && db.positions.some((position) => position.roleId === role.id && position.userId === userId && isPositionListed(position)))) {
      return problem(403, 'Đây là role bạn đang giữ: chỉ được thêm quyền, không tắt quyền, đổi cấp, phạm vi hoặc thời hạn (BR-ACL-07).', 'OWN_ROLE')
    }
    if (scopeChanged && (role.templateKey !== null || roleScopeInUse(role))) return problem(422, 'Role mẫu hoặc role còn chức vụ không đổi được phạm vi.', 'ROLE_IN_USE')
    if (level !== role.level && !outranksRole(userId, clubId, 'ORG-06', level)) return levelTooHigh(clubId, userId, 'ORG-06', 'chuyển role sang cấp')
    const errors = permissionErrors(permissions, nextScope, scopeChanged || periodChanged ? permissions : [...added, ...removed], grantableCodes(userId, clubId))
    if (errors.length > 0) return problem(400, 'Danh sách quyền chưa hợp lệ.', 'VALIDATION', errors)
    if (!roleAdminsRemain(clubId, role.id, permissions)) {
      return problem(422, `CLB phải luôn còn người giữ role có cả ${roleAdminCodes.join(' và ')} (Sửa role và Gán chức vụ, BR-ORG-02).`, 'LAST_ROLE_ADMIN')
    }
    const before = snapshot(role)
    Object.assign(role, { name, color: body.color as RoleColor, level, scopeType: nextScope, validFrom: body.validFrom ?? null, validUntil: body.validUntil ?? null, permissions: withDependencies(permissions), version: role.version + 1 })
    if (!roleAdminsRemain(clubId, role.id, permissions)) {
      Object.assign(role, before, { version: role.version - 1 })
      return problem(422, 'CLB phải luôn còn người có quyền quản trị role.', 'LAST_ROLE_ADMIN')
    }
    audit({ actorId: userId, clubId, action: 'UPDATE_ROLE', objectType: 'ROLE', objectId: role.id, objectLabel: role.name, before, after: snapshot(role), reason: null })
    if (added.length > 0 || removed.length > 0 || level !== before.level || scopeChanged || periodChanged) {
      notifyHolders(role, userId, `Role ${role.name} của bạn vừa được sửa`, [added.length > 0 ? `Thêm ${added.length} quyền` : '', removed.length > 0 ? `bỏ ${removed.length} quyền` : '', level !== before.level ? `cấp ${before.level} → ${level}` : ''].filter(Boolean).join(', '))
    }
    return HttpResponse.json(toRoleView(role, userId))
  }),

  http.post(`${API}/clubs/:clubId/roles/:roleId/archiving`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const userId = user.value.id
    const clubId = String(params.clubId)
    if (!canAccessClub(userId, clubId)) return notMember()
    if (!can(userId, clubId, 'ORG-07')) return forbidden(clubId, 'ORG-07', 'xóa role')
    const role = roleById(clubId, params.roleId)
    if (!role) return roleNotFound()
    if (!outranksRole(userId, clubId, 'ORG-07', role.level)) return levelTooHigh(clubId, userId, 'ORG-07', 'xóa role')
    const body = (await request.json()) as { version?: unknown }
    if (body.version !== role.version) return conflict('Role')
    if (heldBy(userId, role)) return problem(403, 'Không xóa role mình đang giữ (BR-ACL-07).', 'OWN_ROLE')
    const holders = holderIdsOf(role).length
    if (holders > 0) return problem(422, `Còn ${holders} người giữ role này; thu hồi hết rồi mới xóa được (BR-ACL-09).`, 'ROLE_IN_USE')
    role.archivedAt = nowIso()
    role.version += 1
    audit({ actorId: userId, clubId, action: 'ARCHIVE_ROLE', objectType: 'ROLE', objectId: role.id, objectLabel: role.name, before: snapshot(role), after: null, reason: null })
    return new HttpResponse(null, { status: 204 })
  }),

  http.post(`${API}/clubs/:clubId/roles/template-restoration`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const userId = user.value.id
    const clubId = String(params.clubId)
    if (!canAccessClub(userId, clubId)) return notMember()
    if (!can(userId, clubId, 'ORG-07')) return forbidden(clubId, 'ORG-07', 'khôi phục role mẫu')
    const present = new Set(clubRoles(clubId).map((role) => role.templateKey))
    const missing = ROLE_TEMPLATES.filter((template) => !present.has(template.key) && outranksRole(userId, clubId, 'ORG-07', template.level))
    if (missing.length === 0) return problem(422, 'CLB đang có đủ role mẫu bạn khôi phục được.', 'NOTHING_TO_RESTORE')
    if (missing.some((template) => clubRoles(clubId).some((role) => role.name.localeCompare(template.name, 'vi', { sensitivity: 'base' }) === 0))) {
      return problem(400, 'Tên role mẫu trùng với role đang có.', 'VALIDATION', [{ field: 'name', message: 'CLB đã có tên này.' }])
    }
    const at = nowIso()
    const restored = missing.map((template): DbRole => {
      const baseId = templateRoleId(clubId, template.key)
      const taken = db.roles.filter((role) => role.id === baseId || role.id.startsWith(`${baseId}-`)).length
      return {
        id: taken === 0 ? baseId : `${baseId}-${taken + 1}`,
        clubId,
        templateKey: template.key,
        name: template.name,
        color: template.color,
        level: template.level,
        scopeType: template.scopeType,
        permissions: [...template.permissions],
        createdBy: userId,
        createdAt: at,
        archivedAt: null,
        version: 1,
      }
    })
    db.roles.push(...restored)
    for (const role of restored) {
      audit({ actorId: userId, clubId, action: 'RESTORE_ROLE_TEMPLATE', objectType: 'ROLE', objectId: role.id, objectLabel: role.name, before: null, after: snapshot(role), reason: null })
    }
    return HttpResponse.json(roleList(clubId, userId))
  }),

  http.get(`${API}/clubs/:clubId/permission-groups`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!can(user.value.id, clubId, 'ORG-04')) return forbidden(clubId, 'ORG-04', 'xem nhóm quyền')
    return HttpResponse.json(activeGroups(clubId).toSorted((a, b) => a.name.localeCompare(b.name, 'vi')).map((group) => toGroupView(group, user.value.id)))
  }),

  http.post(`${API}/clubs/:clubId/permission-groups`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const userId = user.value.id
    const clubId = String(params.clubId)
    if (!canAccessClub(userId, clubId)) return notMember()
    if (!can(userId, clubId, 'ORG-08')) return forbidden(clubId, 'ORG-08', 'tạo nhóm quyền')
    const body = (await request.json()) as Partial<PermissionGroupRequest>
    const name = text(body.name)
    const permissions = codesOf(body.permissions)
    const grantable = grantableCodes(userId, clubId)
    const errors: FieldError[] = [
      ...nameErrors(name, null, activeGroups(clubId)),
      ...(permissions.length === 0 ? [{ field: 'permissions', message: 'Chọn ít nhất một quyền.' }] : []),
      ...groupPermissionErrors(permissions, permissions, grantable),
    ]
    if (errors.length > 0) return problem(400, 'Thông tin nhóm quyền chưa hợp lệ.', 'VALIDATION', errors)
    const group: DbPermissionGroup = { id: newId('pg'), clubId, name, permissions: orderCodes(permissions), createdBy: userId, createdAt: nowIso(), archivedAt: null, version: 1 }
    db.permissionGroups.push(group)
    audit({ actorId: userId, clubId, action: 'CREATE_PERMISSION_GROUP', objectType: 'PERMISSION_GROUP', objectId: group.id, objectLabel: group.name, before: null, after: { name, permissions: group.permissions }, reason: null })
    return HttpResponse.json(toGroupView(group, userId), { status: 201 })
  }),

  http.patch(`${API}/clubs/:clubId/permission-groups/:groupId`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const userId = user.value.id
    const clubId = String(params.clubId)
    if (!canAccessClub(userId, clubId)) return notMember()
    if (!can(userId, clubId, 'ORG-09')) return forbidden(clubId, 'ORG-09', 'sửa nhóm quyền')
    const group = activeGroups(clubId).find((candidate) => candidate.id === params.groupId)
    if (!group) return groupNotFound()
    const body = (await request.json()) as Partial<PermissionGroupRequest> & { version?: unknown }
    if (body.version !== group.version) return conflict('Nhóm quyền')
    const name = text(body.name)
    const permissions = codesOf(body.permissions)
    const changed = [...permissions.filter((code) => !group.permissions.includes(code)), ...group.permissions.filter((code) => !permissions.includes(code))]
    const errors: FieldError[] = [
      ...nameErrors(name, group.id, activeGroups(clubId)),
      ...(permissions.length === 0 ? [{ field: 'permissions', message: 'Chọn ít nhất một quyền.' }] : []),
      ...groupPermissionErrors(permissions, changed, grantableCodes(userId, clubId)),
    ]
    if (errors.length > 0) return problem(400, 'Thông tin nhóm quyền chưa hợp lệ.', 'VALIDATION', errors)
    const before = { name: group.name, permissions: [...group.permissions] }
    Object.assign(group, { name, permissions: orderCodes(permissions), version: group.version + 1 })
    audit({ actorId: userId, clubId, action: 'UPDATE_PERMISSION_GROUP', objectType: 'PERMISSION_GROUP', objectId: group.id, objectLabel: group.name, before, after: { name, permissions: group.permissions }, reason: null })
    return HttpResponse.json(toGroupView(group, userId))
  }),

  http.post(`${API}/clubs/:clubId/permission-groups/:groupId/archiving`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const userId = user.value.id
    const clubId = String(params.clubId)
    if (!canAccessClub(userId, clubId)) return notMember()
    if (!can(userId, clubId, 'ORG-10')) return forbidden(clubId, 'ORG-10', 'xóa nhóm quyền')
    const group = activeGroups(clubId).find((candidate) => candidate.id === params.groupId)
    if (!group) return groupNotFound()
    const body = (await request.json()) as { version?: unknown }
    if (body.version !== group.version) return conflict('Nhóm quyền')
    group.archivedAt = nowIso()
    group.version += 1
    audit({ actorId: userId, clubId, action: 'ARCHIVE_PERMISSION_GROUP', objectType: 'PERMISSION_GROUP', objectId: group.id, objectLabel: group.name, before: { name: group.name, permissions: [...group.permissions] }, after: null, reason: null })
    return new HttpResponse(null, { status: 204 })
  }),

  http.get(`${API}/clubs/:clubId/effective-permissions`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const target = new URL(request.url).searchParams.get('userId') ?? user.value.id
    if (target !== user.value.id && !can(user.value.id, clubId, 'ORG-04')) return forbidden(clubId, 'ORG-04', 'xem quyền của thành viên khác')
    if (!canAccessClub(target, clubId)) return problem(404, 'Người này không thuộc CLB.', 'MEMBER_NOT_FOUND')
    return HttpResponse.json(effectivePermissions(clubId, target))
  }),
]

function groupPermissionErrors(codes: string[], changed: string[], grantable: Set<string>): FieldError[] {
  const unknown = codes.filter((code) => !permissionOf(code))
  const notMine = changed.filter((code) => permissionOf(code) && !grantable.has(code))
  return [
    ...(unknown.length > 0 ? [{ field: 'permissions', message: `Không có trong danh mục quyền: ${unknown.join(', ')}.` }] : []),
    ...(notMine.length > 0 ? [{ field: 'permissions', message: `Bạn chỉ gom được quyền mình đang có (BR-ACL-02): ${labelsOf(notMine)}.` }] : []),
  ]
}

const orderCodes = (codes: readonly string[]) => PERMISSIONS.map((permission) => permission.code).filter((code) => codes.includes(code))

