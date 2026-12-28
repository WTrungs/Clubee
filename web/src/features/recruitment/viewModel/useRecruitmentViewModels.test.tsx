import { act, renderHook, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/apiError'
import { createTestWrapper, signInAs } from '@/testUtils'
import { recruitmentRepository } from '../model/recruitmentRepository'
import { useRecruitmentDetailViewModel, useRecruitmentFormViewModel } from './useRecruitmentViewModels'

vi.mock('@/features/club/viewModel/clubContext', () => ({
  useCurrentClub: () => ({ clubId: 'c-guitar', club: { allowedActions: ['ASSIGN_RECRUITMENT_JUDGES'] } }),
}))

afterEach(() => vi.restoreAllMocks())

describe('recruitment form conflict handling', () => {
  it('keeps the draft and old version after 409 until the user reloads', async () => {
    signInAs('u-anh')
    const detail = await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')
    const update = vi.spyOn(recruitmentRepository, 'update').mockRejectedValueOnce(new ApiError(409, { code: 'VERSION_CONFLICT' }))
    const onDone = vi.fn()
    const { wrapper } = createTestWrapper()
    const { result } = renderHook(() => useRecruitmentFormViewModel(detail, onDone), { wrapper })
    act(() => result.current.form.setValue('name', 'Tên trong bản nháp'))
    await act(() => result.current.submit())
    await waitFor(() => expect(result.current.conflicted).toBe(true))
    expect(result.current.form.getValues('name')).toBe('Tên trong bản nháp')
    expect(onDone).not.toHaveBeenCalled()
    expect(update).toHaveBeenCalledWith('c-guitar', detail.id, expect.objectContaining({ version: detail.version }))
    await act(() => result.current.submit())
    expect(update).toHaveBeenCalledTimes(1)
    await act(() => result.current.reloadCurrent())
    expect(result.current.conflicted).toBe(false)
    expect(result.current.form.getValues('name')).toBe(detail.name)
    expect(onDone).not.toHaveBeenCalled()
  })

  it('sends only judgeIds for a user allowed to assign but not edit metadata', async () => {
    signInAs('u-anh')
    const detail = await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')
    const update = vi.spyOn(recruitmentRepository, 'update').mockResolvedValue(detail)
    const { wrapper } = createTestWrapper()
    const onDone = vi.fn()
    const { result } = renderHook(() => useRecruitmentFormViewModel({ ...detail, allowedActions: ['ASSIGN_JUDGES'] }, onDone), { wrapper })
    act(() => result.current.form.setValue('judgeIds', ['u-vy']))
    await act(() => result.current.submit())
    await waitFor(() => expect(onDone).toHaveBeenCalledOnce())
    expect(update).toHaveBeenCalledWith('c-guitar', detail.id, { judgeIds: ['u-vy'], version: detail.version })
    expect(result.current.metadataReadOnly).toBe(true)
  })
})

describe('early closure conflict handling', () => {
  it('blocks duplicate closure requests and invalidates related caches after success', async () => {
    signInAs('u-anh')
    const detail = await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')
    vi.spyOn(recruitmentRepository, 'get').mockResolvedValue({ ...detail, allowedActions: ['EARLY_CLOSE'] })
    let finish!: (value: typeof detail) => void
    const close = vi.spyOn(recruitmentRepository, 'earlyClose').mockImplementation(() => new Promise((resolve) => { finish = resolve }))
    const { wrapper, queryClient } = createTestWrapper()
    const invalidate = vi.spyOn(queryClient, 'invalidateQueries')
    const { result } = renderHook(() => useRecruitmentDetailViewModel(), { wrapper })
    await waitFor(() => expect(result.current.recruitment).not.toBeNull())
    act(() => result.current.earlyClose('Dừng đợt tuyển'))
    await waitFor(() => expect(result.current.closePending).toBe(true))
    act(() => result.current.earlyClose('Dừng đợt tuyển'))
    expect(close).toHaveBeenCalledTimes(1)
    await act(async () => { finish({ ...detail, status: 'CLOSED' }) })
    await waitFor(() => expect(result.current.closePending).toBe(false))
    for (const key of [['recruitments'], ['roles'], ['org']]) {
      expect(invalidate).toHaveBeenCalledWith({ queryKey: key })
    }
  })

  it('keeps the dialog open and blocks another request until the user reloads', async () => {
    signInAs('u-anh')
    const detail = await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')
    vi.spyOn(recruitmentRepository, 'get').mockResolvedValue({ ...detail, allowedActions: ['EARLY_CLOSE'] })
    const close = vi.spyOn(recruitmentRepository, 'earlyClose').mockRejectedValueOnce(new ApiError(409, { code: 'VERSION_CONFLICT' }))
    const { wrapper } = createTestWrapper()
    const { result } = renderHook(() => useRecruitmentDetailViewModel(), { wrapper })
    await waitFor(() => expect(result.current.recruitment).not.toBeNull())
    act(() => result.current.setCloseOpen(true))
    act(() => result.current.earlyClose('Lý do vẫn được giữ'))
    await waitFor(() => expect(result.current.closeConflicted).toBe(true))
    expect(result.current.closeOpen).toBe(true)
    act(() => result.current.earlyClose('Lý do vẫn được giữ'))
    expect(close).toHaveBeenCalledTimes(1)
    await act(() => result.current.reloadClose())
    expect(result.current.closeConflicted).toBe(false)
    expect(result.current.closeOpen).toBe(true)
  })
})
