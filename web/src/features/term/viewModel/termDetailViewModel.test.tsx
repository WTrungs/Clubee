import { act, renderHook, waitFor } from '@testing-library/react'
import { http } from 'msw'
import type { ReactNode } from 'react'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { db } from '@/api/mocks/db'
import { API, problem } from '@/api/mocks/mockHttp'
import { server } from '@/api/mocks/server'
import { vnDate } from '@/api/mocks/mockTime'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { createTestWrapper, signInAs } from '@/testUtils'
import { termHolderPage, holderPeriodText, parseTermDetailTab, useTermDetailViewModel } from './useTermDetailViewModel'

async function renderDetail(entry: string) {
  signInAs('u-ha')
  const club = await clubRepository.getClub('c-guitar')
  const { wrapper: Base } = createTestWrapper(entry)
  const wrapper = ({ children }: { children: ReactNode }) => (
    <Base>
      <ClubContext.Provider value={{ clubId: 'c-guitar', club }}>
        <Routes>
          <Route path="/clubs/:clubId/terms/:termId" element={children} />
        </Routes>
      </ClubContext.Provider>
    </Base>
  )
  const view = renderHook(() => useTermDetailViewModel(), { wrapper })
  await waitFor(() => expect(view.result.current.loading).toBe(false))
  return view
}

describe('term detail texts (FR-TERM-08)', () => {
  it('searches historical role names and paginates more than fifty holders', () => {
    const holders = Array.from({ length: 51 }, (_, index) => ({ id: String(index), role: 'CUSTOM' as const, roleName: index === 50 ? 'Thư ký nhiệm kỳ' : 'Cố vấn', person: { id: String(index), fullName: 'Thành viên ' + index }, startOn: '2025-01-01', endOn: '2025-12-31', revoked: false }))
    expect(termHolderPage(holders, '', 0).rows).toHaveLength(50)
    expect(termHolderPage(holders, '', 1).rows).toHaveLength(1)
    expect(termHolderPage(holders, ' thư ký ', 0).rows.map((row) => row.id)).toEqual(['50'])
    expect(termHolderPage(holders, 'không có', 0).totalPages).toBe(0)
  })

  it('falls back to the structure tab and describes how long someone held a position', () => {
    expect(holderPeriodText({ role: 'CUSTOM', roleName: 'Thư ký nhiệm kỳ', startOn: '2025-09-01', endOn: '2026-08-31', revoked: false })).toBe('Thư ký nhiệm kỳ - 01/09/2025 – 31/08/2026')
    expect(parseTermDetailTab('ledger')).toBe('ledger')
    expect(parseTermDetailTab('khac')).toBe('structure')
    expect(parseTermDetailTab(null)).toBe('structure')
    expect(holderPeriodText({ role: 'DEPARTMENT_HEAD', startOn: '2025-09-01', endOn: '2026-08-31', revoked: false })).toBe('Trưởng ban - 01/09/2025 – 31/08/2026')
    expect(holderPeriodText({ role: 'TREASURER', startOn: '2025-09-01', endOn: null, revoked: true })).toBe('Thủ quỹ - 01/09/2025 – tới khi bàn giao xong - đã thu hồi')
  })
})

describe('useTermDetailViewModel (FR-TERM-08)', () => {
  it('loads the term from the address and only fetches the ledger once its tab opens', async () => {
    const template = db.transactions.find((transaction) => transaction.id === 'tx-dues-s1')
    if (!template) throw new Error('Thiếu giao dịch seed')
    db.transactions.push({ ...template, id: 'tx-late-dues', occurredOn: vnDate(-200) }, { ...template, id: 'tx-before-term', occurredOn: vnDate(-500) })
    const { result } = await renderDetail('/clubs/c-guitar/terms/t-guitar-2025')
    expect(result.current).toMatchObject({ tab: 'structure', term: { name: 'Nhiệm kỳ 2025–2026' } })
    expect(result.current.ledger.fundId).not.toBeNull()
    expect(result.current.ledger.rows).toHaveLength(0)

    act(() => result.current.setTab('ledger'))
    await waitFor(() => expect(result.current.ledger.loading).toBe(false))
    expect(result.current.ledger.rows.map((row) => row.id)).toEqual(['tx-old-dues'])
    expect(result.current.ledger.rows[0]).toMatchObject({ description: 'Thu quỹ nhiệm kỳ trước', amount: 2_000_000, actionRequired: false })
  })

  it('opens the tab named on the address', async () => {
    const { result } = await renderDetail('/clubs/c-guitar/terms/t-guitar-2026?tab=events')
    expect(result.current.tab).toBe('events')
    await waitFor(() => expect(result.current.events.loading).toBe(false))
    expect(result.current.events.rows.length).toBeGreaterThan(0)
  })

  it('shows missing history without loading live events or ledger and retries the overview', async () => {
    const term = db.terms.find((row) => row.id === 't-guitar-2025')!
    const history = term.history
    if (!history) throw new Error('Thiếu snapshot thử nghiệm')
    delete term.history
    let liveReads = 0
    server.use(http.get(`${API}/clubs/:clubId/terms/:termId/ledger`, () => {
      liveReads += 1
      return problem(500, 'Không được đọc sổ quỹ khi thiếu snapshot.', 'INTERNAL_ERROR')
    }))
    const { result } = await renderDetail('/clubs/c-guitar/terms/t-guitar-2025?tab=ledger')
    expect(result.current.error).toMatchObject({ status: 422, code: 'TERM_HISTORY_UNAVAILABLE' })
    expect(result.current.overview).toBeNull()
    expect(liveReads).toBe(0)
    term.history = history
    act(() => result.current.setTab('structure'))
    act(() => result.current.refetch())
    await waitFor(() => expect(result.current.overview?.capturedAt).toBe(history.overview.capturedAt))
    expect(result.current.error).toBeNull()
    expect(liveReads).toBe(0)
  })

  it('hides cached history when a later overview request is denied or the snapshot is unavailable', async () => {
    const { result } = await renderDetail('/clubs/c-guitar/terms/t-guitar-2025')
    expect(result.current.overview?.capturedAt).toEqual(expect.any(String))
    for (const [status, code] of [[403, 'NOT_A_MEMBER'], [422, 'TERM_HISTORY_UNAVAILABLE']] as const) {
      server.use(http.get(`${API}/clubs/:clubId/terms/:termId/overview`, () => problem(status, 'Không thể đọc lịch sử nhiệm kỳ.', code)))
      act(() => result.current.refetch())
      await waitFor(() => expect(result.current.error).toMatchObject({ status, code }))
      expect(result.current.overview).toBeNull()
      expect(result.current.term).toBeNull()
      expect(result.current.ledger.fundId).toBeNull()
    }
  })
})
