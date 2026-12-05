import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { taskRepository } from '../model/taskRepository'
import { MAX_PREREQUISITES, type TaskLink, type TaskQuery, type TaskStatus, type TaskSummary } from '../model/taskTypes'
import { taskQueryKeys } from './taskQueryKeys'

const CANDIDATE_STATUSES: TaskStatus[] = ['ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW', 'DONE']

export interface PrerequisiteOption {
  id: string
  title: string
  scopeName: string | null
  status: TaskStatus
  dueAt: string | null
  overdue: boolean
}

export function toPrerequisiteOption(task: TaskSummary | TaskLink): PrerequisiteOption {
  return {
    id: task.id,
    title: task.title,
    scopeName: 'scopeName' in task ? task.scopeName : task.scope.name,
    status: task.status,
    dueAt: task.dueAt,
    overdue: task.overdue,
  }
}

export function toggleOption(selected: PrerequisiteOption[], option: PrerequisiteOption): PrerequisiteOption[] {
  if (selected.some((item) => item.id === option.id)) return selected.filter((item) => item.id !== option.id)
  return selected.length >= MAX_PREREQUISITES ? selected : [...selected, option]
}

export const sameIds = (a: string[], b: string[]) => a.length === b.length && a.every((id) => b.includes(id))

export function usePrerequisitePicker(clubId: string, excludeTaskId: string | null, open: boolean) {
  const [keyword, setKeyword] = useState('')
  const q = useDebouncedValue(keyword.trim(), 300)
  const query: TaskQuery = { q: q || undefined, status: CANDIDATE_STATUSES, size: 20 }
  const candidates = useQuery({
    queryKey: taskQueryKeys.club(clubId, query),
    queryFn: () => taskRepository.listInClub(clubId, query),
    enabled: open && clubId !== '',
    placeholderData: keepPreviousData,
  })
  return {
    keyword,
    setKeyword,
    candidates: (candidates.data?.content ?? []).filter((task) => task.id !== excludeTaskId).map(toPrerequisiteOption),
    loading: candidates.isPending,
    error: candidates.error,
    retry: () => void candidates.refetch(),
  }
}
