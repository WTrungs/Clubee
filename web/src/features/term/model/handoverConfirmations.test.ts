import { describe, expect, it } from 'vitest'
import { httpClient } from '@/api/httpClient'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { signInAs } from '@/testUtils'
import type { HandoverItem } from './handoverTypes'
import { termRepository } from './termRepository'

const entry = (item: HandoverItem) => ({ itemId: item.id, version: item.version })

async function start() {
  signInAs('u-anh')
  const next = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ tiếp nhận', startOn: vnDate(301), endOn: vnDate(665) })
  const session = await termRepository.startHandover('c-guitar', { fromTermId: 't-guitar-2026', toTermId: next.id })
  await termRepository.saveAppointments('c-guitar', session.id, {
    appointments: [{ role: 'PRESIDENT', departmentId: null, userId: 'u-linh' }], version: session.version,
  })
  return session.id
}

describe('handover confirmation contract', () => {
  it('rejects string, fractional, negative and missing versions on both routes', async () => {
    const id = await start()
    const item = (await termRepository.items('c-guitar', id, { kind: 'DOCUMENTS' })).content[0]!
    for (const route of ['confirmations', 'substitute-confirmations']) {
      signInAs(route === 'confirmations' ? 'u-linh' : 'u-anh')
      for (const version of [String(item.version), -1, 0.5, null, true]) {
        await expect(httpClient.post(`/clubs/c-guitar/handovers/${id}/${route}`, {
          items: [{ itemId: item.id, version }], reason: 'Người cũ vắng mặt',
        })).rejects.toMatchObject({ status: 400, code: 'VALIDATION' })
      }
    }
    expect((await termRepository.items('c-guitar', id, { kind: 'DOCUMENTS' })).content[0]?.status).toBe('PENDING')
  })

  it('invalidates confirmations when documents or assets change while their totals stay the same', async () => {
    const id = await start()
    const doc = (await termRepository.items('c-guitar', id, { kind: 'DOCUMENTS' })).content[0]!
    const asset = (await termRepository.items('c-guitar', id, { kind: 'ASSETS' })).content[0]!
    await termRepository.substituteConfirm('c-guitar', id, { items: [entry(doc), entry(asset)], reason: 'Người cũ vắng mặt' })
    const sourceDoc = db.documents.find((row) => row.clubId === 'c-guitar' && row.termId === 't-guitar-2026')!
    sourceDoc.currentVersion += 1
    sourceDoc.version += 1
    sourceDoc.fileName = 'tai-lieu-moi.pdf'
    const sourceAsset = db.assets.find((row) => row.clubId === 'c-guitar')!
    sourceAsset.name = 'Tài sản đổi tên'
    sourceAsset.version += 1
    for (const old of [doc, asset]) {
      const changed = (await termRepository.items('c-guitar', id, { kind: old.kind })).content[0]!
      expect(changed).toMatchObject({ id: old.id, status: 'PENDING', confirmedBy: null, confirmedAt: null, substitute: null, eventLead: null, version: old.version + 2 })
      expect(changed.documents?.count).toBe(old.documents?.count)
      expect(changed.assets?.assetCount).toBe(old.assets?.assetCount)
    }
  })

  it('rejects a stale batch without confirming its unchanged items', async () => {
    const id = await start()
    const doc = (await termRepository.items('c-guitar', id, { kind: 'DOCUMENTS' })).content[0]!
    const fund = (await termRepository.items('c-guitar', id, { kind: 'FUND' })).content[0]!
    db.documents.find((row) => row.clubId === 'c-guitar' && row.termId === 't-guitar-2026')!.version += 1
    signInAs('u-linh')
    await expect(termRepository.confirmItems('c-guitar', id, { items: [entry(fund), entry(doc)] })).rejects.toMatchObject({ status: 409, code: 'VERSION_CONFLICT' })
    expect((await termRepository.items('c-guitar', id, { kind: 'FUND' })).content[0]).toMatchObject({ status: 'PENDING', version: fund.version, confirmedBy: null })
  })

  it('keeps the confirming person name and trimmed substitute reason as snapshots', async () => {
    const id = await start()
    const doc = (await termRepository.items('c-guitar', id, { kind: 'DOCUMENTS' })).content[0]!
    const name = db.users.find((row) => row.id === 'u-anh')!.fullName
    await termRepository.substituteConfirm('c-guitar', id, { items: [entry(doc)], reason: '  Người cũ vắng mặt  ' })
    db.users.find((row) => row.id === 'u-anh')!.fullName = 'Tên mới'
    const saved = (await termRepository.items('c-guitar', id, { kind: 'DOCUMENTS' })).content[0]!
    expect(saved.confirmedBy?.fullName).toBe(name)
    expect(saved.substitute).toEqual({ by: { id: 'u-anh', fullName: name }, reason: 'Người cũ vắng mặt' })
  })

  it('gives the incoming board a separate paged candidate list without event permissions', async () => {
    const id = await start()
    await expect(termRepository.eventLeadCandidates('c-guitar', id, { page: 0, size: 50 })).rejects.toMatchObject({ status: 403 })
    signInAs('u-linh')
    const page = await termRepository.eventLeadCandidates('c-guitar', id, { page: 0, size: 2 })
    expect(page.content).toHaveLength(2)
    expect(page.totalPages).toBeGreaterThan(1)
    expect(page.content.every((person) => Object.keys(person).sort().join(',') === 'fullName,id')).toBe(true)
    const found = await termRepository.eventLeadCandidates('c-guitar', id, { page: 0, size: 50, q: 'Ngô Bảo Trâm' })
    expect(found.content).toEqual([{ id: 'u-tram', fullName: 'Ngô Bảo Trâm' }])
    await expect(termRepository.eventLeadCandidates('c-guitar', id, { page: 0, size: 201 })).rejects.toMatchObject({ status: 400 })
  })
})
