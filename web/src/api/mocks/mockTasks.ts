import type { TaskChange, TaskChangeField } from '@/features/task/model/taskTypes'
import { newId } from './mockHttp'
import { personRef } from './mockMembers'
import { taskTitles } from './mockTaskPrerequisites'
import { nowIso } from './mockTime'
import type { DbTask, DbTaskChange } from './seed/taskSeed'

const namesOf = (userIds: string[]) => userIds.map((userId) => personRef(userId).fullName)

function snapshot(field: TaskChangeField, ids: string[]): string[] {
  if (field === 'DUE_AT' || field === 'START_AT') return ids
  if (field === 'PREREQUISITES') return taskTitles(ids)
  return namesOf(ids)
}

/** Ghi một lần đổi người, đổi thời gian hoặc đổi việc tiền đề; người ghi và tên việc dạng chụp lúc đổi (BR-DATA-02). */
export function recordTaskChange(task: DbTask, input: { actorId: string; field: TaskChangeField; from: string[]; to: string[]; reason: string }): void {
  task.changes.push({
    id: newId('tc'),
    at: nowIso(),
    actorId: input.actorId,
    actorName: personRef(input.actorId).fullName,
    field: input.field,
    from: snapshot(input.field, input.from),
    to: snapshot(input.field, input.to),
    reason: input.reason,
  })
}

export function toTaskChange(change: DbTaskChange): TaskChange {
  const base = { id: change.id, at: change.at, actor: { id: change.actorId, fullName: change.actorName }, reason: change.reason }
  if (change.field === 'DUE_AT') return { ...base, field: 'DUE_AT', fromDueAt: change.from[0] ?? '', toDueAt: change.to[0] ?? '' }
  if (change.field === 'START_AT') return { ...base, field: 'START_AT', fromStartAt: change.from[0] ?? '', toStartAt: change.to[0] ?? '' }
  if (change.field === 'PREREQUISITES') return { ...base, field: 'PREREQUISITES', fromTasks: change.from, toTasks: change.to }
  return { ...base, field: change.field, fromPeople: change.from, toPeople: change.to }
}
