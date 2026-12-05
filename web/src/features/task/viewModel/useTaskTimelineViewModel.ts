import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { formatDate, parseVnDate, toVnDateKey } from '@/shared/format/formatDate'
import { taskRepository } from '../model/taskRepository'
import type { TimelineQuery, TimelineTask, WorkloadScope } from '../model/taskTypes'
import { taskQueryKeys } from './taskQueryKeys'
import {
  addDaysToKey,
  barOf,
  daysBetween,
  DEFAULT_TIMELINE_FILTERS,
  filterTimeline,
  MAX_TIMELINE_DAYS,
  periodRange,
  rangeDays,
  shiftRange,
  todayIndex,
  type DayRange,
  type TimelineFilters,
  type TimelinePeriod,
  type TimelineRow,
} from './timelineLayout'
import { workloadScopeKey } from './useWorkloadViewModel'

const todayKey = () => toVnDateKey(new Date())

export function useTaskTimelineViewModel(clubId: string, active: boolean) {
  const [scopeKey, setScopeKey] = useState<string | null>(null)
  const [period, setPeriodState] = useState<TimelinePeriod>('TWO_WEEKS')
  const [range, setRange] = useState<DayRange>(() => periodRange('TWO_WEEKS', todayKey()))
  const [filters, setFilters] = useState<TimelineFilters>(DEFAULT_TIMELINE_FILTERS)
  const [ownerName, setOwnerName] = useState('')
  const [custom, setCustom] = useState({ from: '', to: '' })
  const [customError, setCustomError] = useState<string | null>(null)
  const [selected, setSelected] = useState<{ clubId: string; taskId: string } | null>(null)

  const [scopeType, scopeId] = scopeKey ? (scopeKey === 'CLUB' ? ['CLUB', null] : scopeKey.split(':')) : [undefined, undefined]
  const query: TimelineQuery = { scopeType: scopeType as TimelineQuery['scopeType'], scopeId, from: range.from, to: range.to }
  const timeline = useQuery({
    queryKey: taskQueryKeys.timeline(clubId, query),
    queryFn: () => taskRepository.timeline(clubId, query),
    enabled: active,
    placeholderData: keepPreviousData,
  })
  const data = timeline.data
  const [knownScopes, setKnownScopes] = useState<WorkloadScope[]>([])
  if (data && data.scopes !== knownScopes) setKnownScopes(data.scopes)
  const currentKey = scopeKey ?? (data ? workloadScopeKey(data.scope) : '')
  const days = rangeDays(range)
  const rows = useMemo<TimelineRow[]>(
    () =>
      filterTimeline(data?.tasks ?? [], filters).flatMap((task) => {
        const bar = barOf(task, range)
        return bar ? [{ task, bar }] : []
      }),
    [data, filters, range],
  )
  const owners = useMemo(() => {
    const seen = new Map<string, string>()
    for (const task of data?.tasks ?? []) seen.set(task.owner.id, task.owner.fullName)
    if (filters.ownerId && !seen.has(filters.ownerId)) seen.set(filters.ownerId, ownerName)
    return [...seen].map(([id, fullName]) => ({ id, fullName })).toSorted((a, b) => a.fullName.localeCompare(b.fullName, 'vi'))
  }, [data, filters.ownerId, ownerName])

  const applyPeriod = (next: TimelinePeriod) => {
    setPeriodState(next)
    setCustomError(null)
    if (next === 'CUSTOM') setCustom({ from: formatDate(range.from), to: formatDate(range.to) })
    else setRange(periodRange(next, range.from <= todayKey() && todayKey() <= range.to ? todayKey() : range.from))
  }

  return {
    scopes: knownScopes,
    scopeKey: currentKey,
    scopeName: data?.scope.name ?? knownScopes.find((scope) => workloadScopeKey(scope) === currentKey)?.name ?? '',
    setScopeKey,
    period,
    setPeriod: applyPeriod,
    range,
    days,
    todayIndex: todayIndex(range, todayKey()),
    previous: () => setRange(shiftRange(range, period, -1)),
    next: () => setRange(shiftRange(range, period, 1)),
    goToday: () =>
      setRange(period === 'CUSTOM' ? { from: todayKey(), to: addDaysToKey(todayKey(), daysBetween(range.from, range.to)) } : periodRange(period, todayKey())),
    custom,
    setCustom,
    customError,
    applyCustom: () => {
      const from = parseVnDate(custom.from)
      const to = parseVnDate(custom.to)
      if (!from || !to) return setCustomError('Nhập ngày dạng dd/mm/yyyy.')
      if (from > to) return setCustomError('Ngày bắt đầu không được sau ngày kết thúc.')
      if (daysBetween(from, to) + 1 > MAX_TIMELINE_DAYS) return setCustomError(`Chọn khoảng tối đa ${MAX_TIMELINE_DAYS} ngày.`)
      setCustomError(null)
      setRange({ from, to })
    },
    filters,
    setFilters: (changes: Partial<TimelineFilters>) => {
      if (changes.ownerId !== undefined) setOwnerName(owners.find((person) => person.id === changes.ownerId)?.fullName ?? '')
      setFilters((current) => ({ ...current, ...changes }))
    },
    clearFilters: () => {
      setOwnerName('')
      setFilters(DEFAULT_TIMELINE_FILTERS)
    },
    owners,
    rows,
    total: data?.tasks.length ?? 0,
    loading: timeline.isPending,
    stale: timeline.isPlaceholderData,
    error: timeline.error,
    retry: () => void timeline.refetch(),
    selected,
    openTask: (task: Pick<TimelineTask, 'id' | 'clubId'>) => setSelected({ clubId: task.clubId, taskId: task.id }),
    closeTask: () => setSelected(null),
  }
}

export type TaskTimelineViewModel = ReturnType<typeof useTaskTimelineViewModel>
