import { formatDateTime, toVnDateKey } from '@/shared/format/formatDate'
import type { TaskStatus, TimelineTask } from '../model/taskTypes'
import { taskStatusDisplay } from './taskDisplay'

const DAY_MS = 24 * 60 * 60 * 1000

export const MAX_TIMELINE_DAYS = 92

export type TimelinePeriod = 'TWO_WEEKS' | 'MONTH' | 'CUSTOM'

export interface DayRange {
  from: string
  to: string
}

const keyToUtc = (key: string) => Date.parse(`${key}T00:00:00Z`)
const utcToKey = (time: number) => new Date(time).toISOString().slice(0, 10)

export const addDaysToKey = (key: string, days: number) => utcToKey(keyToUtc(key) + days * DAY_MS)

export const daysBetween = (fromKey: string, toKey: string) => Math.round((keyToUtc(toKey) - keyToUtc(fromKey)) / DAY_MS)

export function rangeDays(range: DayRange): string[] {
  const count = daysBetween(range.from, range.to) + 1
  return Array.from({ length: Math.max(count, 0) }, (_, index) => addDaysToKey(range.from, index))
}

export function periodRange(period: Exclude<TimelinePeriod, 'CUSTOM'>, anchorKey: string): DayRange {
  if (period === 'TWO_WEEKS') {
    const weekday = new Date(keyToUtc(anchorKey)).getUTCDay()
    const from = addDaysToKey(anchorKey, -((weekday + 6) % 7))
    return { from, to: addDaysToKey(from, 13) }
  }
  const [year, month] = anchorKey.split('-').map(Number) as [number, number]
  return { from: utcToKey(Date.UTC(year, month - 1, 1)), to: utcToKey(Date.UTC(year, month, 0)) }
}

export function shiftRange(range: DayRange, period: TimelinePeriod, direction: 1 | -1): DayRange {
  if (period === 'MONTH') {
    const [year, month] = range.from.split('-').map(Number) as [number, number]
    return periodRange('MONTH', utcToKey(Date.UTC(year, month - 1 + direction, 1)))
  }
  const length = daysBetween(range.from, range.to) + 1
  return { from: addDaysToKey(range.from, direction * length), to: addDaysToKey(range.to, direction * length) }
}

export interface TimelineBar {
  start: number
  span: number
  clippedStart: boolean
  clippedEnd: boolean
}

export function barOf(task: Pick<TimelineTask, 'startAt' | 'dueAt'>, range: DayRange): TimelineBar | null {
  const count = daysBetween(range.from, range.to) + 1
  const first = daysBetween(range.from, toVnDateKey(task.startAt))
  const last = daysBetween(range.from, toVnDateKey(task.dueAt))
  if (Number.isNaN(first) || Number.isNaN(last) || last < 0 || first >= count) return null
  const start = Math.max(first, 0)
  const end = Math.min(Math.max(last, start), count - 1)
  return { start, span: end - start + 1, clippedStart: first < 0, clippedEnd: last >= count }
}

export function todayIndex(range: DayRange, todayKey: string): number | null {
  const index = daysBetween(range.from, todayKey)
  return index >= 0 && index <= daysBetween(range.from, range.to) ? index : null
}

export interface TimelineGeometry {
  colWidth: number
  rowHeight: number
}

export function arrowPath(from: { bar: TimelineBar; row: number }, to: { bar: TimelineBar; row: number }, geometry: TimelineGeometry): string {
  const x1 = (from.bar.start + from.bar.span) * geometry.colWidth - 2
  const y1 = from.row * geometry.rowHeight + geometry.rowHeight / 2
  const x2 = to.bar.start * geometry.colWidth + 2
  const y2 = to.row * geometry.rowHeight + geometry.rowHeight / 2
  const bend = Math.max(x1 + 8, Math.min(x2 - 8, x1 + 16))
  if (x2 - 8 >= x1 + 8) return `M ${x1} ${y1} H ${bend} V ${y2} H ${x2}`
  const between = from.row < to.row ? (from.row + 1) * geometry.rowHeight : from.row * geometry.rowHeight
  return `M ${x1} ${y1} H ${x1 + 8} V ${between} H ${Math.max(x2 - 8, 1)} V ${y2} H ${x2}`
}

export interface TimelineRow {
  task: TimelineTask
  bar: TimelineBar
}

export function timelineArrows(rows: TimelineRow[], geometry: TimelineGeometry): { id: string; d: string }[] {
  const rowOf = new Map(rows.map((row, index) => [row.task.id, index]))
  return rows.flatMap((row, index) =>
    row.task.prerequisiteIds.flatMap((prerequisiteId) => {
      const fromIndex = rowOf.get(prerequisiteId)
      const from = fromIndex === undefined ? undefined : rows[fromIndex]
      if (fromIndex === undefined || !from) return []
      return [{ id: `${prerequisiteId}->${row.task.id}`, d: arrowPath({ bar: from.bar, row: fromIndex }, { bar: row.bar, row: index }, geometry) }]
    }),
  )
}

export type TimelineStatusFilter = 'OPEN' | 'ALL' | TaskStatus

export interface TimelineFilters {
  status: TimelineStatusFilter
  ownerId: string
  overdueOnly: boolean
}

export const DEFAULT_TIMELINE_FILTERS: TimelineFilters = { status: 'OPEN', ownerId: '', overdueOnly: false }

const OPEN: TaskStatus[] = ['ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW']

export function filterTimeline(tasks: TimelineTask[], filters: TimelineFilters): TimelineTask[] {
  return tasks.filter((task) => {
    if (filters.status === 'OPEN' && !OPEN.includes(task.status)) return false
    if (filters.status !== 'OPEN' && filters.status !== 'ALL' && task.status !== filters.status) return false
    if (filters.ownerId && task.owner.id !== filters.ownerId) return false
    return !filters.overdueOnly || task.overdue
  })
}

export function timelineBarLabel(task: TimelineTask): string {
  const overdue = task.overdue ? ', quá hạn' : ''
  return `${task.title}: ${taskStatusDisplay[task.status].label}${overdue}, bắt đầu ${formatDateTime(task.startAt)}, hạn ${formatDateTime(task.dueAt)}, người chính ${task.owner.fullName}`
}
