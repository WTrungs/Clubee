import { db } from './db'
import { holdsRoleAdmin, isPositionEffective } from './mockPermissions'

export function preparePresidencyTransferFixture() {
  const clubId = 'c-guitar'
  const inactiveAt = new Date(Date.now() - 40 * 86400000).toISOString()
  const holders = new Set(db.positions.filter((item) => item.clubId === clubId && holdsRoleAdmin(item) && isPositionEffective(item)).map((item) => item.userId))
  for (const user of db.users) if (holders.has(user.id)) user.lastLoginAt = inactiveAt
  return { clubId, requesterId: 'u-ha', candidateId: 'u-bao', adminId: 'u-admin', holders: [...holders] }
}
