import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { toVnDateKey } from '@/shared/format/formatDate'
import { createTestWrapper, signInAs } from '@/testUtils'
import { taskRepository } from '../model/taskRepository'
import type { TimelineTask } from '../model/taskTypes'
import { taskQueryKeys } from './taskQueryKeys'
import { addDaysToKey } from './timelineLayout'
import { dragDraft } from './timelineDrag'
import { useTimelineRescheduleViewModel } from './useTimelineRescheduleViewModel'

async function timelineTask(taskId: string): Promise<TimelineTask> {
  const detail = await taskRepository.get('c-guitar', taskId)
  return {
    id: detail.id,
    clubId: detail.clubId,
    title: detail.title,
    scopeName: detail.scope.name,
    status: detail.status,
    owner: detail.owner,
    startAt: detail.startAt,
    dueAt: detail.dueAt,
    overdue: detail.overdue,
    prerequisiteIds: [],
    version: detail.version,
    allowedActions: detail.allowedActions,
  }
}

function setup() {
  signInAs('u-anh')
  const { wrapper, queryClient } = createTestWrapper()
  const hook = renderHook(() => useTimelineRescheduleViewModel(), { wrapper })
  return { ...hook, queryClient }
}

describe('đổi thời gian bằng cách kéo thanh timeline (FR-TASK-05, NFR-REL-03, 04)', () => {
  it('timeline trả version và CHANGE_DUE chỉ cho việc người xem đã giao', async () => {
    signInAs('u-anh')
    const today = toVnDateKey(new Date())
    const timeline = await taskRepository.timeline('c-guitar', { scopeType: 'CLUB', scopeId: null, from: addDaysToKey(today, -7), to: addDaysToKey(today, 14) })
    const byId = (id: string) => timeline.tasks.find((task) => task.id === id)
    expect(byId('t-chords')?.allowedActions).toContain('CHANGE_DUE')
    expect(byId('t-chords')?.version).toEqual(expect.any(Number))
    expect(byId('t-sponsor')?.allowedActions).not.toContain('CHANGE_DUE')
  })

  it('chỉ mở hộp lý do khi thời gian thật sự đổi', async () => {
    const { result } = setup()
    const task = await timelineTask('t-chords')
    act(() => result.current.request(task, dragDraft(task, 'end', 0, Date.now())))
    expect(result.current.pending).toBeNull()
    const draft = dragDraft(task, 'end', 2, Date.now())
    act(() => result.current.request(task, draft))
    expect(result.current.pending).toEqual({ task, draft })
  })

  it('lưu kèm version và lý do, chỉ đóng hộp sau khi máy chủ xác nhận, rồi làm mới timeline', async () => {
    const { result, queryClient } = setup()
    const task = await timelineTask('t-chords')
    const draft = dragDraft(task, 'end', 2, Date.now())
    queryClient.setQueryData(taskQueryKeys.timeline('c-guitar', { from: '2026-01-01', to: '2026-01-14' }), { tasks: [] })
    act(() => result.current.request(task, draft))
    act(() => result.current.confirm('Đối tác gửi file trễ hai ngày.'))
    expect(result.current.pending).not.toBeNull()
    await waitFor(() => expect(result.current.pending).toBeNull())
    const saved = await taskRepository.get('c-guitar', 't-chords')
    expect(Date.parse(saved.dueAt)).toBe(Date.parse(draft.dueAt))
    expect(Date.parse(saved.startAt)).toBe(Date.parse(task.startAt))
    expect(saved.version).toBe(task.version + 1)
    expect(queryClient.getQueryState(taskQueryKeys.timeline('c-guitar', { from: '2026-01-01', to: '2026-01-14' }))?.isInvalidated).toBe(true)
  })

  it('máy chủ báo lỗi dữ liệu (400) thì giữ hộp mở và hiện lỗi', async () => {
    const { result } = setup()
    const task = await timelineTask('t-chords')
    act(() => result.current.request(task, dragDraft(task, 'end', 1, Date.now())))
    act(() => result.current.confirm('Gấp'))
    await waitFor(() => expect(result.current.error).not.toBeNull())
    expect(result.current.pending).not.toBeNull()
  })

  it('việc đã bị người khác sửa (409) thì đóng hộp, không ghi đè', async () => {
    const { result, queryClient } = setup()
    const task = { ...(await timelineTask('t-chords')), version: 0 }
    const before = await taskRepository.get('c-guitar', 't-chords')
    const timelineKey = taskQueryKeys.timeline('c-guitar', { from: '2026-01-01', to: '2026-01-14' })
    queryClient.setQueryData(timelineKey, { tasks: [] })
    act(() => result.current.request(task, dragDraft(task, 'end', 3, Date.now())))
    act(() => result.current.confirm('Lùi hạn để kịp tập dượt.'))
    await waitFor(() => expect(result.current.pending).toBeNull())
    expect(result.current.error).toBeNull()
    expect((await taskRepository.get('c-guitar', 't-chords')).dueAt).toBe(before.dueAt)
    expect(queryClient.getQueryState(timelineKey)?.isInvalidated).toBe(true)
  })
})
