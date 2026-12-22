import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useMemo } from 'react'
import { useNavigate } from 'react-router'
import { useQueryUpdater, useUrlKeyword } from '@/shared/hooks/useQueryState'
import { useReturnState } from '@/shared/hooks/useReturnNavigation'
import { readEnum, readList, readOptionalEnum, readPage, readText, writeList, writePage, writeText } from '@/shared/lib/queryParams'
import { taskRepository } from '../model/taskRepository'
import type { DueFilter, TaskPriority, TaskQuery, TaskStatus, TaskSummary } from '../model/taskTypes'
import { ALL_STATUSES, BOARD_STATUSES, groupByStatus } from './taskDisplay'
import { taskPath } from './taskPaths'
import { taskQueryKeys } from './taskQueryKeys'
import { useTaskTransition } from './useTaskTransition'

export type TaskSource = { kind: 'mine' } | { kind: 'club'; clubId: string }
export type TaskView = 'board' | 'list'

/** Kanban tải tối đa số thẻ này; xem hết bằng dạng danh sách có phân trang (FR-RPT-01). */
export const BOARD_LIMIT = 100
export const LIST_PAGE_SIZE = 20

const LAYOUTS: TaskView[] = ['board', 'list']
const PRIORITIES: TaskPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT']
const DUE_FILTERS: DueFilter[] = ['OVERDUE', 'THIS_WEEK', 'LATER']

export function useTaskWorkspaceViewModel(source: TaskSource) {
  const [searchParams, update] = useQueryUpdater()
  const navigate = useNavigate()
  const returnState = useReturnState()
  const view = readEnum(searchParams, 'layout', LAYOUTS, 'board')
  const statuses = readList(searchParams, 'status', ALL_STATUSES, BOARD_STATUSES)
  const boardColumn = readEnum(searchParams, 'column', ALL_STATUSES, 'IN_PROGRESS')
  const priority = readOptionalEnum(searchParams, 'priority', PRIORITIES)
  const due = readOptionalEnum(searchParams, 'due', DUE_FILTERS)
  const clubId = source.kind === 'mine' ? readText(searchParams, 'club') : ''
  const eventId = readText(searchParams, 'event')
  const departmentId = source.kind === 'club' ? readText(searchParams, 'department') : ''
  const assigneeId = source.kind === 'club' ? readText(searchParams, 'assignee') : ''
  const page = readPage(searchParams, 'page')
  const search = useUrlKeyword(searchParams, update, 'q', (next) => writePage(next, 'page', 0))

  const query: TaskQuery = {
    status: statuses,
    priority: priority ? [priority] : undefined,
    due: due || undefined,
    clubId: source.kind === 'mine' ? clubId || undefined : undefined,
    eventId: eventId || undefined,
    departmentId: departmentId || undefined,
    assigneeId: assigneeId || undefined,
    q: search.committed || undefined,
    page: view === 'board' ? 0 : page,
    size: view === 'board' ? BOARD_LIMIT : LIST_PAGE_SIZE,
    sort: 'dueAt,asc',
  }

  const tasks = useQuery({
    queryKey: source.kind === 'mine' ? taskQueryKeys.mine(query) : taskQueryKeys.club(source.clubId, query),
    queryFn: () => (source.kind === 'mine' ? taskRepository.listMine(query) : taskRepository.listInClub(source.clubId, query)),
    placeholderData: keepPreviousData,
    enabled: statuses.length > 0,
  })

  const facets = useQuery({
    queryKey: taskQueryKeys.facets,
    queryFn: taskRepository.myFacets,
    enabled: source.kind === 'mine',
  })

  const clubFacets = useQuery({
    queryKey: taskQueryKeys.clubFacets(source.kind === 'club' ? source.clubId : ''),
    queryFn: () => taskRepository.clubFacets(source.kind === 'club' ? source.clubId : ''),
    enabled: source.kind === 'club',
  })

  const content = useMemo(() => tasks.data?.content ?? [], [tasks.data])
  const columns = useMemo(() => groupByStatus(content), [content])
  const transition = useTaskTransition()

  const setFilter = (name: string, value: string) =>
    update((next) => {
      writeText(next, name, value)
      writePage(next, 'page', 0)
    })

  return {
    source,
    view,
    setView: (value: TaskView) => update((next) => writeText(next, 'layout', value, 'board')),
    boardColumn,
    setBoardColumn: (status: TaskStatus) => update((next) => writeText(next, 'column', status, 'IN_PROGRESS')),
    filters: {
      keyword: search.keyword,
      setKeyword: search.setKeyword,
      statuses,
      toggleStatus: (status: TaskStatus) =>
        update((next) => {
          writeList(next, 'status', statuses.includes(status) ? statuses.filter((item) => item !== status) : [...statuses, status], BOARD_STATUSES)
          writePage(next, 'page', 0)
        }),
      priority,
      setPriority: (value: TaskPriority | '') => setFilter('priority', value),
      due,
      setDue: (value: DueFilter | '') => setFilter('due', value),
      clubId,
      setClubId: (value: string) => setFilter('club', value),
      eventId,
      setEventId: (value: string) => setFilter('event', value),
      departmentId,
      setDepartmentId: (value: string) => setFilter('department', value),
      assigneeId,
      setAssigneeId: (value: string) => setFilter('assignee', value),
      clubOptions: facets.data?.clubs ?? [],
      eventOptions: (source.kind === 'mine' ? facets.data?.events : clubFacets.data?.events) ?? [],
      departmentOptions: clubFacets.data?.departments ?? [],
      peopleOptions: clubFacets.data?.people ?? [],
      activeCount: [priority, due, clubId, eventId, departmentId, assigneeId].filter(Boolean).length,
      clear: () =>
        update((next) => {
          for (const name of ['priority', 'due', 'club', 'event', 'department', 'assignee', 'status', 'page']) next.delete(name)
        }),
    },
    tasks: content,
    columns,
    visibleStatuses: statuses,
    loading: tasks.isPending && statuses.length > 0,
    refreshing: tasks.isFetching && !tasks.isPending,
    error: tasks.error,
    refetch: () => void tasks.refetch(),
    page: tasks.data?.page ?? 0,
    totalPages: tasks.data?.totalPages ?? 0,
    totalElements: tasks.data?.totalElements ?? 0,
    pageSize: LIST_PAGE_SIZE,
    setPage: (value: number) => update((next) => writePage(next, 'page', value)),
    truncated: view === 'board' && (tasks.data?.totalElements ?? 0) > BOARD_LIMIT,
    transition,
    openTask: (task: Pick<TaskSummary, 'id' | 'clubId'>) => void navigate(taskPath(task.clubId, task.id), { state: returnState }),
  }
}

export type TaskWorkspaceViewModel = ReturnType<typeof useTaskWorkspaceViewModel>
