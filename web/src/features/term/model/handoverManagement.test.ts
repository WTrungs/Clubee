import { describe, expect, it } from 'vitest'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { signInAs } from '@/testUtils'
import { termRepository } from './termRepository'

describe('handover management contract', () => {
  it('returns election data without financial details from write and management routes', async () => {
    signInAs('u-anh')
    const next = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ kế tiếp', startOn: vnDate(300), endOn: vnDate(660) })
    const started = await termRepository.startHandover('c-guitar', { fromTermId: 't-guitar-2026', toTermId: next.id })
    expect(started).not.toHaveProperty('counts')
    expect(started).not.toHaveProperty('completionPreview')
    const saved = await termRepository.saveAppointments('c-guitar', started.id, {
      version: started.version, appointments: [{ role: 'PRESIDENT', departmentId: null, userId: 'u-linh' }],
    })
    expect(saved).not.toHaveProperty('blockers')
    expect(await termRepository.appointments('c-guitar', started.id)).toEqual(saved)
    const candidates = await termRepository.appointmentCandidates('c-guitar', started.id, { page: 0, size: 1 })
    expect(candidates.content).toHaveLength(1)
    expect(Object.keys(candidates.content[0]!).sort()).toEqual(['department', 'person'])
    expect(Object.keys(candidates.content[0]!.person).sort()).toEqual(['fullName', 'id'])
    expect(candidates.totalElements).toBe(db.memberships.filter((member) => member.clubId === 'c-guitar' && member.status === 'ACTIVE').length)
  })

  it('does not let an incoming board member edit election data', async () => {
    signInAs('u-anh')
    const next = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ kế tiếp', startOn: vnDate(300), endOn: vnDate(660) })
    const started = await termRepository.startHandover('c-guitar', { fromTermId: 't-guitar-2026', toTermId: next.id })
    await termRepository.saveAppointments('c-guitar', started.id, {
      version: started.version, appointments: [{ role: 'PRESIDENT', departmentId: null, userId: 'u-linh' }],
    })
    signInAs('u-linh')
    expect((await termRepository.handover('c-guitar', started.id)).id).toBe(started.id)
    await expect(termRepository.appointments('c-guitar', started.id)).rejects.toMatchObject({ status: 403 })
    await expect(termRepository.appointmentCandidates('c-guitar', started.id, { page: 0, size: 50 })).rejects.toMatchObject({ status: 403 })
  })

  it('keeps the recorded actor name when the current profile changes', async () => {
    signInAs('u-anh')
    const next = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ kế tiếp', startOn: vnDate(300), endOn: vnDate(660) })
    const actor = db.users.find((user) => user.id === 'u-anh')!
    const name = actor.fullName
    const started = await termRepository.startHandover('c-guitar', { fromTermId: 't-guitar-2026', toTermId: next.id })
    actor.fullName = 'Tên hiển thị mới'
    expect((await termRepository.handover('c-guitar', started.id)).startedBy.fullName).toBe(name)
  })
})
