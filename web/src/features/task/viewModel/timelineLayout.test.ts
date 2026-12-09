import { describe, expect, it } from 'vitest'
import type { TimelineTask } from '../model/taskTypes'
import {
  arrowPath,
  barOf,
  DEFAULT_TIMELINE_FILTERS,
  filterTimeline,
  periodRange,
  rangeDays,
  shiftRange,
  timelineArrows,
  timelineBarLabel,
  todayIndex,
} from './timelineLayout'

const geometry = { colWidth: 40, rowHeight: 48 }
const at = (key: string, hour = 9) => `${key}T${String(hour).padStart(2, '0')}:00:00+07:00`
const timelineTask = (changes: Partial<TimelineTask>): TimelineTask => ({
  id: 't-a',
  clubId: 'c-guitar',
  title: 'Thiết kế poster',
  scopeName: 'Ban Truyền thông',
  status: 'IN_PROGRESS',
  owner: { id: 'u-ha', fullName: 'Lê Thu Hà' },
  startAt: at('2026-12-07'),
  dueAt: at('2026-12-09', 17),
  overdue: false,
  prerequisiteIds: [],
  version: 1,
  allowedActions: [],
  ...changes,
})

describe('khoảng ngày của timeline (FR-TASK-10)', () => {
  it('hai tuần bắt đầu từ thứ Hai, tháng chạy từ ngày đầu tới ngày cuối', () => {
    expect(periodRange('TWO_WEEKS', '2026-12-05')).toEqual({ from: '2026-11-30', to: '2026-12-13' })
    expect(periodRange('TWO_WEEKS', '2026-11-30')).toEqual({ from: '2026-11-30', to: '2026-12-13' })
    expect(periodRange('TWO_WEEKS', '2026-12-06')).toEqual({ from: '2026-11-30', to: '2026-12-13' })
    expect(periodRange('MONTH', '2027-02-14')).toEqual({ from: '2027-02-01', to: '2027-02-28' })
    expect(rangeDays(periodRange('TWO_WEEKS', '2026-12-05'))).toHaveLength(14)
  })

  it('lùi, tới theo đúng độ dài khoảng; tháng nhảy theo tháng lịch', () => {
    expect(shiftRange({ from: '2026-11-30', to: '2026-12-13' }, 'TWO_WEEKS', 1)).toEqual({ from: '2026-12-14', to: '2026-12-27' })
    expect(shiftRange({ from: '2026-12-01', to: '2026-12-31' }, 'MONTH', 1)).toEqual({ from: '2027-01-01', to: '2027-01-31' })
    expect(shiftRange({ from: '2027-03-01', to: '2027-03-31' }, 'MONTH', -1)).toEqual({ from: '2027-02-01', to: '2027-02-28' })
    expect(shiftRange({ from: '2026-12-01', to: '2026-12-10' }, 'CUSTOM', -1)).toEqual({ from: '2026-11-21', to: '2026-11-30' })
  })

  it('vạch hôm nay chỉ có khi hôm nay nằm trong khoảng', () => {
    const range = { from: '2026-11-30', to: '2026-12-13' }
    expect(todayIndex(range, '2026-12-05')).toBe(5)
    expect(todayIndex(range, '2026-12-14')).toBeNull()
    expect(todayIndex(range, '2026-11-29')).toBeNull()
  })
})

describe('vị trí thanh và mũi tên (FR-TASK-10)', () => {
  const range = { from: '2026-12-01', to: '2026-12-14' }

  it('thanh đi từ ngày bắt đầu tới hạn theo giờ Việt Nam, bị cắt khi tràn khỏi khoảng', () => {
    expect(barOf(timelineTask({}), range)).toEqual({ start: 6, span: 3, clippedStart: false, clippedEnd: false })
    expect(barOf(timelineTask({ startAt: '2026-12-06T18:00:00Z', dueAt: '2026-12-07T01:00:00Z' }), range)).toEqual({
      start: 6,
      span: 1,
      clippedStart: false,
      clippedEnd: false,
    })
    expect(barOf(timelineTask({ startAt: at('2026-11-25'), dueAt: at('2026-12-02') }), range)).toEqual({ start: 0, span: 2, clippedStart: true, clippedEnd: false })
    expect(barOf(timelineTask({ startAt: at('2026-12-13'), dueAt: at('2026-12-20') }), range)).toEqual({ start: 12, span: 2, clippedStart: false, clippedEnd: true })
    expect(barOf(timelineTask({ startAt: at('2026-11-01'), dueAt: at('2026-11-30') }), range)).toBeNull()
    expect(barOf(timelineTask({ startAt: at('2026-12-15'), dueAt: at('2026-12-20') }), range)).toBeNull()
  })

  it('mũi tên đi từ cuối việc tiền đề tới đầu việc chờ, vòng qua khe giữa hai hàng khi việc chờ bắt đầu sớm hơn', () => {
    const before = { bar: { start: 0, span: 2, clippedStart: false, clippedEnd: false }, row: 0 }
    const after = { bar: { start: 4, span: 2, clippedStart: false, clippedEnd: false }, row: 1 }
    expect(arrowPath(before, after, geometry)).toBe('M 78 24 H 94 V 72 H 162')
    const overlapping = { bar: { start: 1, span: 2, clippedStart: false, clippedEnd: false }, row: 2 }
    expect(arrowPath(before, overlapping, geometry)).toBe('M 78 24 H 86 V 48 H 34 V 120 H 42')
  })

  it('chỉ nối mũi tên giữa các việc đang hiện', () => {
    const poster = timelineTask({ id: 't-poster' })
    const invite = timelineTask({ id: 't-invite', prerequisiteIds: ['t-poster', 't-khac'], startAt: at('2026-12-10'), dueAt: at('2026-12-12') })
    const rows = [poster, invite].map((task) => ({ task, bar: barOf(task, range) ?? { start: 0, span: 1, clippedStart: false, clippedEnd: false } }))
    expect(timelineArrows(rows, geometry).map((arrow) => arrow.id)).toEqual(['t-poster->t-invite'])
    expect(timelineArrows(rows.slice(1), geometry)).toEqual([])
  })
})

describe('bộ lọc và nhãn của timeline (FR-TASK-10)', () => {
  const tasks = [
    timelineTask({ id: 'a', status: 'ASSIGNED' }),
    timelineTask({ id: 'b', status: 'DONE' }),
    timelineTask({ id: 'c', status: 'IN_PROGRESS', overdue: true, owner: { id: 'u-vy', fullName: 'Vy' } }),
    timelineTask({ id: 'd', status: 'CANCELLED' }),
  ]
  const ids = (filters: Partial<typeof DEFAULT_TIMELINE_FILTERS>) => filterTimeline(tasks, { ...DEFAULT_TIMELINE_FILTERS, ...filters }).map((task) => task.id)

  it('mặc định chỉ hiện việc còn làm; lọc được theo trạng thái, người chính, quá hạn', () => {
    expect(ids({})).toEqual(['a', 'c'])
    expect(ids({ status: 'ALL' })).toEqual(['a', 'b', 'c', 'd'])
    expect(ids({ status: 'DONE' })).toEqual(['b'])
    expect(ids({ status: 'ALL', ownerId: 'u-vy' })).toEqual(['c'])
    expect(ids({ overdueOnly: true })).toEqual(['c'])
  })

  it('nhãn của thanh đọc đủ tên, trạng thái, quá hạn, thời gian và người chính', () => {
    expect(timelineBarLabel(timelineTask({ overdue: true }))).toBe(
      'Thiết kế poster: Đang làm, quá hạn, bắt đầu 09:00 07/12/2026, hạn 17:00 09/12/2026, người chính Lê Thu Hà',
    )
  })
})
