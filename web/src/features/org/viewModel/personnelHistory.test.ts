import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { changesInTerm, filterPersonnelChanges, membershipChangeKind, type DbPersonnelChange } from '@/api/mocks/personnelRules'
import { memberRepository } from '@/features/member/model/memberRepository'
import { signInAs } from '@/testUtils'
import { orgRepository } from '../model/orgRepository'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)

const change = (overrides: Partial<DbPersonnelChange>): DbPersonnelChange => ({
  id: 'pc-1',
  clubId: 'c-guitar',
  at: '2026-11-01T08:00:00+07:00',
  effectiveOn: '2026-11-01',
  kind: 'GRANT_ROLE',
  userId: 'u-ha',
  personName: 'Lê Thu Hà',
  before: null,
  after: 'Thư ký',
  actorId: 'u-anh',
  actorName: 'Nguyễn Minh Anh',
  reason: null,
  ...overrides,
})

describe('personnel history rules (BR-DATA-02, BR-DATA-03)', () => {
  it('names each membership change by the status it moves between', () => {
    expect(membershipChangeKind(null, 'ACTIVE', true)).toBe('JOIN')
    expect(membershipChangeKind('PENDING', 'PROBATION', false)).toBe('JOIN')
    expect(membershipChangeKind('PENDING', 'LEFT', false)).toBeNull()
    expect(membershipChangeKind(null, 'PENDING', true)).toBeNull()
    expect(membershipChangeKind('PROBATION', 'ACTIVE', false)).toBe('CONFIRM')
    expect(membershipChangeKind('ACTIVE', 'ON_LEAVE', false)).toBe('ON_LEAVE')
    expect(membershipChangeKind('ON_LEAVE', 'ACTIVE', true)).toBe('RETURN')
    expect(membershipChangeKind('ACTIVE', 'LEFT', true)).toBe('RESIGN')
    expect(membershipChangeKind('ACTIVE', 'LEFT', false)).toBe('REMOVED')
  })

  it('keeps a term to its dates, newest first, and filters by kind, person and day', () => {
    const changes = [
      change({ id: 'a', effectiveOn: '2026-08-31', at: '2026-08-31T23:59:00+07:00', kind: 'ROLE_EXPIRED' }),
      change({ id: 'b', effectiveOn: '2026-09-01', at: '2026-09-01T08:00:00+07:00' }),
      change({ id: 'c', effectiveOn: '2026-10-10', at: '2026-10-10T09:00:00+07:00', kind: 'TRANSFER', userId: 'u-vy' }),
      change({ id: 'd', clubId: 'c-english', effectiveOn: '2026-10-10' }),
    ]
    const running = changesInTerm(changes, { clubId: 'c-guitar', startOn: '2026-09-01', endOn: '2027-08-31', status: 'RUNNING' })
    expect(running.map((item) => item.id)).toEqual(['b', 'c'])
    const closed = changesInTerm(changes, { clubId: 'c-guitar', startOn: '2025-09-01', endOn: '2026-08-31', status: 'CLOSED' })
    expect(closed.map((item) => item.id)).toEqual(['a'])

    expect(filterPersonnelChanges(running, {}).map((item) => item.id)).toEqual(['c', 'b'])
    expect(filterPersonnelChanges(running, { kind: 'TRANSFER' }).map((item) => item.id)).toEqual(['c'])
    expect(filterPersonnelChanges(running, { userId: 'u-ha' }).map((item) => item.id)).toEqual(['b'])
    expect(filterPersonnelChanges(running, { from: '2026-09-02', to: '2026-12-31' }).map((item) => item.id)).toEqual(['c'])
  })

  it('rebuilds the closed term from seed: early revocation with its reason and roles ending with the term', async () => {
    signInAs('u-anh')
    const list = await orgRepository.personnelChanges('c-guitar', { termId: 't-guitar-2025', size: 200 })
    expect(list.term).toMatchObject({ id: 't-guitar-2025', closed: true })
    const long = list.content.find((item) => item.person.id === 'u-long' && item.kind === 'REVOKE_ROLE')
    expect(long).toMatchObject({ before: 'Phó ban Hậu cần', reason: 'Xin thôi chức để tập trung thi cuối kỳ.' })
    const president = list.content.find((item) => item.person.id === 'u-anh' && item.kind === 'ROLE_EXPIRED')
    expect(president).toMatchObject({ before: 'Chủ nhiệm', effectiveOn: vnDate(-65), actor: null })
  })
})

describe('personnel history API', () => {
  it('records a revocation with the role name at that moment, the actor and the reason', async () => {
    signInAs('u-anh')
    const head = db.positions.find((position) => position.userId === 'u-linh' && position.role === 'DEPARTMENT_HEAD' && position.scopeId === 'd-media')
    if (!head) throw new Error('Thiếu Trưởng ban Truyền thông')
    await orgRepository.revoke('c-guitar', head.id, { reason: 'Bàn giao để tập trung học.', handoverOn: vnDate(0), version: head.version })
    const department = db.departments.find((candidate) => candidate.id === 'd-media')
    if (department) department.name = 'Truyền thông mới'

    const latest = (await orgRepository.personnelChanges('c-guitar', {})).content[0]
    expect(latest).toMatchObject({ kind: 'REVOKE_ROLE', person: { id: 'u-linh' }, before: 'Trưởng ban Truyền thông', actor: { id: 'u-anh' }, reason: 'Bàn giao để tập trung học.' })

    const ended = await orgRepository.positions('c-guitar', { holding: 'ENDED' })
    expect(ended.content.some((position) => position.id === head.id && position.revokeReason === 'Bàn giao để tập trung học.')).toBe(true)
    const current = await orgRepository.positions('c-guitar', {})
    expect(current.content.some((position) => position.id === head.id)).toBe(false)
    const all = await orgRepository.positions('c-guitar', { holding: 'ALL' })
    expect(all.totalElements).toBe(current.totalElements + ended.totalElements)
  })

  it('records a department transfer and writes it to the audit log', async () => {
    signInAs('u-anh')
    const vy = db.memberships.find((membership) => membership.id === 'm-guitar-vy')
    await memberRepository.transferDepartment('c-guitar', { toDepartmentId: 'd-music', members: [{ membershipId: 'm-guitar-vy', version: vy?.version ?? 1 }] })
    const list = await orgRepository.personnelChanges('c-guitar', { kind: 'TRANSFER' })
    expect(list.content[0]).toMatchObject({ person: { id: 'u-vy' }, before: 'Truyền thông', after: 'Chuyên môn' })
    expect(list.people.some((person) => person.id === 'u-vy')).toBe(true)
    expect(db.auditLogs.at(-1)).toMatchObject({ action: 'TRANSFER_DEPARTMENT', after: { department: 'Chuyên môn' } })
  })

  it('is only for people with ORG-03 and checks the filters', async () => {
    signInAs('u-ha')
    expect((await fail(orgRepository.personnelChanges('c-guitar', {})))?.status).toBe(403)
    signInAs('u-anh')
    expect((await fail(orgRepository.personnelChanges('c-guitar', { from: '2026-12-10', to: '2026-12-01' })))?.status).toBe(400)
    expect((await fail(orgRepository.personnelChanges('c-guitar', { termId: 't-missing' })))?.status).toBe(404)
  })
})
