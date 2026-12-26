import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { endSession } from '@/api/mocks/mockSession'
import { signInAs } from '@/testUtils'
import { termRepository } from './termRepository'

const failure = (promise: Promise<unknown>) => promise.then(() => null).catch((error: unknown) => error as ApiError)

describe('term list and detail contracts', () => {
  it('requires a signed-in session for both routes', async () => {
    endSession()
    expect(await failure(termRepository.list('c-guitar'))).toMatchObject({ status: 401 })
    expect(await failure(termRepository.getDetail('c-guitar', 't-guitar-2026'))).toMatchObject({ status: 401 })
  })

  it('returns only list fields and reads business data through detail', async () => {
    signInAs('u-anh')
    const terms = await termRepository.list('c-guitar')
    expect(terms.length).toBeGreaterThan(0)
    for (const term of terms) {
      expect(Object.keys(term).sort()).toEqual(['allowedActions', 'endOn', 'id', 'name', 'startOn', 'status', 'version'])
      if (term.status === 'CLOSED') {
        expect(term.allowedActions).not.toContain('VIEW_DETAILS')
        expect(term.allowedActions).toContain('VIEW_OVERVIEW')
      } else {
        expect(term.allowedActions).toContain('VIEW_DETAILS')
      }
    }
    const detail = await termRepository.getDetail('c-guitar', 't-guitar-2026')
    expect(detail).toMatchObject({ id: 't-guitar-2026', status: 'RUNNING', departmentPlan: null })
    expect(detail.extensions).toEqual([])
    expect(detail.allowedActions).toContain('EXTEND')
  })

  it('reads closed terms through history instead of an unsupported detail action', async () => {
    signInAs('u-ha')
    expect(await failure(termRepository.getDetail('c-guitar', 't-guitar-2025')))
      .toMatchObject({ status: 422, code: 'TERM_DETAILS_UNAVAILABLE' })
    expect(await termRepository.overview('c-guitar', 't-guitar-2025'))
      .toMatchObject({ term: { id: 't-guitar-2025', status: 'CLOSED' }, capturedAt: expect.any(String) })
  })

  it('returns an empty array when the authorized club has no terms', async () => {
    signInAs('u-anh')
    db.terms = db.terms.filter((term) => term.clubId !== 'c-guitar')
    expect(await termRepository.list('c-guitar')).toEqual([])
  })

  it('sorts by status group, descending start date and ascending id', async () => {
    signInAs('u-anh')
    const seed = db.terms.find((term) => term.id === 't-guitar-2026')!
    db.terms = db.terms.filter((term) => term.clubId !== 'c-guitar')
    db.terms.push(
      { ...seed, id: 'closed-b', status: 'CLOSED', startOn: '2028-01-01', endOn: '2028-12-31' },
      { ...seed, id: 'closed-old', status: 'CLOSED', startOn: '2024-01-01', endOn: '2024-12-31' },
      { ...seed, id: 'closed-a', status: 'CLOSED', startOn: '2028-01-01', endOn: '2028-12-31' },
      { ...seed, id: 'running', status: 'RUNNING', startOn: '2026-01-01', endOn: '2026-12-31' },
      { ...seed, id: 'handing-over', status: 'HANDING_OVER', startOn: '2027-01-01', endOn: '2027-12-31' },
      { ...seed, id: 'preparing', status: 'PREPARING', startOn: '2025-01-01', endOn: '2025-12-31' },
    )
    expect((await termRepository.list('c-guitar')).map((term) => term.id))
      .toEqual(['preparing', 'handing-over', 'running', 'closed-a', 'closed-b', 'closed-old'])
  })

  it('rejects both routes for a member of another club', async () => {
    signInAs('u-ha')
    expect(await failure(termRepository.list('c-volunteer'))).toMatchObject({ status: 403, code: 'NOT_A_MEMBER' })
    expect(await failure(termRepository.getDetail('c-volunteer', 't-guitar-2026'))).toMatchObject({ status: 403, code: 'NOT_A_MEMBER' })
  })

  it('keeps both lists scoped when the viewer belongs to both clubs', async () => {
    signInAs('u-anh')
    for (const clubId of ['c-guitar', 'c-volunteer']) {
      const terms = await termRepository.list(clubId)
      expect(terms.length).toBeGreaterThan(0)
      expect(terms.every((term) => db.terms.some((stored) => stored.id === term.id && stored.clubId === clubId))).toBe(true)
    }
    expect(await failure(termRepository.getDetail('c-volunteer', 't-guitar-2026'))).toMatchObject({ status: 404, code: 'TERM_NOT_FOUND' })
  })

  it('returns not found for an unknown term in an accessible club', async () => {
    signInAs('u-anh')
    expect(await failure(termRepository.getDetail('c-guitar', 'missing'))).toMatchObject({ status: 404, code: 'TERM_NOT_FOUND' })
  })
})
