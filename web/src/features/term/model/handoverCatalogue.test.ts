import { describe, expect, it } from 'vitest'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { signInAs } from '@/testUtils'
import { termRepository } from './termRepository'

async function start() {
  signInAs('u-anh')
  const next = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ kế tiếp', startOn: vnDate(300), endOn: vnDate(660) })
  return termRepository.startHandover('c-guitar', { fromTermId: 't-guitar-2026', toTermId: next.id })
}

describe('handover source catalogue', () => {
  it('covers six kinds and groups event work without duplicate TASK items', async () => {
    const work = db.tasks.filter((task) => task.clubId === 'c-guitar' && task.scopeType === 'DEPARTMENT' && task.status !== 'DONE' && task.status !== 'CANCELLED')
    const clubTask = work[0]!
    const eventTask = work[1]!
    clubTask.scopeType = 'CLUB'
    clubTask.scopeId = 'c-guitar'
    eventTask.scopeType = 'EVENT'
    eventTask.scopeId = 'e-winter'
    const advance = db.advances.find((item) => item.clubId === 'c-guitar')!
    advance.status = 'APPROVED'
    const session = await start()
    const all = await termRepository.items('c-guitar', session.id, { size: 200 })
    expect(new Set(all.content.map((item) => item.kind))).toEqual(new Set(['FUND', 'ADVANCE', 'EVENT', 'TASK', 'DOCUMENTS', 'ASSETS']))
    expect(all.content.filter((item) => item.kind === 'TASK')).toEqual([
      expect.objectContaining({ title: clubTask.title, task: expect.objectContaining({ scopeType: 'CLUB' }) }),
    ])
    const event = all.content.find((item) => item.kind === 'EVENT' && item.title === db.events.find((candidate) => candidate.id === 'e-winter')?.name)!
    const related = db.tasks.filter((task) => task.clubId === 'c-guitar' && task.status !== 'DONE' && task.status !== 'CANCELLED' &&
      ((task.scopeType === 'EVENT' && task.scopeId === 'e-winter') ||
        (task.scopeType === 'SUBCOMMITTEE' && db.subcommittees.some((sub) => sub.id === task.scopeId && sub.eventId === 'e-winter'))))
    expect(event.event?.openTaskCount).toBe(related.length)
    expect(await termRepository.items('c-guitar', session.id, { size: 200 })).toEqual(all)
  })

  it('tracks a new document version and asset changes without relying on aggregate counts', async () => {
    const session = await start()
    const beforeDocs = (await termRepository.items('c-guitar', session.id, { kind: 'DOCUMENTS' })).content[0]!
    const beforeAssets = (await termRepository.items('c-guitar', session.id, { kind: 'ASSETS' })).content[0]!
    const document = db.documents.find((item) => item.clubId === 'c-guitar' && item.termId === 't-guitar-2026')!
    document.currentVersion += 1
    document.version += 1
    document.fileName = 'noi-dung-moi.pdf'
    const asset = db.assets.find((item) => item.clubId === 'c-guitar')!
    asset.name = 'Tài sản đổi tên'
    asset.version += 1
    const afterDocs = (await termRepository.items('c-guitar', session.id, { kind: 'DOCUMENTS' })).content[0]!
    const afterAssets = (await termRepository.items('c-guitar', session.id, { kind: 'ASSETS' })).content[0]!
    expect(afterDocs.id).toBe(beforeDocs.id)
    expect(afterDocs.documents?.count).toBe(beforeDocs.documents?.count)
    expect(afterDocs.version).toBe(beforeDocs.version + 1)
    expect(afterAssets.id).toBe(beforeAssets.id)
    expect(afterAssets.assets?.assetCount).toBe(beforeAssets.assets?.assetCount)
    expect(afterAssets.version).toBe(beforeAssets.version + 1)
    expect((await termRepository.items('c-guitar', session.id, { kind: 'DOCUMENTS' })).content[0]).toEqual(afterDocs)
  })

  it('uses fifty rows by default, validates paging and keeps counts independent of the page', async () => {
    const template = db.tasks.find((task) => task.clubId === 'c-guitar')!
    for (let index = 0; index < 51; index += 1) db.tasks.push({ ...template, id: `club-work-${index}`, scopeType: 'CLUB', scopeId: 'c-guitar', status: 'ASSIGNED' })
    const session = await start()
    const first = await termRepository.items('c-guitar', session.id, { kind: 'TASK' })
    const last = await termRepository.items('c-guitar', session.id, { kind: 'TASK', page: 1 })
    expect(first).toMatchObject({ size: 50, totalElements: 51, totalPages: 2 })
    expect(first.content).toHaveLength(50)
    expect(last.content).toHaveLength(1)
    expect(first.content.map((item) => item.id)).not.toContain(last.content[0]!.id)
    expect((await termRepository.handover('c-guitar', session.id)).counts.byKind.TASK.total).toBe(51)
    await expect(termRepository.items('c-guitar', session.id, { page: -1 })).rejects.toMatchObject({ status: 400, code: 'VALIDATION' })
    await expect(termRepository.items('c-guitar', session.id, { size: 201 })).rejects.toMatchObject({ status: 400, code: 'VALIDATION' })
  })
})
