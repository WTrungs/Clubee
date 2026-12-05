import { MAX_PREREQUISITES, type TaskLink } from '@/features/task/model/taskTypes'
import { db } from './db'
import { can } from './mockAccess'
import { personRef } from './mockMembers'
import { canViewTask, isTaskOverdue, OPEN_TASK_STATUSES, resolveScope } from './mockScopes'
import type { DbTask } from './seed/taskSeed'

export const canSeeTask = (task: DbTask, userId: string) => can(userId, task.clubId, 'TASK-05') || canViewTask(task, userId)

export function reachesTask(tasks: DbTask[], fromIds: string[], targetId: string): boolean {
  const byId = new Map(tasks.map((task) => [task.id, task]))
  const seen = new Set<string>()
  const stack = [...fromIds]
  while (stack.length > 0) {
    const id = stack.pop() as string
    if (id === targetId) return true
    if (seen.has(id)) continue
    seen.add(id)
    stack.push(...(byId.get(id)?.prerequisiteIds ?? []))
  }
  return false
}

export interface PrerequisiteCheck {
  taskId: string | null
  clubId: string
  prerequisiteIds: string[]
  viewerId: string
  keptIds?: string[]
}

export function prerequisiteError(tasks: DbTask[], check: PrerequisiteCheck): string | null {
  const ids = check.prerequisiteIds
  if (new Set(ids).size !== ids.length) return 'Mỗi việc tiền đề chỉ chọn một lần.'
  if (ids.length > MAX_PREREQUISITES) return `Chọn tối đa ${MAX_PREREQUISITES} việc tiền đề.`
  if (check.taskId !== null && ids.includes(check.taskId)) return 'Việc không thể là việc tiền đề của chính nó.'
  const kept = check.keptIds ?? []
  const added = ids.filter((id) => !kept.includes(id)).map((id) => tasks.find((task) => task.id === id))
  if (added.some((task) => !task || task.clubId !== check.clubId || !canSeeTask(task, check.viewerId))) {
    return 'Việc tiền đề phải là việc của CLB này mà bạn xem được.'
  }
  if (added.some((task) => task?.status === 'CANCELLED')) return 'Việc đã hủy không làm việc tiền đề được.'
  if (check.taskId !== null && reachesTask(tasks, ids, check.taskId)) return 'Chọn việc này sẽ tạo vòng phụ thuộc: một việc tiền đề đang chờ chính việc này.'
  return null
}

export const openPrerequisiteCount = (task: DbTask, tasks: DbTask[] = db.tasks) =>
  task.prerequisiteIds.filter((id) => {
    const prerequisite = tasks.find((candidate) => candidate.id === id)
    return prerequisite !== undefined && OPEN_TASK_STATUSES.has(prerequisite.status)
  }).length

export function toTaskLink(task: DbTask, viewerId: string): TaskLink {
  const base = { id: task.id, clubId: task.clubId, title: task.title, status: task.status }
  if (!canSeeTask(task, viewerId)) return { ...base, canOpen: false, scopeName: null, owner: null, dueAt: null, overdue: false }
  return {
    ...base,
    canOpen: true,
    scopeName: resolveScope(task.scopeType, task.scopeId).name,
    owner: personRef(task.ownerId),
    dueAt: task.dueAt,
    overdue: isTaskOverdue(task),
  }
}

export const prerequisitesOf = (task: DbTask) => task.prerequisiteIds.flatMap((id) => db.tasks.filter((candidate) => candidate.id === id))

export const dependentsOf = (task: DbTask) => db.tasks.filter((candidate) => candidate.prerequisiteIds.includes(task.id))

export const taskTitles = (ids: string[]) => ids.map((id) => db.tasks.find((task) => task.id === id)?.title ?? 'Việc không còn tồn tại')
