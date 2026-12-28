import { afterEach, describe, expect, it, vi } from 'vitest'
import { db } from './db'
import { preparePresidencyTransferFixture } from './presidencyTransferFixtures'
import { presidencyEligibility } from './mockPresidencyTransfers'

afterEach(() => vi.useRealTimers())

describe('ACC-08 inactivity rules', () => {
  it('requires strictly more than thirty days and uses creation time for never logged-in holders', async () => {
    const f = preparePresidencyTransferFixture()
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date())
    const holder = db.users.find((item) => f.holders.includes(item.id))
    if (!holder) throw new Error('Missing holder')
    holder.lastLoginAt = null
    holder.createdAt = new Date(Date.now() - 30 * 86400000).toISOString()
    const blocked = presidencyEligibility(f.clubId)
    expect(blocked).not.toBeNull()
    expect(await blocked?.json()).toMatchObject({ code: 'PRESIDENCY_TRANSFER_TOO_EARLY' })
    holder.createdAt = new Date(Date.now() - 30 * 86400000 - 1).toISOString()
    expect(presidencyEligibility(f.clubId)).toBeNull()
  })

  it('blocks when holder account data cannot be resolved', async () => {
    const f = preparePresidencyTransferFixture()
    db.users = db.users.filter((item) => !f.holders.includes(item.id))
    expect(await presidencyEligibility(f.clubId)?.json()).toMatchObject({ code: 'ORG_DATA_INCONSISTENT' })
  })

  it('requires both permissions in one effective club role', async () => {
    const f = preparePresidencyTransferFixture()
    for (const role of db.roles.filter((item) => item.clubId === f.clubId)) role.permissions = role.permissions.filter((code) => !['ORG-06', 'ORG-11'].includes(code))
    const role = db.roles.find((item) => item.clubId === f.clubId && item.scopeType === 'CLUB')
    const position = db.positions.find((item) => item.clubId === f.clubId && item.role === 'PRESIDENT' && item.revokedAt === null)
    if (!role || !position) throw new Error('Missing governance fixture')
    db.roles.push({ ...role, id: 'transfer-edit-role', templateKey: null, permissions: ['ORG-06'] }, { ...role, id: 'transfer-assign-role', templateKey: null, permissions: ['ORG-11'] })
    db.positions.push({ ...position, id: 'transfer-edit-position', role: 'CUSTOM', roleId: 'transfer-edit-role' }, { ...position, id: 'transfer-assign-position', role: 'CUSTOM', roleId: 'transfer-assign-role' })
    expect(await presidencyEligibility(f.clubId)?.json()).toMatchObject({ code: 'ORG_DATA_INCONSISTENT' })
    const joint = db.roles.find((item) => item.id === 'transfer-edit-role')
    if (joint) joint.permissions.push('ORG-11')
    expect(presidencyEligibility(f.clubId)).toBeNull()
  })
})
