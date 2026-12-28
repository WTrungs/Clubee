import { dependentsOf, PERMISSION_CODES, permissionOf, withDependencies, type PermissionDefinition, type PermissionModule, type RoleScopeType } from '@/shared/lib/permissionCatalog'

export type ModuleState = 'ON' | 'PARTIAL' | 'OFF'

export type EditorLockReason = 'NOT_GRANTABLE' | 'SCOPE' | 'OWN_ROLE' | 'DEPENDENT_LOCKED' | 'READ_ONLY'

export interface EditorContext {
  scopeType: RoleScopeType
  grantable: ReadonlySet<string>
  original: ReadonlySet<string>
  ownRole: boolean
  readOnly: boolean
}

const SCOPE_NAMES: Record<RoleScopeType, string> = {
  CLUB: 'CLB',
  DEPARTMENT: 'ban',
  EVENT: 'sự kiện',
  SUBCOMMITTEE: 'tiểu ban',
  RECRUITMENT: 'đợt tuyển',
}

export const scopeTypeLabel: Record<RoleScopeType, string> = {
  CLUB: 'Cả CLB',
  DEPARTMENT: 'Theo ban',
  EVENT: 'Theo sự kiện',
  SUBCOMMITTEE: 'Theo tiểu ban',
  RECRUITMENT: 'Theo đợt tuyển',
}

export function lockReasonText(reason: EditorLockReason, permission: PermissionDefinition | undefined): string {
  if (reason === 'SCOPE') {
    const scopes = (permission?.scopes ?? []).map((scope) => SCOPE_NAMES[scope]).join(', ')
    return `Quyền này chỉ gán ở phạm vi ${scopes} (BR-ACL-05).`
  }
  if (reason === 'OWN_ROLE') return 'Đây là role bạn đang giữ: chỉ được thêm quyền, không tắt quyền (BR-ACL-07).'
  if (reason === 'DEPENDENT_LOCKED') return 'Có quyền dựa trên quyền này mà bạn không tắt được.'
  if (reason === 'READ_ONLY') return 'Cấp của role không thấp hơn thẩm quyền của bạn nên chỉ xem được.'
  return 'Bạn không có quyền này nên không bật, tắt được (BR-ACL-02).'
}

function baseLock(code: string, enabled: ReadonlySet<string>, context: EditorContext): EditorLockReason | null {
  if (context.readOnly) return 'READ_ONLY'
  const permission = permissionOf(code)
  if (!permission) return 'NOT_GRANTABLE'
  const on = enabled.has(code)
  if (!on && !permission.scopes.includes(context.scopeType)) return 'SCOPE'
  if (!context.grantable.has(code)) return 'NOT_GRANTABLE'
  if (on && context.ownRole && context.original.has(code)) return 'OWN_ROLE'
  return null
}

export function lockReasonOf(code: string, enabled: ReadonlySet<string>, context: EditorContext): EditorLockReason | null {
  const own = baseLock(code, enabled, context)
  if (own) return own
  if (enabled.has(code) && dependentsOf(code).some((dependent) => enabled.has(dependent) && baseLock(dependent, enabled, context) !== null)) return 'DEPENDENT_LOCKED'
  if (!enabled.has(code)) {
    for (const dependency of withDependencies([code])) {
      if (dependency === code || enabled.has(dependency)) continue
      const locked = baseLock(dependency, enabled, context)
      if (locked) return locked
    }
  }
  return null
}

export function moduleState(codes: readonly string[], enabled: ReadonlySet<string>): ModuleState {
  const count = codes.filter((code) => enabled.has(code)).length
  if (count === 0) return 'OFF'
  return count === codes.length ? 'ON' : 'PARTIAL'
}

const ordered = (codes: Iterable<string>) => {
  const set = new Set(codes)
  return PERMISSION_CODES.filter((code) => set.has(code))
}

export function groupTogglePlan(codes: readonly string[], next: boolean, enabled: ReadonlySet<string>, context: EditorContext) {
  const affected = next
    ? [...new Set([...codes, ...withDependencies(codes)])].filter((code) => !enabled.has(code))
    : [...new Set(codes.flatMap((code) => [code, ...dependentsOf(code)]))].filter((code) => enabled.has(code))
  const blocked = affected.flatMap((code) => {
    const reason = baseLock(code, enabled, context)
    return reason ? [{ code, reason }] : []
  })
  return {
    blocked,
    removed: next ? [] : ordered(affected),
    next: blocked.length > 0
      ? ordered(enabled)
      : next ? ordered([...enabled, ...affected]) : ordered([...enabled].filter((code) => !affected.includes(code))),
  }
}

export function enableCodes(codes: readonly string[], enabled: ReadonlySet<string>, context: EditorContext): string[] {
  const allowed = codes.filter((code) => enabled.has(code) || lockReasonOf(code, enabled, context) === null)
  const added = withDependencies(allowed).filter((code) => !enabled.has(code) && context.grantable.has(code) && permissionOf(code)?.scopes.includes(context.scopeType))
  return ordered([...enabled, ...added])
}

export interface DisablePlan {
  next: string[]
  cascaded: string[]
}

export function disableCodes(codes: readonly string[], enabled: ReadonlySet<string>, context: EditorContext): DisablePlan {
  const targets = codes.filter((code) => enabled.has(code) && lockReasonOf(code, enabled, context) === null)
  const removed = new Set(targets)
  for (const code of targets) for (const dependent of dependentsOf(code)) if (enabled.has(dependent)) removed.add(dependent)
  const cascaded = ordered([...removed].filter((code) => !targets.includes(code)))
  return { next: ordered([...enabled].filter((code) => !removed.has(code))), cascaded }
}

export function groupByModule(permissions: readonly PermissionDefinition[]): Map<PermissionModule, PermissionDefinition[]> {
  const result = new Map<PermissionModule, PermissionDefinition[]>()
  for (const permission of permissions) result.set(permission.module, [...(result.get(permission.module) ?? []), permission])
  return result
}

export function startingPermissions(source: readonly string[], scopeType: RoleScopeType, grantable: ReadonlySet<string>): string[] {
  const usable = source.filter((code) => grantable.has(code) && permissionOf(code)?.scopes.includes(scopeType))
  return withDependencies(usable).filter((code) => grantable.has(code) && permissionOf(code)?.scopes.includes(scopeType))
}

export function changeSummary(before: readonly string[], after: readonly string[]): { added: string[]; removed: string[] } {
  return { added: after.filter((code) => !before.includes(code)), removed: before.filter((code) => !after.includes(code)) }
}

export function matchesPermission(permission: PermissionDefinition, keyword: string): boolean {
  const query = keyword.trim().toLocaleLowerCase('vi')
  if (!query) return true
  return `${permission.code} ${permission.label}`.toLocaleLowerCase('vi').includes(query)
}
