import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { useLocation, useNavigate, useNavigationType } from 'react-router'
import { describe, expect, it } from 'vitest'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { useMemberListViewModel } from '@/features/member/viewModel/useMemberListViewModel'
import { useTaskWorkspaceViewModel } from '@/features/task/viewModel/useTaskWorkspaceViewModel'
import { createTestWrapper, signInAs } from '@/testUtils'
import { KEYWORD_DELAY_MS } from './useQueryState'

async function clubHost(path: string) {
  const club = await clubRepository.getClub('c-guitar')
  const { wrapper: Base } = createTestWrapper(path)
  return ({ children }: { children: ReactNode }) => (
    <Base>
      <ClubContext.Provider value={{ clubId: 'c-guitar', club }}>{children}</ClubContext.Provider>
    </Base>
  )
}

describe('bộ lọc, trang, dạng xem nằm trên URL để quay lại vẫn giữ nguyên (FR-RPT-01)', () => {
  it('Công việc của tôi đọc dạng xem, trạng thái, ưu tiên, trang từ URL; giá trị lạ về mặc định', () => {
    signInAs('u-ha')
    const { wrapper } = createTestWrapper('/me/tasks?layout=list&status=DONE,BOGUS&priority=HIGH&due=SOMEDAY&page=3&q=poster')
    const { result } = renderHook(() => useTaskWorkspaceViewModel({ kind: 'mine' }), { wrapper })
    expect(result.current.view).toBe('list')
    expect(result.current.visibleStatuses).toEqual(['DONE'])
    expect(result.current.filters.priority).toBe('HIGH')
    expect(result.current.filters.due).toBe('')
    expect(result.current.filters.keyword).toBe('poster')
  })

  it('đổi bộ lọc thì về trang 1 và thay mục lịch sử hiện tại, không thêm mục mới', async () => {
    signInAs('u-ha')
    const { wrapper } = createTestWrapper('/me/tasks?layout=list&page=3')
    const { result } = renderHook(() => ({ vm: useTaskWorkspaceViewModel({ kind: 'mine' }), location: useLocation(), type: useNavigationType() }), { wrapper })
    act(() => result.current.vm.filters.setPriority('URGENT'))
    await waitFor(() => expect(result.current.location.search).toBe('?layout=list&priority=URGENT'))
    expect(result.current.type).toBe('REPLACE')
    act(() => result.current.vm.setPage(1))
    await waitFor(() => expect(result.current.location.search).toBe('?layout=list&priority=URGENT&page=2'))
    act(() => result.current.vm.filters.clear())
    await waitFor(() => expect(result.current.location.search).toBe('?layout=list'))
  })

  it('ô tìm thành viên ghi lên URL sau khi ngừng gõ và đưa về trang 1', async () => {
    signInAs('u-anh')
    const wrapper = await clubHost('/clubs/c-guitar/members?status=ACTIVE&page=2')
    const { result } = renderHook(() => ({ vm: useMemberListViewModel(), location: useLocation() }), { wrapper })
    expect(result.current.vm.statuses).toEqual(['ACTIVE'])
    act(() => result.current.vm.setKeyword('Linh '))
    expect(result.current.vm.keyword).toBe('Linh ')
    expect(result.current.location.search).toBe('?status=ACTIVE&page=2')
    await waitFor(() => expect(result.current.location.search).toBe('?status=ACTIVE&q=Linh'), { timeout: KEYWORD_DELAY_MS + 1000 })
    act(() => result.current.vm.toggleStatus('ACTIVE'))
    await waitFor(() => expect(result.current.location.search).toBe('?q=Linh'))
  })

  it('đổi bộ lọc khác trong lúc chờ ghi từ khóa thì URL giữ cả hai', async () => {
    signInAs('u-ha')
    const { wrapper } = createTestWrapper('/me/tasks')
    const { result } = renderHook(() => ({ vm: useTaskWorkspaceViewModel({ kind: 'mine' }), location: useLocation() }), { wrapper })
    act(() => result.current.vm.filters.setKeyword('poster'))
    act(() => result.current.vm.setView('list'))
    await waitFor(() => expect(result.current.location.search).toBe('?layout=list'))
    act(() => result.current.vm.filters.setPriority('HIGH'))
    await waitFor(() => expect(result.current.location.search).toBe('?layout=list&priority=HIGH&q=poster'), { timeout: KEYWORD_DELAY_MS + 1000 })
  })

  it('URL đổi từ bên ngoài thì ô tìm hiện đúng từ khóa đang áp dụng', async () => {
    signInAs('u-ha')
    const { wrapper } = createTestWrapper('/me/tasks?layout=list&q=abc')
    const { result } = renderHook(() => ({ vm: useTaskWorkspaceViewModel({ kind: 'mine' }), location: useLocation(), navigate: useNavigate() }), { wrapper })
    expect(result.current.vm.filters.keyword).toBe('abc')
    act(() => void result.current.navigate('/me/tasks'))
    await waitFor(() => expect(result.current.location.search).toBe(''))
    expect(result.current.vm.filters.keyword).toBe('')
  })

  it('cột đang xem của bảng trên điện thoại nằm trên URL', async () => {
    signInAs('u-ha')
    const { wrapper } = createTestWrapper('/me/tasks?column=BOGUS')
    const { result } = renderHook(() => ({ vm: useTaskWorkspaceViewModel({ kind: 'mine' }), location: useLocation() }), { wrapper })
    expect(result.current.vm.boardColumn).toBe('IN_PROGRESS')
    act(() => result.current.vm.setBoardColumn('ASSIGNED'))
    await waitFor(() => expect(result.current.location.search).toBe('?column=ASSIGNED'))
    expect(result.current.vm.boardColumn).toBe('ASSIGNED')
  })
})
