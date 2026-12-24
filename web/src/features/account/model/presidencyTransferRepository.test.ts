import { describe, expect, it } from 'vitest'
import { db } from '@/api/mocks/db'
import { preparePresidencyTransferFixture } from '@/api/mocks/presidencyTransferFixtures'
import { signInAs } from '@/testUtils'
import { presidencyTransferRepository as repository } from './presidencyTransferRepository'

describe('ACC-08 contract and mocks', () => {
  it('creates, lists and completes a request with history and in-app delivery only', async () => {
    const f = preparePresidencyTransferFixture()
    signInAs(f.requesterId)
    const request = await repository.create(f.clubId, '  Khôi phục điều hành CLB  ')
    expect(request.reason).toBe('Khôi phục điều hành CLB')
    await expect(repository.list()).rejects.toMatchObject({ status: 403, code: 'ADMIN_ONLY' })
    signInAs(f.adminId)
    expect(await repository.list()).toContainEqual(request)
    const candidates = await repository.candidates(request.id)
    expect(candidates.some((item) => item.accountId === f.candidateId)).toBe(true)
    expect(candidates.every((item) => Object.keys(item).sort().join(',') === 'accountId,fullName')).toBe(true)
    const completed = await repository.complete(request.id, f.candidateId)
    expect(completed).toMatchObject({ status: 'COMPLETED', successorId: f.candidateId, resolvedBy: f.adminId })
    expect(db.auditLogs.some((item) => item.action === 'FORCE_TRANSFER_PRESIDENT' && item.reason === request.reason)).toBe(true)
    const notification = db.notifications.find((item) => item.title === 'Thay đổi chủ nhiệm CLB' && item.clubId === f.clubId)
    expect(notification).toBeDefined()
    const recipients = db.notificationRecipients.filter((item) => item.notificationId === notification?.id)
    expect(recipients.map((item) => item.userId).sort()).toEqual([...new Set(db.memberships.filter((item) => item.clubId === f.clubId && ['ACTIVE', 'PROBATION', 'ON_LEAVE'].includes(item.status)).map((item) => item.userId))].sort())
    expect(recipients.every((item) => item.email === false && item.push === false)).toBe(true)
    await expect(repository.complete(request.id, f.candidateId)).rejects.toMatchObject({ status: 409, code: 'VERSION_CONFLICT' })
    await expect(repository.candidates(request.id)).rejects.toMatchObject({ status: 404 })
  })

  it('rechecks login activity and membership before completing', async () => {
    const f = preparePresidencyTransferFixture()
    signInAs(f.requesterId)
    const request = await repository.create(f.clubId, 'Lý do hợp lệ')
    signInAs(f.adminId)
    const holder = db.users.find((item) => f.holders.includes(item.id))
    if (!holder) throw new Error('Missing holder')
    holder.lastLoginAt = new Date().toISOString()
    await expect(repository.complete(request.id, f.candidateId)).rejects.toMatchObject({ code: 'PRESIDENCY_TRANSFER_TOO_EARLY' })
    holder.lastLoginAt = new Date(Date.now() - 40 * 86400000).toISOString()
    await expect(repository.complete(request.id, 'u-admin')).rejects.toMatchObject({ code: 'PRESIDENCY_OFFICIAL_REQUIRED' })
    const member = db.memberships.find((item) => item.clubId === f.clubId && item.userId === f.candidateId)
    if (member) member.status = 'ON_LEAVE'
    await expect(repository.complete(request.id, f.candidateId)).rejects.toMatchObject({ code: 'PRESIDENCY_OFFICIAL_REQUIRED' })
    expect(db.presidencyTransferRequests.find((item) => item.id === request.id)?.status).toBe('PENDING')
  })

  it('rejects invalid reasons, ineligible senders and an empty holder group', async () => {
    const f = preparePresidencyTransferFixture()
    signInAs(f.requesterId)
    await expect(repository.create(f.clubId, '  x  ')).rejects.toMatchObject({ status: 400 })
    await expect(repository.create('c-volunteer', 'Lý do hợp lệ')).rejects.toMatchObject({ code: 'PRESIDENCY_OFFICIAL_REQUIRED' })
    for (const role of db.roles.filter((item) => item.clubId === f.clubId)) role.permissions = role.permissions.filter((code) => code !== 'ORG-06')
    await expect(repository.create(f.clubId, 'Lý do hợp lệ')).rejects.toMatchObject({ code: 'ORG_DATA_INCONSISTENT' })
  })
})
