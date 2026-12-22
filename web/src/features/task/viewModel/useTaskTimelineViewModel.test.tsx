import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { formatDate, toVnDateKey } from '@/shared/format/formatDate'
import { createTestWrapper, signInAs } from '@/testUtils'
import { addDaysToKey, periodRange } from './timelineLayout'
import { useTaskTimelineViewModel } from './useTaskTimelineViewModel'

const today = toVnDateKey(new Date())
const render = () => {
  signInAs('u-anh')
  return renderHook(() => useTaskTimelineViewModel('c-guitar', true), { wrapper: createTestWrapper().wrapper })
}

describe('useTaskTimelineViewModel (FR-TASK-10)', () => {
  it('giữ người chính đang lọc trong danh sách chọn khi khoảng mới không còn việc của người đó', async () => {
    const { result } = render()
    await waitFor(() => expect(result.current.rows.length).toBeGreaterThan(0))
    const owner = result.current.rows[0]?.task.owner
    if (!owner) throw new Error('Thiếu người chính')
    act(() => result.current.setFilters({ ownerId: owner.id }))
    act(() => result.current.next())
    act(() => result.current.next())
    act(() => result.current.next())
    await waitFor(() => expect(result.current.stale).toBe(false))
    expect(result.current.total).toBe(0)
    expect(result.current.owners).toContainEqual(owner)
    act(() => result.current.clearFilters())
    expect(result.current.filters.ownerId).toBe('')
  })

  it('kiểm khoảng tự chọn: định dạng, thứ tự, tối đa 92 ngày', async () => {
    const { result } = render()
    await waitFor(() => expect(result.current.loading).toBe(false))
    act(() => result.current.setPeriod('CUSTOM'))
    expect(result.current.custom).toEqual({ from: formatDate(result.current.range.from), to: formatDate(result.current.range.to) })
    act(() => result.current.setCustom({ from: '2026-12-01', to: '10/12/2026' }))
    act(() => result.current.applyCustom())
    expect(result.current.customError).toBe('Nhập ngày dạng dd/mm/yyyy.')
    act(() => result.current.setCustom({ from: '10/12/2026', to: '01/12/2026' }))
    act(() => result.current.applyCustom())
    expect(result.current.customError).toBe('Ngày bắt đầu không được sau ngày kết thúc.')
    act(() => result.current.setCustom({ from: '01/12/2026', to: '03/03/2027' }))
    act(() => result.current.applyCustom())
    expect(result.current.customError).toBe('Chọn khoảng tối đa 92 ngày.')
    act(() => result.current.setCustom({ from: '01/12/2026', to: '10/12/2026' }))
    act(() => result.current.applyCustom())
    expect(result.current.customError).toBeNull()
    expect(result.current.range).toEqual({ from: '2026-12-01', to: '2026-12-10' })
    act(() => result.current.goToday())
    expect(result.current.range).toEqual({ from: today, to: addDaysToKey(today, 9) })
  })

  it('đổi sang Tháng lấy tháng có hôm nay; Hôm nay đưa về khoảng chứa hôm nay', async () => {
    const { result } = render()
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(result.current.range).toEqual(periodRange('TWO_WEEKS', today))
    expect(result.current.todayIndex).not.toBeNull()
    act(() => result.current.setPeriod('MONTH'))
    expect(result.current.range).toEqual(periodRange('MONTH', today))
    act(() => result.current.previous())
    expect(result.current.todayIndex).toBeNull()
    act(() => result.current.goToday())
    expect(result.current.range).toEqual(periodRange('MONTH', today))
  })
})
