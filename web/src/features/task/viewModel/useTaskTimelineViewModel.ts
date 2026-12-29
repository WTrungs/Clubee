import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { useNavigate } from 'react-router'
import { useFileDownload } from '@/shared/hooks/useFileDownload'
import { useQueryUpdater } from '@/shared/hooks/useQueryState'
import { useReturnState } from '@/shared/hooks/useReturnNavigation'
import { readEnum, readFlag, readText, writeFlag, writeText } from '@/shared/lib/queryParams'
import { formatDate, parseVnDate, toVnDateKey } from '@/shared/format/formatDate'
import { taskRepository } from '../model/taskRepository'
import type { TimelineQuery, TimelineTask, WorkloadScope } from '../model/taskTypes'
import { ALL_STATUSES } from './taskDisplay'
import { taskPath } from './taskPaths'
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
  type TimelineStatusFilter,
} from './timelineLayout'
import { workloadScopeKey } from './useWorkloadViewModel'

const todayKey = () => toVnDateKey(new Date())
const TIMELINE_PERIODS: TimelinePeriod[] = ['TWO_WEEKS', 'MONTH', 'CUSTOM']
const TIMELINE_STATUSES: TimelineStatusFilter[] = ['OPEN', 'ALL', ...ALL_STATUSES]
const DATE_KEY = /^\d{4}-\d{2}-\d{2}$/

function readRange(from: string, to: string, period: TimelinePeriod): DayRange {
  if (DATE_KEY.test(from) && DATE_KEY.test(to) && !Number.isNaN(Date.parse(from)) && !Number.isNaN(Date.parse(to)) && from <= to && daysBetween(from, to) + 1 <= MAX_TIMELINE_DAYS) {
    return { from, to }
  }
  return periodRange(period === 'CUSTOM' ? 'TWO_WEEKS' : period, todayKey())
}

export function useTaskTimelineViewModel(clubId: string, active: boolean) {
  const [searchParams, update] = useQueryUpdater()
  const scopeKey = readText(searchParams, 'tlScope') || null
  const period = readEnum(searchParams, 'tlPeriod', TIMELINE_PERIODS, 'TWO_WEEKS')
  const rawFrom = searchParams.get('tlFrom') ?? ''
  const rawTo = searchParams.get('tlTo') ?? ''
  const range = useMemo(() => readRange(rawFrom, rawTo, period), [rawFrom, rawTo, period])
  const filterStatus = readEnum(searchParams, 'tlStatus', TIMELINE_STATUSES, DEFAULT_TIMELINE_FILTERS.status)
  const filterOwner = readText(searchParams, 'tlOwner')
  const filterOverdue = readFlag(searchParams, 'tlOverdue')
  const filters = useMemo<TimelineFilters>(() => ({ status: filterStatus, ownerId: filterOwner, overdueOnly: filterOverdue }), [filterStatus, filterOwner, filterOverdue])
  const [ownerName, setOwnerName] = useState('')
  const [custom, setCustom] = useState(() => (period === 'CUSTOM' ? { from: formatDate(range.from), to: formatDate(range.to) } : { from: '', to: '' }))
  const [customError, setCustomError] = useState<string | null>(null)
  const navigate = useNavigate()
  const returnState = useReturnState()
  const file = useFileDownload('timeline-cong-viec.xlsx')
  const setRange = (next: DayRange, nextPeriod: TimelinePeriod = period) =>
    update((params) => {
      writeText(params, 'tlPeriod', nextPeriod, 'TWO_WEEKS')
      params.set('tlFrom', next.from)
      params.set('tlTo', next.to)
    })
  const setScopeKey = (value: string) => update((params) => writeText(params, 'tlScope', value))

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
    setCustomError(null)
    if (next === 'CUSTOM') {
      setCustom({ from: formatDate(range.from), to: formatDate(range.to) })
      setRange(range, 'CUSTOM')
    } else setRange(periodRange(next, range.from <= todayKey() && todayKey() <= range.to ? todayKey() : range.from), next)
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
      update((params) => {
        if (changes.status !== undefined) writeText(params, 'tlStatus', changes.status, DEFAULT_TIMELINE_FILTERS.status)
        if (changes.ownerId !== undefined) writeText(params, 'tlOwner', changes.ownerId)
        if (changes.overdueOnly !== undefined) writeFlag(params, 'tlOverdue', changes.overdueOnly)
      })
    },
    clearFilters: () => {
      setOwnerName('')
      update((params) => {
        for (const name of ['tlStatus', 'tlOwner', 'tlOverdue']) params.delete(name)
      })
    },
    owners,
    rows,
    total: data?.tasks.length ?? 0,
    loading: timeline.isPending,
    stale: timeline.isPlaceholderData,
    error: timeline.error,
    retry: () => void timeline.refetch(),
    openTask: (task: Pick<TimelineTask, 'id' | 'clubId'>) => void navigate(taskPath(task.clubId, task.id), { state: returnState }),
    exportExcel: () =>
      file.download(() => taskRepository.exportTimeline(clubId, { ...query, status: filters.status, ownerId: filters.ownerId, overdue: filters.overdueOnly })),
    exporting: file.pending,
    imageFileName: `timeline-cong-viec-${range.from}-${range.to}.png`,
  }
}

export type TaskTimelineViewModel = ReturnType<typeof useTaskTimelineViewModel>
