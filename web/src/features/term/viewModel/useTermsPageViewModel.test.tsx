import { act, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import type { ReactNode } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { API, problem } from '@/api/mocks/mockHttp'
import { server } from '@/api/mocks/server'
import { vnDate } from '@/api/mocks/mockTime'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { createTestWrapper, signInAs } from '@/testUtils'
import { termRepository } from '../model/termRepository'
import { termQueryKeys } from './termQueryKeys'
import { useTermsPageViewModel } from './useTermsPageViewModel'

async function setup(clubId = 'c-guitar') {
  const club = await clubRepository.getClub(clubId)
  const { wrapper: Base, queryClient } = createTestWrapper()
  const wrapper = ({ children }: { children: ReactNode }) => (
    <Base><ClubContext.Provider value={{ clubId, club }}>{children}</ClubContext.Provider></Base>
  )
  return { wrapper, queryClient }
}

describe('useTermsPageViewModel list and detail separation', () => {
  it('opens election management without loading the full handover when only editing is allowed', async () => {
    signInAs('u-anh')
    const next = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ kế tiếp', startOn: vnDate(301), endOn: vnDate(665) })
    const current = await termRepository.getDetail('c-guitar', 't-guitar-2026')
    const readFull = vi.fn(() => HttpResponse.json({}))
    server.use(
      http.get(`${API}/clubs/:clubId/handovers/:handoverId`, readFull),
      http.post(`${API}/clubs/:clubId/handovers`, () => HttpResponse.json({
        id: 'handover-manager', fromTerm: current, toTerm: next, status: 'OPEN', appointments: [],
        departmentOptions: [], allowedActions: ['EDIT_APPOINTMENTS'], version: 0,
      }, { status: 201 })),
    )
    const { wrapper } = await setup()
    const { result } = renderHook(() => useTermsPageViewModel(), { wrapper })
    await waitFor(() => expect(result.current.canStartHandover).toBe(true))
    act(() => result.current.confirmStart())
    await waitFor(() => expect(result.current.appointments?.id).toBe('handover-manager'))
    expect(readFull).not.toHaveBeenCalled()
  })

  it('shows list data and a separate loading state while details are pending', async () => {
    signInAs('u-anh')
    const detail = await termRepository.getDetail('c-guitar', 't-guitar-2026')
    let release: (() => void) | undefined
    server.use(http.get(`${API}/clubs/:clubId/terms/:termId`, async () => {
      await new Promise<void>((resolve) => { release = resolve })
      return HttpResponse.json(detail)
    }))
    const { wrapper } = await setup()
    const { result } = renderHook(() => useTermsPageViewModel(), { wrapper })
    await waitFor(() => expect(result.current.currentDetailLoading).toBe(true))
    expect(result.current.current?.name).toBe(detail.name)
    expect(result.current.currentDetail).toBeNull()
    expect(result.current.loading).toBe(false)
    act(() => release?.())
    await waitFor(() => expect(result.current.currentDetail?.id).toBe(detail.id))
    expect(result.current.currentDetailLoading).toBe(false)
  })

  it('reads the real-backend summary without requesting unsupported details or overview', async () => {
    signInAs('u-anh')
    const terms = (await termRepository.list('c-guitar')).map((term) => ({ ...term, allowedActions: [] }))
    const detailRequest = vi.fn(() => HttpResponse.json({}))
    server.use(
      http.get(`${API}/clubs/:clubId/terms`, () => HttpResponse.json(terms)),
      http.get(`${API}/clubs/:clubId/terms/:termId`, detailRequest),
    )
    const { wrapper } = await setup()
    const { result } = renderHook(() => useTermsPageViewModel(), { wrapper })
    await waitFor(() => expect(result.current.current?.id).toBe('t-guitar-2026'))
    expect(result.current.currentDetail).toBeNull()
    expect(result.current.currentDetailLoading).toBe(false)
    expect(result.current.canExtend).toBe(false)
    expect(result.current.detailPath(result.current.past[0]!)).toBeNull()
    expect(detailRequest).not.toHaveBeenCalled()
  })

  it('keeps summary data while a detail request fails and retries it independently', async () => {
    signInAs('u-anh')
    server.use(http.get(`${API}/clubs/:clubId/terms/:termId`, () => problem(503, 'Chưa tải được chi tiết.', 'UNAVAILABLE')))
    const { wrapper } = await setup()
    const { result } = renderHook(() => useTermsPageViewModel(), { wrapper })
    await waitFor(() => expect(result.current.currentDetailError).toBeTruthy())
    expect(result.current.current?.name).toBe('Nhiệm kỳ 2026–2027')
    expect(result.current.past).toHaveLength(1)
    expect(result.current.error).toBeNull()
    expect(result.current.canExtend).toBe(false)

    server.resetHandlers()
    act(() => result.current.refetchCurrentDetail())
    await waitFor(() => expect(result.current.currentDetail?.id).toBe('t-guitar-2026'))
    expect(result.current.currentDetailError).toBeNull()
    expect(result.current.canExtend).toBe(true)
  })

  it('loads preparing details before opening forms and refreshes detail after changes', async () => {
    signInAs('u-anh')
    const preparing = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ kế tiếp', startOn: vnDate(301), endOn: vnDate(665) })
    const { wrapper, queryClient } = await setup()
    const { result } = renderHook(() => useTermsPageViewModel(), { wrapper })
    await waitFor(() => expect(result.current.canEdit).toBe(true))
    expect(result.current.preparing).not.toHaveProperty('departmentPlan')
    act(() => result.current.openEdit())
    expect(result.current.termForm).toMatchObject({ mode: 'edit', term: { id: preparing.id, departmentPlan: expect.any(Array) } })
    act(() => result.current.openPlan())
    expect(result.current.planTerm?.version).toBe(preparing.version)

    const saved = await termRepository.update('c-guitar', preparing.id, { name: 'Nhiệm kỳ đã cập nhật', version: preparing.version })
    await act(() => queryClient.invalidateQueries({ queryKey: termQueryKeys.all }))
    await waitFor(() => expect(result.current.planTerm?.version).toBe(saved.version))
    expect(result.current.preparing?.name).toBe(saved.name)
  })

  it('opens preparation forms with the actions supported by the real backend only', async () => {
    signInAs('u-anh')
    const preparing = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ kế tiếp', startOn: vnDate(301), endOn: vnDate(665) })
    const terms = (await termRepository.list('c-guitar')).map((term) => ({
      ...term,
      allowedActions: term.id === preparing.id ? ['EDIT', 'VIEW_DETAILS'] : [],
    }))
    const detailRequest = vi.fn(({ params }: { params: { termId?: string | readonly string[] } }) => {
      if (params.termId !== preparing.id) return problem(422, 'Chi tiết chưa được hỗ trợ.', 'TERM_DETAILS_UNAVAILABLE')
      return HttpResponse.json({ ...preparing, allowedActions: ['EDIT'] })
    })
    server.use(
      http.get(`${API}/clubs/:clubId/terms`, () => HttpResponse.json(terms)),
      http.get(`${API}/clubs/:clubId/terms/:termId`, detailRequest),
    )
    const { wrapper } = await setup()
    const { result } = renderHook(() => useTermsPageViewModel(), { wrapper })
    await waitFor(() => expect(result.current.canEdit).toBe(true))
    expect(result.current.canCreate).toBe(false)
    expect(result.current.canStartHandover).toBe(false)
    expect(result.current.canExtend).toBe(false)
    expect(result.current.currentDetail).toBeNull()
    expect(detailRequest).toHaveBeenCalledOnce()
    act(() => result.current.openPlan())
    expect(result.current.planTerm).toMatchObject({ id: preparing.id, allowedActions: ['EDIT'] })
  })

  it('keeps club-specific list and detail cache entries separate', async () => {
    signInAs('u-anh')
    const guitarClub = await clubRepository.getClub('c-guitar')
    const volunteerClub = await clubRepository.getClub('c-volunteer')
    let currentClub = guitarClub
    const { wrapper: Base, queryClient } = createTestWrapper()
    const wrapper = ({ children }: { children: ReactNode }) => (
      <Base><ClubContext.Provider value={{ clubId: currentClub.id, club: currentClub }}>{children}</ClubContext.Provider></Base>
    )
    const { result, rerender } = renderHook(() => useTermsPageViewModel(), { wrapper })
    await waitFor(() => expect(result.current.currentDetail?.id).toBe('t-guitar-2026'))
    currentClub = volunteerClub
    rerender()
    expect(result.current.currentDetail).toBeNull()
    await waitFor(() => expect(result.current.currentDetail?.id).toBe('t-volunteer-2025'))
    expect(result.current.current?.id).toBe('t-volunteer-2025')
    expect(queryClient.getQueryData(termQueryKeys.detail('c-guitar', 't-guitar-2026'))).toMatchObject({ id: 't-guitar-2026' })
    expect(queryClient.getQueryData(termQueryKeys.detail('c-volunteer', 't-volunteer-2025'))).toMatchObject({ id: 't-volunteer-2025' })
  })
})
