import type { DepartmentStatus, PersonnelChangeQuery, PositionQuery } from '../model/orgTypes'

export const orgQueryKeys = {
  all: ['org'] as const,
  departments: (clubId: string, status: DepartmentStatus) => ['org', 'departments', clubId, status] as const,
  positions: (clubId: string, query: PositionQuery) => ['org', 'positions', clubId, query] as const,
  candidates: (clubId: string, roleId: string, scopeId: string) => ['org', 'candidates', clubId, roleId, scopeId] as const,
  assignableRoles: (clubId: string) => ['org', 'assignableRoles', clubId] as const,
  personnelChanges: (clubId: string, query: PersonnelChangeQuery) => ['org', 'personnelChanges', clubId, query] as const,
}
