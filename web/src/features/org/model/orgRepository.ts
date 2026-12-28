import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type {
  CloseDepartmentRequest,
  CreatePositionRequest,
  Department,
  DepartmentRequest,
  DepartmentStatus,
  Position,
  PositionCandidate,
  PositionQuery,
  PersonnelChangeList,
  PersonnelChangeQuery,
  AssignableRole,
  AssignableRoleOption,
  RevokePositionRequest,
  UpdateDepartmentRequest,
} from './orgTypes'

const club = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}`
const department = (clubId: string, departmentId: string) => `${club(clubId)}/departments/${encodeURIComponent(departmentId)}`

export const orgRepository = {
  /** FR-ORG-01: ban đã đóng vẫn tra cứu được qua `status=CLOSED`. */
  departments: (clubId: string, status: DepartmentStatus) => httpClient.get<Department[]>(`${club(clubId)}/departments`, { query: { status } }),
  createDepartment: (clubId: string, request: DepartmentRequest) => httpClient.post<Department>(`${club(clubId)}/departments`, request),
  updateDepartment: (clubId: string, departmentId: string, request: UpdateDepartmentRequest) =>
    httpClient.patch<Department>(department(clubId, departmentId), request),
  closeDepartment: (clubId: string, departmentId: string, request: CloseDepartmentRequest) =>
    httpClient.post<Department>(`${department(clubId, departmentId)}/transitions`, request),
  /** FR-ORG-06: ai đang giữ chức gì, hoặc chức vụ của một nhiệm kỳ đã đóng; mặc định 50 dòng một trang. */
  positions: (clubId: string, query: PositionQuery) =>
    httpClient.get<Page<Position>>(`${club(clubId)}/positions`, {
      query: { roleId: query.roleId, termId: query.termId, holding: query.holding, scopeType: query.scopeType, scopeId: query.scopeId, userId: query.userId, q: query.q, page: query.page, size: query.size },
    }),
  /** FR-ORG-02: người đủ điều kiện giữ chức vụ ở phạm vi đã chọn (BR-ORG-01). */
  candidates: (clubId: string, role: AssignableRole, scopeId: string, roleId?: string) =>
    httpClient.get<PositionCandidate[]>(`${club(clubId)}/position-candidates`, { query: { role, scopeId, roleId } }),
  personnelChanges: (clubId: string, query: PersonnelChangeQuery) =>
    httpClient.get<PersonnelChangeList>(`${club(clubId)}/personnel-changes`, {
      query: { termId: query.termId, kind: query.kind, userId: query.userId, from: query.from, to: query.to, page: query.page, size: query.size },
    }),
  assignableRoles: (clubId: string) => httpClient.get<AssignableRoleOption[]>(`${club(clubId)}/assignable-roles`),
  assign: (clubId: string, request: CreatePositionRequest) => httpClient.post<Position>(`${club(clubId)}/positions`, request),
  /** FR-ORG-03. */
  revoke: (clubId: string, positionId: string, request: RevokePositionRequest) =>
    httpClient.post<Position>(`${club(clubId)}/positions/${encodeURIComponent(positionId)}/revocation`, request),
}
