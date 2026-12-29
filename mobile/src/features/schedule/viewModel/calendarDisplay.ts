import { toVnDateKey } from '@/shared/format/formatDate'
import type { CalendarItem } from '../model/scheduleTypes'
const DAY = 86400000
export function shiftMonth(month: string, by: number): string {
  const [year, m] = month.split('-').map(Number)
  const d = new Date(Date.UTC(year!, m! - 1 + by, 1))
  return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, '0')}`
}
export function monthDays(month: string): string[] {
  const first = Date.parse(`${month}-01T00:00:00Z`)
  const end = Date.parse(`${shiftMonth(month, 1)}-01T00:00:00Z`) - DAY
  const lead = (new Date(first).getUTCDay() + 6) % 7
  const trail = 6 - ((new Date(end).getUTCDay() + 6) % 7)
  return Array.from({ length: (end - first) / DAY + 1 + lead + trail }, (_, i) => new Date(first + (i - lead) * DAY).toISOString().slice(0, 10))
}
export function occursOn(item: Pick<CalendarItem, 'startAt' | 'endAt'>, day: string): boolean {
  return day >= toVnDateKey(item.startAt) && day <= toVnDateKey(new Date(Math.max(Date.parse(item.startAt), Date.parse(item.endAt) - 1)))
}
