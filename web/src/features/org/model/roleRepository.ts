import { httpClient } from '@/api/httpClient'
import type {
  EffectivePermissions,
  PermissionCatalog,
  PermissionGroupRequest,
  PermissionGroupView,
  RoleList,
  RoleRequest,
  RoleView,
  UpdateRoleRequest,
} from './roleTypes'

const club = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}`
const role = (clubId: string, roleId: string) => `${club(clubId)}/roles/${encodeURIComponent(roleId)}`
const group = (clubId: string, groupId: string) => `${club(clubId)}/permission-groups/${encodeURIComponent(groupId)}`

export const roleRepository = {
  catalog: () => httpClient.get<PermissionCatalog>('/permission-catalog'),
  roles: (clubId: string) => httpClient.get<RoleList>(`${club(clubId)}/roles`),
  createRole: (clubId: string, request: RoleRequest) => httpClient.post<RoleView>(`${club(clubId)}/roles`, request),
  updateRole: (clubId: string, roleId: string, request: UpdateRoleRequest) => httpClient.patch<RoleView>(role(clubId, roleId), request),
  archiveRole: (clubId: string, roleId: string, version: number) => httpClient.post<void>(`${role(clubId, roleId)}/archiving`, { version }),
  restoreTemplates: (clubId: string) => httpClient.post<RoleList>(`${club(clubId)}/roles/template-restoration`, {}),
  groups: (clubId: string) => httpClient.get<PermissionGroupView[]>(`${club(clubId)}/permission-groups`),
  createGroup: (clubId: string, request: PermissionGroupRequest) => httpClient.post<PermissionGroupView>(`${club(clubId)}/permission-groups`, request),
  updateGroup: (clubId: string, groupId: string, request: PermissionGroupRequest & { version: number }) =>
    httpClient.patch<PermissionGroupView>(group(clubId, groupId), request),
  archiveGroup: (clubId: string, groupId: string, version: number) => httpClient.post<void>(`${group(clubId, groupId)}/archiving`, { version }),
  effectivePermissions: (clubId: string, userId?: string) =>
    httpClient.get<EffectivePermissions>(`${club(clubId)}/effective-permissions`, { query: { userId } }),
}
