import type { PersonRef } from '@/api/commonTypes'
import type { PermissionDefinition, PermissionModule, RoleScopeType } from '@/shared/lib/permissionCatalog'
import type { RoleColor, RoleTemplateKey } from '@/shared/lib/roleTemplates'

export type RoleAction = 'EDIT' | 'DELETE'

export type RoleLockReason = 'NOT_GRANTABLE' | 'SCOPE' | 'OWN_ROLE'

export interface RoleView {
  id: string
  name: string
  color: RoleColor
  level: number
  scopeType: RoleScopeType
  validFrom?: string | null
  validUntil?: string | null
  scopeEditable?: boolean
  periodEditable?: boolean
  templateKey: RoleTemplateKey | null
  permissions: string[]
  holderCount: number
  heldByMe: boolean
  createdBy: PersonRef | null
  createdAt: string
  allowedActions: RoleAction[]
  version: number
}

export type RoleListAction = 'CREATE_ROLE' | 'RESTORE_TEMPLATES' | 'CREATE_GROUP'

export interface RoleAuthority {
  create: number | null
  edit: number | null
  delete: number | null
}

export interface RoleList {
  roles: RoleView[]
  missingTemplates: string[]
  grantable: string[]
  authority: RoleAuthority
  allowedActions: RoleListAction[]
  seesAll: boolean
}

export interface RoleRequest {
  validFrom?: string | null
  validUntil?: string | null
  name: string
  color: RoleColor
  level: number
  scopeType: RoleScopeType
  permissions: string[]
}

export interface UpdateRoleRequest extends Omit<RoleRequest, 'scopeType'> {
  scopeType?: RoleScopeType
  version: number
}

export interface PermissionGroupView {
  id: string
  name: string
  permissions: string[]
  createdBy: PersonRef | null
  createdAt: string
  allowedActions: RoleAction[]
  usableCodes: string[]
  version: number
}

export interface PermissionGroupRequest {
  name: string
  permissions: string[]
}

export interface PermissionCatalog {
  modules: Array<{ key: PermissionModule; label: string }>
  permissions: PermissionDefinition[]
}

export interface EffectivePermission {
  code: string
  roleIds: string[]
}

export interface EffectivePermissions {
  member: PersonRef
  roles: Array<Pick<RoleView, 'id' | 'name' | 'color' | 'level' | 'scopeType'> & { scopeName: string }>
  permissions: EffectivePermission[]
}
