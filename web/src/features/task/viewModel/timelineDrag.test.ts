import { describe, expect, it } from 'vitest'
import { formatTime } from '@/shared/format/formatDate'
import { clampDragDays, daysFromPixels, dragDraft, scheduleChanges, shiftByDays } from './timelineDrag'

const task = { startAt: '2026-12-08T01:00:00.000Z', dueAt: '2026-12-12T10:00:00.000Z' }
const now = Date.parse('2026-12-09T05:00:00.000Z')

describe('kéo đầu, cuối thanh timeline (FR-TASK-05, FR-TASK-10)', () => {
  it('đổi số pixel kéo ra số ngày, làm tròn theo nửa cột', () => {
    expect(daysFromPixels(95, 40)).toBe(2)
    expect(daysFromPixels(-61, 40)).toBe(-2)
    expect(daysFromPixels(-10, 40)).toBe(0)
    expect(daysFromPixels(30, 0)).toBe(0)
  })

  it('dời ngày nhưng giữ nguyên giờ trong ngày theo giờ Việt Nam', () => {
    const moved = shiftByDays(task.dueAt, 3)
    expect(moved).toBe('2026-12-15T10:00:00.000Z')
    expect(formatTime(moved)).toBe(formatTime(task.dueAt))
  })

  it('ngày bắt đầu không vượt hạn', () => {
    expect(clampDragDays(task, 'start', 10, now)).toBe(4)
    expect(dragDraft(task, 'start', 10, now)).toEqual({ startAt: '2026-12-12T01:00:00.000Z', dueAt: task.dueAt })
    expect(clampDragDays(task, 'start', -3, now)).toBe(-3)
  })

  it('hạn không lùi về trước ngày bắt đầu và phải sau hiện tại', () => {
    expect(clampDragDays(task, 'end', -10, now)).toBe(-3)
    expect(dragDraft(task, 'end', -10, now).dueAt).toBe('2026-12-09T10:00:00.000Z')
    const late = Date.parse('2026-12-09T11:00:00.000Z')
    expect(clampDragDays(task, 'end', -10, late)).toBe(-2)
    const exact = Date.parse('2026-12-09T10:00:00.000Z')
    expect(clampDragDays(task, 'end', -10, exact)).toBe(-2)
    expect(clampDragDays(task, 'end', 2, now)).toBe(2)
  })

  it('bấm tay nắm mà không kéo thì không đổi gì, kể cả việc đã quá hạn', () => {
    const overdue = { startAt: '2026-12-01T01:00:00.000Z', dueAt: '2026-12-05T10:00:00.000Z' }
    expect(clampDragDays(overdue, 'end', 0, now)).toBe(0)
    expect(scheduleChanges(overdue, dragDraft(overdue, 'end', 0, now))).toBeNull()
    expect(clampDragDays(overdue, 'end', 1, now)).toBe(4)
  })

  it('chỉ gửi trường có đổi; không đổi gì thì không gửi', () => {
    expect(scheduleChanges(task, dragDraft(task, 'end', 2, now))).toEqual({ dueAt: '2026-12-14T10:00:00.000Z' })
    expect(scheduleChanges(task, dragDraft(task, 'start', -1, now))).toEqual({ startAt: '2026-12-07T01:00:00.000Z' })
    expect(scheduleChanges(task, dragDraft(task, 'end', 0, now))).toBeNull()
  })
})
