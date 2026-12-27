import { act, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import type { ReactNode } from 'react'
import { toast } from 'sonner'
import { describe, expect, it, vi } from 'vitest'
import { db } from '@/api/mocks/db'
import { API, problem } from '@/api/mocks/mockHttp'
import { server } from '@/api/mocks/server'
import { vnDate } from '@/api/mocks/mockTime'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { createTestWrapper, signInAs } from '@/testUtils'
import { termRepository } from '../model/termRepository'
import type { Term } from '../model/termTypes'
import { useDepartmentPlanViewModel } from './useDepartmentPlanViewModel'
import { useExtendTermViewModel } from './useExtendTermViewModel'
import { useTermFormViewModel } from './useTermFormViewModel'

async function preparingTerm(): Promise<Term> {
  signInAs('u-anh')
  return termRepository.create('c-guitar', { name: 'Nhiệm kỳ 2027–2028', startOn: vnDate(301), endOn: vnDate(665) })
}

async function clubWrapper() {
  const club = await clubRepository.getClub('c-guitar')
  const { wrapper: Base } = createTestWrapper()
  return ({ children }: { children: ReactNode }) => (
    <Base>
      <ClubContext.Provider value={{ clubId: 'c-guitar', club }}>{children}</ClubContext.Provider>
    </Base>
  )
}

async function renderPlan(term: Term, onDone: () => void = () => {}) {
  const wrapper = await clubWrapper()
  return renderHook(() => useDepartmentPlanViewModel(term, onDone), { wrapper })
}

const toVnText = (date: string) => date.split('-').reverse().join('/')

describe('useTermFormViewModel (FR-TERM-01, NFR-REL-03)', () => {
  it('puts a server error on the date field it belongs to', async () => {
    signInAs('u-anh')
    server.use(http.post(`${API}/clubs/:clubId/terms`, () => problem(400, 'Thông tin nhiệm kỳ chưa hợp lệ.', 'VALIDATION', [{ field: 'endOn', message: 'Lỗi ngày kết thúc từ máy chủ.' }])))
    const wrapper = await clubWrapper()
    const { result } = renderHook(() => useTermFormViewModel(null, () => {}), { wrapper })
    act(() => {
      result.current.form.setValue('name', 'Nhiệm kỳ 2027–2028')
      result.current.form.setValue('startDate', toVnText(vnDate(301)))
      result.current.form.setValue('endDate', toVnText(vnDate(665)))
    })
    await act(() => result.current.submit())

    await waitFor(() => expect(result.current.form.getFieldState('endDate').error?.message).toBe('Lỗi ngày kết thúc từ máy chủ.'))
    expect(result.current.errorMessage).toBeNull()
  })

  it('closes and reloads instead of overwriting when the term changed meanwhile', async () => {
    const term = await preparingTerm()
    await termRepository.update('c-guitar', term.id, { name: 'Nhiệm kỳ 2027', version: term.version })
    const toastError = vi.spyOn(toast, 'error')
    const onDone = vi.fn()
    const wrapper = await clubWrapper()
    const { result } = renderHook(() => useTermFormViewModel(term, onDone), { wrapper })
    act(() => result.current.form.setValue('name', 'Tên ghi đè', { shouldDirty: true }))
    await act(() => result.current.submit())

    await waitFor(() => expect(onDone).toHaveBeenCalledOnce())
    expect(toastError).toHaveBeenCalledWith(expect.stringContaining('vừa được người khác cập nhật'))
    expect(db.terms.find((candidate) => candidate.id === term.id)?.name).toBe('Nhiệm kỳ 2027')
  })
})

describe('useDepartmentPlanViewModel (FR-TERM-01, NFR-REL-03)', () => {
  it('keeps the general error visible when a response includes an unmapped department error', async () => {
    const term = await preparingTerm()
    server.use(http.patch(`${API}/clubs/:clubId/terms/:termId`, () => problem(400, 'Kế hoạch cần kiểm tra lại.', 'VALIDATION', [
      { field: 'departmentPlan[0].name', message: 'Tên trùng.' },
      { field: 'departmentPlan[1].departmentId', message: 'Ban không thuộc CLB này.' },
    ])))
    const { result } = await renderPlan(term)
    await act(() => result.current.submit())
    await waitFor(() => expect(result.current.form.getFieldState('entries.0.name').error?.message).toBe('Tên trùng.'))
    expect(result.current.errorMessage).toBe('Kế hoạch cần kiểm tra lại.')
  })

  it('saves a new department and closes only after the server confirms', async () => {
    const term = await preparingTerm()
    const onDone = vi.fn()
    const { result } = await renderPlan(term, onDone)
    expect(result.current.summary).toBe('Giữ 5 ban')

    act(() => result.current.addEntry())
    act(() => result.current.form.setValue(`entries.${result.current.rows.length - 1}.name`, 'Sự kiện', { shouldDirty: true }))
    expect(result.current.summary).toBe('Giữ 5 ban - thêm 1')
    await act(() => result.current.submit())

    await waitFor(() => expect(onDone).toHaveBeenCalledOnce())
    expect(db.terms.find((candidate) => candidate.id === term.id)?.departmentPlan?.some((entry) => entry.name === 'Sự kiện')).toBe(true)
  })

  it('puts a server error on the row it belongs to', async () => {
    const term = await preparingTerm()
    const { result } = await renderPlan(term)
    const index = result.current.rows.findIndex((row) => row.departmentId === 'd-media')
    // Bỏ qua khóa ở giao diện để thấy máy chủ vẫn chặn bỏ ban còn người.
    act(() => result.current.form.setValue(`entries.${index}.dropped`, true, { shouldDirty: true }))
    await act(() => result.current.submit())

    await waitFor(() => expect(result.current.form.getFieldState(`entries.${index}.dropped`).error?.message).toContain('chưa bỏ được'))
    expect(result.current.errorMessage).toBeNull()
  })

  it('shows a conflict instead of overwriting when someone else saved first, then reloads', async () => {
    const term = await preparingTerm()
    const onDone = vi.fn()
    const { result } = await renderPlan(term, onDone)
    act(() => result.current.form.setValue('entries.0.name', 'Tên do tôi sửa', { shouldDirty: true }))
    await termRepository.update('c-guitar', term.id, { name: 'Nhiệm kỳ 2027', version: term.version })

    await act(() => result.current.submit())
    await waitFor(() => expect(result.current.conflict).toBe(true))
    expect(db.terms.find((candidate) => candidate.id === term.id)?.departmentPlan?.some((entry) => entry.name === 'Tên do tôi sửa')).toBe(false)

    await act(() => result.current.reload())
    expect(result.current.conflict).toBe(false)
    expect(result.current.form.getValues('entries.0.name')).not.toBe('Tên do tôi sửa')
    expect(onDone).not.toHaveBeenCalled()
  })
})

describe('useExtendTermViewModel (FR-TERM-02, NFR-REL-03)', () => {
  const runningTerm = async () => {
    signInAs('u-anh')
    const term = await termRepository.getDetail('c-guitar', 't-guitar-2026')
    if (!term) throw new Error('Thiếu nhiệm kỳ seed')
    return term
  }

  it('previews the moved positions, checks the date and extends', async () => {
    const term = await runningTerm()
    const onDone = vi.fn()
    const wrapper = await clubWrapper()
    const { result } = renderHook(() => useExtendTermViewModel(term, onDone), { wrapper })
    expect(result.current.preview).toBe('6 chức vụ thường trực hết hạn cùng nhiệm kỳ sẽ dời theo ngày mới.')
    act(() => result.current.form.setValue('endDate', toVnText(vnDate(300 + 400))))
    expect(result.current.preview).toContain('sẽ dời theo ngày mới')
    await act(() => result.current.submit())
    expect(result.current.form.getFieldState('endDate').error?.message).toContain('tối đa 365 ngày')

    act(() => {
      result.current.form.setValue('endDate', toVnText(vnDate(330)))
      result.current.form.setValue('reason', 'Lùi đại hội vì trùng lịch thi.')
    })
    expect(result.current.preview).toBe(`6 chức vụ thường trực dời hạn tới ${toVnText(vnDate(330))}.`)
    await act(() => result.current.submit())
    await waitFor(() => expect(onDone).toHaveBeenCalled())
    expect(db.terms.find((candidate) => candidate.id === 't-guitar-2026')?.endOn).toBe(vnDate(330))
  })

  it('maps server endOn errors and keeps the dialog open without saving', async () => {
    const term = await runningTerm()
    const onDone = vi.fn()
    server.use(http.post(`${API}/clubs/:clubId/terms/:termId/extensions`, () => problem(400, 'Ngày không hợp lệ.', 'VALIDATION', [{ field: 'endOn', message: 'Ngày mới phải sau hôm nay.' }])))
    const wrapper = await clubWrapper()
    const { result } = renderHook(() => useExtendTermViewModel(term, onDone), { wrapper })
    act(() => {
      result.current.form.setValue('endDate', toVnText(vnDate(330)))
      result.current.form.setValue('reason', 'Lùi lịch đại hội')
    })
    await act(() => result.current.submit())
    await waitFor(() => expect(result.current.form.getFieldState('endDate').error?.message).toBe('Ngày mới phải sau hôm nay.'))
    expect(onDone).not.toHaveBeenCalled()
    expect(db.terms.find((candidate) => candidate.id === term.id)?.version).toBe(term.version)
  })

  it('waits for the server before success and refreshes term, positions and permissions', async () => {
    const term = await runningTerm()
    const club = await clubRepository.getClub('c-guitar')
    const { wrapper: Base, queryClient } = createTestWrapper()
    const invalidate = vi.spyOn(queryClient, 'invalidateQueries')
    const wrapper = ({ children }: { children: ReactNode }) => (
      <Base><ClubContext.Provider value={{ clubId: 'c-guitar', club }}>{children}</ClubContext.Provider></Base>
    )
    let release: (() => void) | undefined
    server.use(http.post(`${API}/clubs/:clubId/terms/:termId/extensions`, async () => {
      await new Promise<void>((resolve) => { release = resolve })
      return HttpResponse.json({ ...term, endOn: vnDate(330), version: term.version + 1 })
    }))
    const onDone = vi.fn()
    const success = vi.spyOn(toast, 'success')
    const { result } = renderHook(() => useExtendTermViewModel(term, onDone), { wrapper })
    act(() => {
      result.current.form.setValue('endDate', toVnText(vnDate(330)))
      result.current.form.setValue('reason', 'Lùi lịch đại hội')
    })
    await act(() => result.current.submit())
    await waitFor(() => expect(release).toBeDefined())
    expect(result.current.pending).toBe(true)
    expect(success).not.toHaveBeenCalled()
    expect(onDone).not.toHaveBeenCalled()
    act(() => release?.())
    await waitFor(() => expect(onDone).toHaveBeenCalledOnce())
    expect(invalidate.mock.calls.map(([filter]) => filter?.queryKey)).toEqual(expect.arrayContaining([
      ['terms'], ['org'], ['members'], ['clubs', 'c-guitar'], ['session'],
    ]))
    expect(success).toHaveBeenCalledOnce()
  })

  it('closes and reloads instead of overwriting when the term changed meanwhile', async () => {
    const term = await runningTerm()
    await termRepository.extend('c-guitar', term.id, { endOn: vnDate(310), reason: 'Gia hạn ở thiết bị khác.', version: term.version })
    const toastError = vi.spyOn(toast, 'error')
    const onDone = vi.fn()
    const wrapper = await clubWrapper()
    const { result } = renderHook(() => useExtendTermViewModel(term, onDone), { wrapper })
    act(() => {
      result.current.form.setValue('endDate', toVnText(vnDate(330)))
      result.current.form.setValue('reason', 'Lùi đại hội vì trùng lịch thi.')
    })
    await act(() => result.current.submit())
    await waitFor(() => expect(onDone).toHaveBeenCalled())
    expect(toastError).toHaveBeenCalledWith(expect.stringContaining('vừa được người khác cập nhật'))
    expect(db.terms.find((candidate) => candidate.id === 't-guitar-2026')?.endOn).toBe(vnDate(310))
  })
})
