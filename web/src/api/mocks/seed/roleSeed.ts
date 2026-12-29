import type { RoleScopeType } from '@/shared/lib/permissionCatalog'
import { ROLE_TEMPLATES, type RoleColor, type RoleTemplateKey } from '@/shared/lib/roleTemplates'

export interface DbRole {
  id: string
  clubId: string
  templateKey: RoleTemplateKey | null
  name: string
  color: RoleColor
  level: number
  validFrom?: string | null
  validUntil?: string | null
  scopeType: RoleScopeType
  permissions: string[]
  createdBy: string | null
  createdAt: string
  archivedAt: string | null
  version: number
}

export interface DbPermissionGroup {
  id: string
  clubId: string
  name: string
  permissions: string[]
  createdBy: string | null
  createdAt: string
  archivedAt: string | null
  version: number
}

export const templateRoleId = (clubId: string, key: RoleTemplateKey) => `role-${clubId}-${key.toLowerCase().replaceAll('_', '-')}`

export function templateRolesFor(clubId: string, createdAt: string, createdBy: string | null = null): DbRole[] {
  return ROLE_TEMPLATES.map((template) => ({
    id: templateRoleId(clubId, template.key),
    clubId,
    templateKey: template.key,
    name: template.name,
    color: template.color,
    level: template.level,
    scopeType: template.scopeType,
    permissions: [...template.permissions],
    createdBy,
    createdAt,
    archivedAt: null,
    version: 1,
  }))
}

export function createRoleSeed(clubIds: string[], createdAt: string): DbRole[] {
  return [
    ...clubIds.flatMap((clubId) => templateRolesFor(clubId, createdAt)),
    {
      id: 'role-c-guitar-secretary',
      clubId: 'c-guitar',
      templateKey: null,
      name: 'Thư ký',
      color: 'violet',
      level: 4,
      scopeType: 'CLUB',
      permissions: ['NOT-01', 'NOT-02', 'DOC-01', 'DOC-02', 'DOC-03', 'CLB-04', 'CLB-05', 'CLB-06'],
      createdBy: 'u-anh',
      createdAt,
      archivedAt: null,
      version: 1,
    },
  ]
}

export function createPermissionGroupSeed(clubIds: string[], createdAt: string): DbPermissionGroup[] {
  return clubIds.flatMap((clubId) => [
    { id: `pg-${clubId}-members`, clubId, name: 'Quản lý thành viên', permissions: ['MEM-02', 'MEM-03', 'MEM-05', 'MEM-06', 'MEM-07', 'MEM-09', 'MEM-10', 'MEM-11'], createdBy: null, createdAt, archivedAt: null, version: 1 },
    { id: `pg-${clubId}-media`, clubId, name: 'Truyền thông', permissions: ['NOT-01', 'NOT-02', 'CLB-04', 'CLB-05', 'CLB-06', 'CLB-07'], createdBy: null, createdAt, archivedAt: null, version: 1 },
    { id: `pg-${clubId}-finance`, clubId, name: 'Tài chính cơ bản', permissions: ['FIN-01', 'FIN-07', 'FIN-13', 'FIN-14', 'FIN-15'], createdBy: null, createdAt, archivedAt: null, version: 1 },
  ])
}
