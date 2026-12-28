import { describe, expect, it } from 'vitest'
import { signInAs } from '@/testUtils'
import { recruitmentRepository } from '@/features/recruitment/model/recruitmentRepository'
import { orgRepository } from '@/features/org/model/orgRepository'
import { roleRepository } from '@/features/org/model/roleRepository'
import { db } from './db'
import { can } from './mockAccess'
import { finishJudgePositions, judgeChangeError } from './mockRecruitmentPositions'
import { grantPosition } from './mockPermissions'
import { nowIso, vnDayAt } from './mockTime'

describe('recruitment positions', () => {
  it.each(['early', 'normal'] as const)('ends scoped positions through the %s closure endpoint', async (mode) => {
    signInAs('u-anh')
    const created = await recruitmentRepository.create('c-guitar', {
      name: 'Đợt tuyển kiểm tra đóng', description: '', opensAt: vnDayAt(2, 8), closesAt: vnDayAt(5, 22),
      quotas: [{ departmentId: 'd-media', quota: 5 }], rounds: [{ id: null, name: 'Lọc đơn' }], questions: [], judgeIds: ['u-vy'],
    })
    if (mode === 'normal') db.recruitments.find((row) => row.id === created.id)!.finalizedAt = nowIso()
    const closed = mode === 'early'
      ? await recruitmentRepository.earlyClose('c-guitar', created.id, created.version, 'Dừng đợt tuyển')
      : await recruitmentRepository.close('c-guitar', created.id, created.version)
    expect(closed.status).toBe('CLOSED')
    expect(can('u-vy', 'c-guitar', 'REC-01', { type: 'RECRUITMENT', id: created.id })).toBe(false)
    expect(db.positions.filter((position) => position.scopeId === created.id && position.role === 'JUDGE')).toEqual([
      expect.objectContaining({ revokedAt: expect.any(String), assignmentSnapshot: expect.objectContaining({ scope: { type: 'RECRUITMENT', id: created.id, name: created.name } }) }),
    ])
  })

  it('assigns, removes and reassigns with scoped permissions and preserved history', async () => {
    signInAs('u-anh')
    const created = await recruitmentRepository.create('c-guitar', {
      name: 'Đợt tuyển phân công', description: '', opensAt: vnDayAt(2, 8), closesAt: vnDayAt(5, 22),
      quotas: [{ departmentId: 'd-media', quota: 5 }], rounds: [{ id: null, name: 'Lọc đơn' }], questions: [], judgeIds: ['u-vy'],
    })
    const scope = { type: 'RECRUITMENT' as const, id: created.id }
    expect(can('u-vy', 'c-guitar', 'REC-01', scope)).toBe(true)
    expect(can('u-vy', 'c-guitar', 'REC-01')).toBe(false)
    expect(can('u-vy', 'c-guitar', 'REC-01', { type: 'RECRUITMENT', id: 'rec-guitar-k1' })).toBe(false)
    expect(can('u-vy', 'c-english', 'REC-01', scope)).toBe(false)
    const current = await orgRepository.positions('c-guitar', { scopeType: 'RECRUITMENT', scopeId: created.id })
    expect(current.content).toEqual([expect.objectContaining({ role: 'JUDGE', status: 'ACTIVE', scope: { type: 'RECRUITMENT', id: created.id, name: created.name }, allowedActions: [] })])
    const removed = await recruitmentRepository.update('c-guitar', created.id, { judgeIds: [], version: created.version })
    expect(can('u-vy', 'c-guitar', 'REC-01', scope)).toBe(false)
    const ended = await orgRepository.positions('c-guitar', { scopeType: 'RECRUITMENT', scopeId: created.id, holding: 'ENDED' })
    expect(ended.content).toHaveLength(1)
    expect(ended.content[0]).toMatchObject({ status: 'ENDED', scope: { name: created.name } })
    await recruitmentRepository.update('c-guitar', created.id, { judgeIds: ['u-vy'], version: removed.version })
    expect(db.positions.filter((position) => position.userId === 'u-vy' && position.scopeId === created.id)).toHaveLength(2)
    expect(can('u-vy', 'c-guitar', 'REC-01', scope)).toBe(true)
  })

  it('keeps assignments and notifications unchanged for a no-op or stale update', async () => {
    signInAs('u-anh')
    const created = await recruitmentRepository.create('c-guitar', {
      name: 'Đợt tuyển kiểm tra phiên bản', description: '', opensAt: vnDayAt(2, 8), closesAt: vnDayAt(5, 22),
      quotas: [{ departmentId: 'd-media', quota: 5 }], rounds: [{ id: null, name: 'Lọc đơn' }], questions: [], judgeIds: ['u-vy'],
    })
    const removed = await recruitmentRepository.update('c-guitar', created.id, { judgeIds: [], version: created.version })
    expect(removed.version).toBe(created.version + 1)
    const positions = db.positions.filter((position) => position.scopeId === created.id).length
    const notifications = db.notificationRecipients.length

    const unchanged = await recruitmentRepository.update('c-guitar', created.id, { judgeIds: [], version: removed.version })
    expect(unchanged.version).toBe(removed.version)
    await expect(recruitmentRepository.update('c-guitar', created.id, { judgeIds: ['u-vy'], version: created.version })).rejects.toMatchObject({ status: 409 })
    expect(db.positions.filter((position) => position.scopeId === created.id)).toHaveLength(positions)
    expect(db.notificationRecipients).toHaveLength(notifications)
    expect(can('u-vy', 'c-guitar', 'REC-01', { type: 'RECRUITMENT', id: created.id })).toBe(false)
  })

  it('rejects early closure with applications, an invalid reason or a stale version', async () => {
    signInAs('u-anh')
    const created = await recruitmentRepository.create('c-guitar', {
      name: 'Đợt tuyển kiểm tra đóng sớm', description: '', opensAt: vnDayAt(2, 8), closesAt: vnDayAt(5, 22),
      quotas: [{ departmentId: 'd-media', quota: 5 }], rounds: [{ id: null, name: 'Lọc đơn' }], questions: [], judgeIds: ['u-vy'],
    })
    const notifications = db.notificationRecipients.length
    await expect(recruitmentRepository.earlyClose('c-guitar', created.id, created.version, 'abc')).rejects.toMatchObject({ status: 400 })
    await expect(recruitmentRepository.earlyClose('c-guitar', created.id, created.version + 1, 'Dừng đợt tuyển')).rejects.toMatchObject({ status: 409 })
    const application = db.applications.find((row) => row.recruitmentId === 'rec-guitar-k1')!
    db.applications.push({ ...application, id: 'test-early-close-application', recruitmentId: created.id })
    await expect(recruitmentRepository.earlyClose('c-guitar', created.id, created.version, 'Dừng đợt tuyển')).rejects.toMatchObject({ status: 422 })
    const current = await recruitmentRepository.get('c-guitar', created.id)
    expect(current.version).toBe(created.version)
    expect(current.closedAt).toBeNull()
    expect(db.notificationRecipients).toHaveLength(notifications)
    expect(can('u-vy', 'c-guitar', 'REC-01', { type: 'RECRUITMENT', id: created.id })).toBe(true)
  })

  it('allows judge changes after results are finalized until the recruitment closes', async () => {
    signInAs('u-anh')
    const recruitment = db.recruitments.find((row) => row.id === 'rec-guitar-k1')!
    recruitment.finalizedAt = nowIso()
    const detail = await recruitmentRepository.get('c-guitar', recruitment.id)
    expect(detail.status).toBe('RESULTS')
    expect(detail.allowedActions).toContain('ASSIGN_JUDGES')
    expect(detail.allowedActions).not.toContain('EDIT')
    const updated = await recruitmentRepository.update('c-guitar', recruitment.id, { judgeIds: ['u-vy'], version: detail.version })
    expect(updated.judges.map((judge) => judge.id)).toEqual(['u-vy'])
    expect(can('u-vy', 'c-guitar', 'REC-01', { type: 'RECRUITMENT', id: recruitment.id })).toBe(true)
    recruitment.closedAt = nowIso()
    const closed = await recruitmentRepository.get('c-guitar', recruitment.id)
    expect(closed.status).toBe('CLOSED')
    expect(closed.allowedActions).not.toContain('ASSIGN_JUDGES')
  })

  it('keeps judges assigned while a recruitment is reviewing', async () => {
    signInAs('u-anh')
    const recruitment = db.recruitments.find((row) => row.id === 'rec-guitar-k1')!
    recruitment.opensAt = vnDayAt(-3, 8)
    recruitment.closesAt = vnDayAt(-1, 22)
    const detail = await recruitmentRepository.get('c-guitar', recruitment.id)
    expect(detail.status).toBe('REVIEWING')
    expect(detail.allowedActions).toContain('ASSIGN_JUDGES')
    expect(can('u-linh', 'c-guitar', 'REC-01', { type: 'RECRUITMENT', id: recruitment.id })).toBe(true)
  })

  it('counts one holder across two recruitments and filters assignments before pagination', async () => {
    signInAs('u-anh')
    const before = (await roleRepository.roles('c-guitar')).roles.find((role) => role.templateKey === 'JUDGE')!
    const request = {
      name: 'Đợt tuyển kiểm tra danh sách', description: '', opensAt: vnDayAt(2, 8), closesAt: vnDayAt(5, 22),
      quotas: [{ departmentId: 'd-media', quota: 5 }], rounds: [{ id: null, name: 'Lọc đơn' }], questions: [], judgeIds: ['u-vy'],
    }
    const first = await recruitmentRepository.create('c-guitar', request)
    const second = await recruitmentRepository.create('c-guitar', request)
    const role = (await roleRepository.roles('c-guitar')).roles.find((item) => item.templateKey === 'JUDGE')!
    expect(role.holderCount).toBe(before.holderCount + 1)
    const page = await orgRepository.positions('c-guitar', { roleId: role.id, scopeType: 'RECRUITMENT', scopeId: second.id, page: 0, size: 1 })
    expect(page.totalElements).toBe(1)
    expect(page.content).toEqual([expect.objectContaining({ role: 'JUDGE', scope: { type: 'RECRUITMENT', id: second.id, name: second.name } })])
    const other = await orgRepository.positions('c-guitar', { roleId: role.id, scopeType: 'RECRUITMENT', scopeId: first.id, page: 0, size: 1 })
    expect(other.totalElements).toBe(1)
    expect(other.content[0]?.scope.id).toBe(first.id)
  })

  it('blocks self revocation of the highest role and protects a higher club holder', () => {
    const recruitment = db.recruitments.find((row) => row.id === 'rec-guitar-k1')!
    const template = db.roles.find((role) => role.clubId === 'c-guitar' && role.templateKey === 'PRESIDENT')!
    db.roles.push({ ...template, id: 'rec-manager', templateKey: null, name: 'Điều phối tuyển', level: 5, permissions: ['REC-01', 'REC-06'] })
    grantPosition({ userId: 'u-ha', clubId: 'c-guitar', role: 'CUSTOM', roleId: 'rec-manager', scopeId: 'c-guitar', assignedBy: 'u-anh' })
    expect(judgeChangeError(recruitment, 'u-ha', ['u-linh'])?.status).toBe(403)
    expect(judgeChangeError(recruitment, 'u-ha', [])?.status).toBe(403)
    expect(judgeChangeError(recruitment, 'u-anh', ['u-ha'])).toBeNull()
  })

  it('finishes every judge once and seed periods never end before they start', () => {
    expect(db.positions.every((position) => position.endOn === null || position.endOn >= position.startOn)).toBe(true)
    const recruitment = db.recruitments.find((row) => row.id === 'rec-guitar-k1')!
    finishJudgePositions(recruitment, 'u-anh', 'Đợt tuyển đã đóng')
    const count = db.notificationRecipients.length
    finishJudgePositions(recruitment, 'u-anh', 'Đợt tuyển đã đóng')
    expect(db.notificationRecipients).toHaveLength(count)
    expect(can('u-linh', 'c-guitar', 'REC-01', { type: 'RECRUITMENT', id: recruitment.id })).toBe(false)
    expect(db.positions.filter((position) => position.role === 'JUDGE' && position.scopeId === recruitment.id).every((position) => position.revokedAt !== null)).toBe(true)
  })

  it('preserves an earlier assignment end date when the recruitment closes', () => {
    const recruitment = db.recruitments.find((row) => row.id === 'rec-guitar-k1')!
    const position = db.positions.find((row) => row.role === 'JUDGE' && row.scopeId === recruitment.id && row.revokedAt === null)!
    position.startOn = vnDayAt(-10, 8).slice(0, 10)
    position.endOn = vnDayAt(-5, 8).slice(0, 10)
    const previousEnd = position.endOn
    finishJudgePositions(recruitment, 'u-anh', 'Đợt tuyển đã đóng')
    expect(position.endOn).toBe(previousEnd)
    expect(position.revokedAt).not.toBeNull()
  })
})
