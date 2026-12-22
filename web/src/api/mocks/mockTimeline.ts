import type { TaskTimeline, WorkloadScope } from '@/features/task/model/taskTypes'
import { toVnDateKey } from '@/shared/format/formatDate'
import { db } from './db'
import { allowedActionsFor } from './handlers/taskHandlers'
import { personRef } from './mockMembers'
import { isTaskOverdue, lockedEventStatusOf, resolveScope } from './mockScopes'
import { canSeeTask } from './mockTaskPrerequisites'
import { inWorkloadScope, workloadScopesOf } from './mockWorkload'

export const MAX_TIMELINE_DAYS = 92
export const RANGE_ERROR = `Chọn khoảng ngày hợp lệ (yyyy-mm-dd), ngày bắt đầu không sau ngày kết thúc, dài tối đa ${MAX_TIMELINE_DAYS} ngày.`

const DAY_MS = 24 * 60 * 60 * 1000
const DAY_KEY = /^\d{4}-\d{2}-\d{2}$/

export const timelineScopesOf = (userId: string, clubId: string) => workloadScopesOf(userId, clubId, 'TASK-07')

export function timelineRange(from: string | null, to: string | null): { from: string; to: string } | null {
  if (!from || !to || !DAY_KEY.test(from) || !DAY_KEY.test(to)) return null
  const start = Date.parse(`${from}T00:00:00Z`)
  const end = Date.parse(`${to}T00:00:00Z`)
  if (Number.isNaN(start) || Number.isNaN(end) || new Date(start).toISOString().slice(0, 10) !== from || new Date(end).toISOString().slice(0, 10) !== to) return null
  const days = (end - start) / DAY_MS + 1
  return days >= 1 && days <= MAX_TIMELINE_DAYS ? { from, to } : null
}

export function timelineOf(clubId: string, scopes: WorkloadScope[], scope: WorkloadScope, range: { from: string; to: string }, viewerId: string): TaskTimeline {
  const tasks = db.tasks
    .filter((task) => inWorkloadScope(task, clubId, scope) && lockedEventStatusOf(task) === null && canSeeTask(task, viewerId))
    .filter((task) => toVnDateKey(task.startAt) <= range.to && toVnDateKey(task.dueAt) >= range.from)
    .toSorted((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt) || Date.parse(a.dueAt) - Date.parse(b.dueAt))
  const shown = new Set(tasks.map((task) => task.id))
  return {
    scopes,
    scope,
    from: range.from,
    to: range.to,
    tasks: tasks.map((task) => ({
      id: task.id,
      clubId: task.clubId,
      title: task.title,
      scopeName: resolveScope(task.scopeType, task.scopeId).name,
      status: task.status,
      owner: personRef(task.ownerId),
      startAt: task.startAt,
      dueAt: task.dueAt,
      overdue: isTaskOverdue(task),
      prerequisiteIds: task.prerequisiteIds.filter((id) => shown.has(id)),
      version: task.version,
      allowedActions: allowedActionsFor(task, viewerId),
    })),
  }
}
