import { act, renderHook, waitFor } from '@testing-library/react'
import { useLocation } from 'react-router'
import { describe, expect, it } from 'vitest'
import { createTestWrapper, signInAs } from '@/testUtils'
import { taskRepository } from '../model/taskRepository'
import { ALL_STATUSES } from './taskDisplay'
import { useTaskWorkspaceViewModel } from './useTaskWorkspaceViewModel'

describe('lọc Công việc của CLB theo ban và người thực hiện (FR-TASK-02)', () => {
  it('facets chỉ gồm ban, người và sự kiện có trong việc người gọi được xem', async () => {
    signInAs('u-anh')
    const facets = await taskRepository.clubFacets('c-guitar')
    const all = await taskRepository.listInClub('c-guitar', { status: ALL_STATUSES, size: 200 })
    const departmentIds = new Set(all.content.filter((task) => task.scope.type === 'DEPARTMENT').map((task) => task.scope.id))
    const peopleIds = new Set(all.content.flatMap((task) => [task.owner.id, ...task.collaborators.map((person) => person.id)]))
    expect(facets.departments.length).toBeGreaterThan(0)
    expect(new Set(facets.departments.map((item) => item.id))).toEqual(departmentIds)
    expect(new Set(facets.people.map((item) => item.id))).toEqual(peopleIds)
    const names = facets.people.map((item) => item.fullName)
    expect(names).toEqual([...names].sort((a, b) => a.localeCompare(b, 'vi')))
  })

  it('lọc theo ban chỉ trả việc giao cho ban đó', async () => {
    signInAs('u-anh')
    const { departments } = await taskRepository.clubFacets('c-guitar')
    const department = departments[0]
    if (!department) throw new Error('Thiếu ban trong dữ liệu mẫu')
    const page = await taskRepository.listInClub('c-guitar', { status: ALL_STATUSES, departmentId: department.id, size: 200 })
    expect(page.content.length).toBeGreaterThan(0)
    expect(page.content.every((task) => task.scope.type === 'DEPARTMENT' && task.scope.id === department.id)).toBe(true)
  })

  it('lọc theo người lấy cả việc người đó làm chính lẫn phối hợp', async () => {
    signInAs('u-anh')
    const all = await taskRepository.listInClub('c-guitar', { status: ALL_STATUSES, size: 200 })
    const collaborator = all.content.flatMap((task) => task.collaborators)[0]
    if (!collaborator) throw new Error('Thiếu người phối hợp trong dữ liệu mẫu')
    const involved = all.content.filter((task) => task.owner.id === collaborator.id || task.collaborators.some((person) => person.id === collaborator.id))
    const page = await taskRepository.listInClub('c-guitar', { status: ALL_STATUSES, assigneeId: collaborator.id, size: 200 })
    expect(page.content.map((task) => task.id).sort()).toEqual(involved.map((task) => task.id).sort())
    expect(page.content.some((task) => task.owner.id !== collaborator.id)).toBe(true)
  })

  it('view-model đọc ban, người từ URL, đếm vào số bộ lọc và xóa cùng các bộ lọc khác', async () => {
    signInAs('u-anh')
    const { wrapper } = createTestWrapper('/clubs/c-guitar/tasks?layout=list&department=d-1&assignee=u-ha&page=2')
    const { result } = renderHook(() => ({ vm: useTaskWorkspaceViewModel({ kind: 'club', clubId: 'c-guitar' }), location: useLocation() }), { wrapper })
    expect(result.current.vm.filters.departmentId).toBe('d-1')
    expect(result.current.vm.filters.assigneeId).toBe('u-ha')
    expect(result.current.vm.filters.activeCount).toBe(2)
    act(() => result.current.vm.filters.setAssigneeId('u-long'))
    await waitFor(() => expect(result.current.location.search).toBe('?layout=list&department=d-1&assignee=u-long'))
    act(() => result.current.vm.filters.clear())
    await waitFor(() => expect(result.current.location.search).toBe('?layout=list'))
    await waitFor(() => expect(result.current.vm.filters.peopleOptions.length).toBeGreaterThan(0))
  })

  it('Công việc của tôi bỏ qua ban, người trên URL', () => {
    signInAs('u-ha')
    const { wrapper } = createTestWrapper('/me/tasks?department=d-1&assignee=u-long')
    const { result } = renderHook(() => useTaskWorkspaceViewModel({ kind: 'mine' }), { wrapper })
    expect(result.current.filters.departmentId).toBe('')
    expect(result.current.filters.assigneeId).toBe('')
    expect(result.current.filters.activeCount).toBe(0)
  })
})
