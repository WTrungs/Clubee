export interface RoleTier<R> {
  level: number
  roles: R[]
}

export function groupRolesByLevel<R extends { level: number }>(roles: readonly R[]): RoleTier<R>[] {
  const tiers = new Map<number, R[]>()
  for (const role of roles) {
    const tier = tiers.get(role.level)
    if (tier) tier.push(role)
    else tiers.set(role.level, [role])
  }
  return [...tiers.entries()].sort(([a], [b]) => a - b).map(([level, items]) => ({ level, roles: items }))
}

export function editBoundaryIndex(tiers: readonly RoleTier<unknown>[], editAuthority: number | null): number | null {
  if (editAuthority === null) return null
  const index = tiers.findIndex((tier) => tier.level > editAuthority)
  return index > 0 ? index : null
}
