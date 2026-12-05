import { AlarmClock, CalendarRange, ChevronLeft, ChevronRight } from 'lucide-react'
import { useEffect, useId, useRef } from 'react'
import { formatDate } from '@/shared/format/formatDate'
import { useElementWidth } from '@/shared/hooks/useElementWidth'
import { cn } from '@/shared/lib/cn'
import { Button } from '@/shared/ui/Button'
import { FilterBar, FilterSelect, type ActiveFilter } from '@/shared/ui/FilterMenu'
import { FilterChip } from '@/shared/ui/ListControls'
import { Input } from '@/shared/ui/Input'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { toneVariants } from '@/shared/ui/tone'
import type { TaskStatus } from '../model/taskTypes'
import { taskStatusDisplay } from '../viewModel/taskDisplay'
import { DEFAULT_TIMELINE_FILTERS, timelineArrows, timelineBarLabel, type TimelinePeriod, type TimelineStatusFilter } from '../viewModel/timelineLayout'
import { useTaskTimelineViewModel, type TaskTimelineViewModel } from '../viewModel/useTaskTimelineViewModel'
import { useTaskTransition } from '../viewModel/useTaskTransition'
import { workloadScopeKey } from '../viewModel/useWorkloadViewModel'
import { TaskActionDialogs } from './TaskActionDialogs'
import { TaskDetailSheet } from './TaskDetailSheet'

const MIN_COL_WIDTH = 40
const ROW_HEIGHT = 48
const HEADER_HEIGHT = 44
const WEEKDAYS = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7']
const STATUSES: TaskStatus[] = ['ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW', 'DONE', 'CANCELLED']
const PERIODS: { value: TimelinePeriod; label: string }[] = [
  { value: 'TWO_WEEKS', label: '2 tuần' },
  { value: 'MONTH', label: 'Tháng' },
  { value: 'CUSTOM', label: 'Tự chọn' },
]
const STATUS_LABELS: Record<TimelineStatusFilter, string> = {
  OPEN: 'Còn làm',
  ALL: 'Tất cả',
  ...Object.fromEntries(STATUSES.map((status) => [status, taskStatusDisplay[status].label])),
} as Record<TimelineStatusFilter, string>

const weekday = (key: string) => new Date(`${key}T00:00:00Z`).getUTCDay()

function activeFilters(vm: TaskTimelineViewModel): ActiveFilter[] {
  const active: ActiveFilter[] = [{ key: 'scope', label: vm.scopeName }]
  if (vm.filters.status === DEFAULT_TIMELINE_FILTERS.status) active.push({ key: 'status', label: STATUS_LABELS[vm.filters.status] })
  else active.push({ key: 'status', label: STATUS_LABELS[vm.filters.status], onRemove: () => vm.setFilters({ status: DEFAULT_TIMELINE_FILTERS.status }) })
  const owner = vm.owners.find((person) => person.id === vm.filters.ownerId)
  if (owner) active.push({ key: 'owner', label: owner.fullName, onRemove: () => vm.setFilters({ ownerId: '' }) })
  if (vm.filters.overdueOnly) active.push({ key: 'overdue', label: 'Chỉ việc quá hạn', onRemove: () => vm.setFilters({ overdueOnly: false }) })
  return active
}

function Toolbar({ vm }: { vm: TaskTimelineViewModel }) {
  const customId = useId()
  return (
    <div className="space-y-3">
      <FilterBar active={activeFilters(vm)} onClear={vm.clearFilters}>
        {vm.scopes.length > 1 && (
          <FilterSelect label="Phạm vi" value={vm.scopeKey} onValueChange={vm.setScopeKey}>
            {vm.scopes.map((scope) => (
              <option key={workloadScopeKey(scope)} value={workloadScopeKey(scope)}>
                {scope.name}
              </option>
            ))}
          </FilterSelect>
        )}
        <FilterSelect label="Trạng thái" value={vm.filters.status} onValueChange={(value) => vm.setFilters({ status: value as TimelineStatusFilter })}>
          {(Object.keys(STATUS_LABELS) as TimelineStatusFilter[]).map((value) => (
            <option key={value} value={value}>
              {STATUS_LABELS[value]}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect label="Người chính" value={vm.filters.ownerId} onValueChange={(value) => vm.setFilters({ ownerId: value })}>
          <option value="">Tất cả</option>
          {vm.owners.map((person) => (
            <option key={person.id} value={person.id}>
              {person.fullName}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect label="Quá hạn" value={vm.filters.overdueOnly ? 'yes' : ''} onValueChange={(value) => vm.setFilters({ overdueOnly: value === 'yes' })}>
          <option value="">Tất cả</option>
          <option value="yes">Chỉ việc quá hạn</option>
        </FilterSelect>
      </FilterBar>

      <div className="flex flex-wrap items-center gap-2">
        <div role="group" aria-label="Khoảng thời gian" className="flex flex-wrap gap-2">
          {PERIODS.map((item) => (
            <FilterChip key={item.value} label={item.label} selected={vm.period === item.value} onToggle={() => vm.setPeriod(item.value)} />
          ))}
        </div>
        <div className="flex items-center gap-1">
          <Button variant="outline" size="iconSm" onClick={vm.previous} aria-label="Khoảng trước">
            <ChevronLeft aria-hidden />
          </Button>
          <Button variant="outline" size="sm" onClick={vm.goToday}>
            Hôm nay
          </Button>
          <Button variant="outline" size="iconSm" onClick={vm.next} aria-label="Khoảng sau">
            <ChevronRight aria-hidden />
          </Button>
        </div>
        <p className="text-sm font-semibold tabular-nums" aria-live="polite">
          {formatDate(vm.range.from)} – {formatDate(vm.range.to)}
        </p>
      </div>

      {vm.period === 'CUSTOM' && (
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(event) => {
            event.preventDefault()
            vm.applyCustom()
          }}
        >
          <div className="grid gap-1">
            <label htmlFor={`${customId}-from`} className="text-xs font-semibold">
              Từ ngày
            </label>
            <Input id={`${customId}-from`} aria-invalid={vm.customError ? true : undefined} aria-describedby={vm.customError ? `${customId}-error` : undefined} inputMode="numeric" placeholder="dd/mm/yyyy" maxLength={10} className="w-32" value={vm.custom.from} onChange={(event) => vm.setCustom({ ...vm.custom, from: event.target.value })} />
          </div>
          <div className="grid gap-1">
            <label htmlFor={`${customId}-to`} className="text-xs font-semibold">
              Đến ngày
            </label>
            <Input id={`${customId}-to`} aria-invalid={vm.customError ? true : undefined} aria-describedby={vm.customError ? `${customId}-error` : undefined} inputMode="numeric" placeholder="dd/mm/yyyy" maxLength={10} className="w-32" value={vm.custom.to} onChange={(event) => vm.setCustom({ ...vm.custom, to: event.target.value })} />
          </div>
          <Button type="submit" variant="outline">
            Xem
          </Button>
          {vm.customError && (
            <p id={`${customId}-error`} role="alert" className="basis-full text-xs font-medium text-destructive">
              {vm.customError}
            </p>
          )}
        </form>
      )}
    </div>
  )
}

function Legend() {
  return (
    <ul aria-label="Chú giải" className="flex flex-wrap gap-x-4 gap-y-1.5 text-xs text-muted-foreground">
      {STATUSES.map((status) => (
        <li key={status} className="flex items-center gap-1.5">
          <span aria-hidden className={cn('h-2.5 w-5 rounded-sm border border-current/30', toneVariants({ tone: taskStatusDisplay[status].tone }))} />
          {taskStatusDisplay[status].label}
        </li>
      ))}
      <li className="flex items-center gap-1.5">
        <AlarmClock aria-hidden className="size-3.5 text-status-danger" />
        Quá hạn
      </li>
      <li className="flex items-center gap-1.5">
        <svg aria-hidden width="20" height="8" className="text-muted-foreground">
          <path d="M 0 4 H 15" stroke="currentColor" strokeWidth="1.5" fill="none" />
          <path d="M 14 1 L 19 4 L 14 7 Z" fill="currentColor" />
        </svg>
        Việc tiền đề → việc chờ
      </li>
    </ul>
  )
}

function Chart({ vm }: { vm: TaskTimelineViewModel }) {
  const markerId = useId()
  const scrollRef = useRef<HTMLDivElement>(null)
  const nameRef = useRef<HTMLDivElement>(null)
  const available = useElementWidth(scrollRef) - useElementWidth(nameRef)
  const colWidth = Math.max(MIN_COL_WIDTH, Math.floor(available / Math.max(vm.days.length, 1)))
  const rowHeight = ROW_HEIGHT
  const width = vm.days.length * colWidth
  const height = vm.rows.length * rowHeight
  const arrows = timelineArrows(vm.rows, { colWidth, rowHeight })
  const todayIndex = vm.todayIndex
  useEffect(() => {
    if (scrollRef.current && todayIndex !== null) scrollRef.current.scrollLeft = Math.max(0, (todayIndex - 1) * colWidth)
  }, [todayIndex, colWidth])
  return (
    <section aria-label={`Timeline: ${vm.scopeName}`} className={cn('overflow-hidden rounded-2xl border bg-card shadow-sm transition-opacity', vm.stale && 'opacity-60')}>
      <div ref={scrollRef} className="overflow-x-auto">
        <div className="flex min-w-max">
          <div ref={nameRef} className="sticky left-0 z-20 w-36 shrink-0 border-r bg-card sm:w-56">
            <div className="flex items-end border-b px-3 pb-2 text-xs font-semibold text-muted-foreground" style={{ height: HEADER_HEIGHT }}>
              Việc
            </div>
            {vm.rows.map(({ task }) => (
              <div key={task.id} className="flex flex-col justify-center border-b px-3 last:border-b-0" style={{ height: rowHeight }}>
                <span className="truncate text-sm font-semibold" title={task.title}>
                  {task.title}
                </span>
                <span className="truncate text-xs text-muted-foreground">{task.owner.fullName}</span>
              </div>
            ))}
          </div>

          <div className="relative shrink-0" style={{ width }}>
            <div aria-hidden className="flex border-b" style={{ height: HEADER_HEIGHT }}>
              {vm.days.map((day, index) => (
                <div
                  key={day}
                  className={cn(
                    'flex shrink-0 flex-col items-center justify-end pb-1.5 text-2xs text-muted-foreground',
                    (weekday(day) === 0 || weekday(day) === 6) && 'bg-muted/50',
                    index === vm.todayIndex && 'font-bold text-primary',
                  )}
                  style={{ width: colWidth }}
                >
                  <span>{WEEKDAYS[weekday(day)]}</span>
                  <span className="text-xs tabular-nums">{day.slice(8, 10)}</span>
                </div>
              ))}
            </div>

            <div className="relative" style={{ height }}>
              <div aria-hidden className="absolute inset-0 flex">
                {vm.days.map((day) => (
                  <div key={day} className={cn('h-full shrink-0 border-r border-border/40', (weekday(day) === 0 || weekday(day) === 6) && 'bg-muted/50')} style={{ width: colWidth }} />
                ))}
              </div>
              {vm.rows.map((_, index) => (
                <div key={index} aria-hidden className="absolute inset-x-0 border-b border-border/60" style={{ top: (index + 1) * rowHeight - 1 }} />
              ))}
              {vm.todayIndex !== null && (
                <div aria-hidden className="absolute inset-y-0 w-0.5 bg-primary/40" style={{ left: vm.todayIndex * colWidth + colWidth / 2 - 1 }} />
              )}

              <svg aria-hidden className="pointer-events-none absolute inset-0 z-10 text-muted-foreground" width={width} height={height}>
                <defs>
                  <marker id={markerId} viewBox="0 0 8 8" refX="7" refY="4" markerWidth="7" markerHeight="7" orient="auto">
                    <path d="M 0 0 L 8 4 L 0 8 Z" fill="currentColor" />
                  </marker>
                </defs>
                {arrows.map((arrow) => (
                  <path key={arrow.id} data-arrow={arrow.id} d={arrow.d} fill="none" stroke="currentColor" strokeWidth="1.5" markerEnd={`url(#${markerId})`} />
                ))}
              </svg>

              {vm.rows.map(({ task, bar }, index) => (
                <button
                  key={task.id}
                  type="button"
                  onClick={() => vm.openTask(task)}
                  aria-label={timelineBarLabel(task)}
                  className={cn(
                    'absolute z-[5] flex items-center gap-1 overflow-hidden border border-current/25 px-2 text-left text-xs font-semibold shadow-sm transition-shadow hover:shadow-md focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none',
                    toneVariants({ tone: taskStatusDisplay[task.status].tone }),
                    bar.clippedStart ? 'rounded-l-none border-l-0' : 'rounded-l-md',
                    bar.clippedEnd ? 'rounded-r-none border-r-0' : 'rounded-r-md',
                    task.overdue && 'ring-2 ring-status-danger',
                  )}
                  style={{ left: bar.start * colWidth + 2, width: bar.span * colWidth - 4, top: index * rowHeight + 10, height: rowHeight - 20 }}
                >
                  {task.overdue && <AlarmClock aria-hidden className="size-3.5 shrink-0 text-status-danger" />}
                  <span aria-hidden className="truncate">
                    {task.title}
                  </span>
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}

export function TaskTimelinePanel({ clubId, active }: { clubId: string; active: boolean }) {
  const vm = useTaskTimelineViewModel(clubId, active)
  const transition = useTaskTransition()
  return (
    <div className="space-y-4">
      {vm.loading && !vm.error ? (
        <Skeleton role="status" aria-label="Đang tải timeline" className="h-72 rounded-2xl" />
      ) : (
        <>
          <Toolbar vm={vm} />
          {vm.error ? (
            <ErrorState error={vm.error} onRetry={vm.retry} />
          ) : vm.rows.length === 0 ? (
            <EmptyState
              icon={CalendarRange}
              title={vm.total === 0 ? 'Không có việc nào trong khoảng này' : 'Không có việc nào khớp bộ lọc'}
            />
          ) : (
            <>
              <p className="text-xs text-muted-foreground">
                {vm.rows.length} việc. Thanh đi từ ngày bắt đầu tới hạn; bấm vào thanh để xem chi tiết.
              </p>
              <Chart vm={vm} />
              <Legend />
            </>
          )}
        </>
      )}
      <TaskDetailSheet selection={vm.selected} onClose={vm.closeTask} transition={transition} onOpenTask={vm.openTask} />
      <TaskActionDialogs transition={transition} />
    </div>
  )
}
