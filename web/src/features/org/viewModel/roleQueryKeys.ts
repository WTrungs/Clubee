export const roleQueryKeys = {
  all: ['roles'] as const,
  catalog: ['roles', 'catalog'] as const,
  list: (clubId: string) => ['roles', 'list', clubId] as const,
  groups: (clubId: string) => ['roles', 'groups', clubId] as const,
  effective: (clubId: string, userId: string | null) => ['roles', 'effective', clubId, userId] as const,
}
