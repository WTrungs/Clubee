import type { TimelineTask } from '../model/taskTypes'

const DAY_MS = 24 * 60 * 60 * 1000

export type DragEdge = 'start' | 'end'

export interface ScheduleDraft {
  startAt: string
  dueAt: string
}

export const daysFromPixels = (dx: number, colWidth: number) => (colWidth > 0 ? Math.round(dx / colWidth) : 0) || 0

export const shiftByDays = (iso: string, days: number) => new Date(Date.parse(iso) + days * DAY_MS).toISOString()

export function clampDragDays(task: Pick<TimelineTask, 'startAt' | 'dueAt'>, edge: DragEdge, days: number, now: number): number {
  if (days === 0) return 0
  const start = Date.parse(task.startAt)
  const due = Date.parse(task.dueAt)
  if (edge === 'start') {
    const max = Math.floor((due - start) / DAY_MS)
    return Math.min(days, max)
  }
  const floorTo = (limit: number, strict: boolean) => {
    const raw = (limit - due) / DAY_MS
    const whole = Math.ceil(raw)
    return strict && whole === raw ? whole + 1 : whole
  }
  const min = Math.max(floorTo(start, false), floorTo(now, true))
  return Math.max(days, min)
}

export function dragDraft(task: Pick<TimelineTask, 'startAt' | 'dueAt'>, edge: DragEdge, days: number, now: number): ScheduleDraft {
  const clamped = clampDragDays(task, edge, days, now)
  return edge === 'start' ? { startAt: shiftByDays(task.startAt, clamped), dueAt: task.dueAt } : { startAt: task.startAt, dueAt: shiftByDays(task.dueAt, clamped) }
}

export function scheduleChanges(task: Pick<TimelineTask, 'startAt' | 'dueAt'>, draft: ScheduleDraft): Partial<ScheduleDraft> | null {
  const changes: Partial<ScheduleDraft> = {}
  if (Date.parse(draft.startAt) !== Date.parse(task.startAt)) changes.startAt = draft.startAt
  if (Date.parse(draft.dueAt) !== Date.parse(task.dueAt)) changes.dueAt = draft.dueAt
  return Object.keys(changes).length > 0 ? changes : null
}
