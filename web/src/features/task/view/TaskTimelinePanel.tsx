import { AlarmClock, ArrowRight, CalendarRange, ChevronLeft, ChevronRight } from 'lucide-react'
import { useEffect, useId, useRef, useState, type PointerEvent, type ReactNode, type RefObject } from 'react'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { useElementImageExport } from '@/shared/hooks/useElementImageExport'
import { useElementWidth } from '@/shared/hooks/useElementWidth'
import { useMediaQuery } from '@/shared/hooks/useMediaQuery'
import { cn } from '@/shared/lib/cn'
import { Button } from '@/shared/ui/Button'
import { ExportMenu } from '@/shared/ui/ExportMenu'
import { FilterBar, FilterSelect, type ActiveFilter } from '@/shared/ui/FilterMenu'
import { FilterChip } from '@/shared/ui/ListControls'
import { Input } from '@/shared/ui/Input'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { toneVariants } from '@/shared/ui/tone'
import type { TaskStatus, TimelineTask } from '../model/taskTypes'
import { taskStatusDisplay } from '../viewModel/taskDisplay'
import { daysFromPixels, dragDraft, type DragEdge, type ScheduleDraft } from '../viewModel/timelineDrag'
import { barOf, DEFAULT_TIMELINE_FILTERS, timelineArrows, timelineBarLabel, type TimelinePeriod, type TimelineRow, type TimelineStatusFilter } from '../viewModel/timelineLayout'
import { useTaskTimelineViewModel, type TaskTimelineViewModel } from '../viewModel/useTaskTimelineViewModel'
import { useTimelineRescheduleViewModel, type TimelineRescheduleViewModel } from '../viewModel/useTimelineRescheduleViewModel'
import { workloadScopeKey } from '../viewModel/useWorkloadViewModel'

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

type TimelineExportFormat = 'xlsx' | 'png'
const EXPORT_FORMATS: ReadonlyArray<{ value: TimelineExportFormat; label: string }> = [
  { value: 'xlsx', label: 'Excel (.xlsx)' },
  { value: 'png', label: 'Ảnh (.png)' },
]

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

function Toolbar({ vm, exportMenu }: { vm: TaskTimelineViewModel; exportMenu: ReactNode }) {
  const customId = useId()
  return (
    <div className="space-y-3">
      <FilterBar active={activeFilters(vm)} onClear={vm.clearFilters} extra={exportMenu}>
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

interface DragState {
  taskId: string
  edge: DragEdge
  originX: number
  days: number
  now: number
}

const canReschedule = (task: TimelineTask) => task.allowedActions.includes('CHANGE_DUE')

function Chart({ vm, reschedule, draggable, captureRef }: { vm: TaskTimelineViewModel; reschedule: TimelineRescheduleViewModel; draggable: boolean; captureRef: RefObject<HTMLDivElement | null> }) {
  const markerId = useId()
  const scrollRef = useRef<HTMLDivElement>(null)
  const nameRef = useRef<HTMLDivElement>(null)
  const [drag, setDrag] = useState<DragState | null>(null)
  const available = useElementWidth(scrollRef) - useElementWidth(nameRef)
  const colWidth = Math.max(MIN_COL_WIDTH, Math.floor(available / Math.max(vm.days.length, 1)))
  const rowHeight = ROW_HEIGHT
  const width = vm.days.length * colWidth
  const height = vm.rows.length * rowHeight
  const previewOf = (task: TimelineTask): ScheduleDraft | null => {
    if (drag?.taskId === task.id) return dragDraft(task, drag.edge, drag.days, drag.now)
    if (reschedule.pending?.task.id === task.id) return reschedule.pending.draft
    return null
  }
  const shownRows: Array<TimelineRow & { original: TimelineRow['bar'] }> = vm.rows.map((row) => {
    const preview = previewOf(row.task)
    return { task: row.task, bar: (preview && barOf(preview, vm.range)) ?? row.bar, original: row.bar }
  })
  const arrows = timelineArrows(shownRows, { colWidth, rowHeight })
  const startDrag = (task: TimelineTask, edge: DragEdge) => (event: PointerEvent<HTMLSpanElement>) => {
    if (event.button !== 0 || reschedule.saving) return
    event.preventDefault()
    event.currentTarget.setPointerCapture(event.pointerId)
    setDrag({ taskId: task.id, edge, originX: event.clientX, days: 0, now: Date.now() })
  }
  const moveDrag = (event: PointerEvent<HTMLSpanElement>) => {
    if (!drag) return
    const days = daysFromPixels(event.clientX - drag.originX, colWidth)
    if (days !== drag.days) setDrag({ ...drag, days })
  }
  const endDrag = (task: TimelineTask) => () => {
    if (!drag) return
    const draft = dragDraft(task, drag.edge, drag.days, drag.now)
    setDrag(null)
    reschedule.request(task, draft)
  }
  const todayIndex = vm.todayIndex
  useEffect(() => {
    if (scrollRef.current && todayIndex !== null) scrollRef.current.scrollLeft = Math.max(0, (todayIndex - 1) * colWidth)
  }, [todayIndex, colWidth])
  return (
    <section aria-label={`Timeline: ${vm.scopeName}`} className={cn('overflow-hidden rounded-2xl border bg-card shadow-sm transition-opacity', vm.stale && 'opacity-60')}>
      <div ref={scrollRef} className="overflow-x-auto">
        <div ref={captureRef} className="flex min-w-max bg-card">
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
                  data-day={day}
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

              {shownRows.map(({ task, bar, original }, index) => {
                const movable = draggable && canReschedule(task)
                const moving = drag?.taskId === task.id || reschedule.pending?.task.id === task.id
                const handle = (edge: DragEdge) => (
                  <span
                    aria-hidden
                    data-drag-handle={`${task.id}:${edge}`}
                    onPointerDown={startDrag(task, edge)}
                    onPointerMove={moveDrag}
                    onPointerUp={endDrag(task)}
                    onPointerCancel={() => setDrag(null)}
                    className={cn(
                      'absolute inset-y-0 z-[6] flex w-3 cursor-ew-resize touch-none items-center justify-center',
                      edge === 'start' ? '-left-1' : '-right-1',
                      'after:h-3.5 after:w-1 after:rounded-full after:bg-current/40 after:opacity-0 after:transition-opacity group-hover:after:opacity-100',
                      moving && 'after:opacity-100',
                    )}
                  />
                )
                return (
                  <div
                    key={task.id}
                    className="group absolute z-[5]"
                    style={{ left: bar.start * colWidth + 2, width: bar.span * colWidth - 4, top: index * rowHeight + 10, height: rowHeight - 20 }}
                  >
                    <button
                      type="button"
                      onClick={() => vm.openTask(task)}
                      aria-label={timelineBarLabel(task)}
                      className={cn(
                        'flex size-full items-center gap-1 overflow-hidden border border-current/25 px-2 text-left text-xs font-semibold shadow-sm transition-shadow hover:shadow-md focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none',
                        toneVariants({ tone: taskStatusDisplay[task.status].tone }),
                        bar.clippedStart ? 'rounded-l-none border-l-0' : 'rounded-l-md',
                        bar.clippedEnd ? 'rounded-r-none border-r-0' : 'rounded-r-md',
                        task.overdue && 'ring-2 ring-status-danger',
                        moving && 'shadow-md ring-2 ring-ring',
                      )}
                    >
                      {task.overdue && <AlarmClock aria-hidden className="size-3.5 shrink-0 text-status-danger" />}
                      <span aria-hidden className="truncate">
                        {task.title}
                      </span>
                    </button>
                    {movable && !original.clippedStart && handle('start')}
                    {movable && !original.clippedEnd && handle('end')}
                  </div>
                )
              })}
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}

function ScheduleLine({ label, before, after }: { label: string; before: string; after: string }) {
  const changed = Date.parse(before) !== Date.parse(after)
  return (
    <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm">
      <span className="w-16 shrink-0 text-muted-foreground">{label}</span>
      {changed ? (
        <>
          <span className="tabular-nums text-muted-foreground line-through">{formatDateTime(before)}</span>
          <ArrowRight aria-label="thành" className="size-3.5 text-muted-foreground" />
          <span className="font-semibold tabular-nums">{formatDateTime(after)}</span>
        </>
      ) : (
        <span className="tabular-nums">{formatDateTime(before)}</span>
      )}
    </div>
  )
}

function RescheduleDialog({ reschedule }: { reschedule: TimelineRescheduleViewModel }) {
  const pending = reschedule.pending
  return (
    <ReasonDialog
      open={pending !== null}
      onOpenChange={(open) => !open && reschedule.cancel()}
      title="Đổi thời gian"
      description={pending?.task.title}
      placeholder="Ví dụ: chờ đối tác gửi lại file nên lùi hạn 2 ngày"
      confirmLabel="Lưu thời gian"
      pending={reschedule.saving}
      onConfirm={reschedule.confirm}
    >
      {pending && (
        <div className="space-y-2 rounded-xl bg-muted/50 p-3">
          <ScheduleLine label="Bắt đầu" before={pending.task.startAt} after={pending.draft.startAt} />
          <ScheduleLine label="Hạn" before={pending.task.dueAt} after={pending.draft.dueAt} />
        </div>
      )}
      {reschedule.error && (
        <p role="alert" className="text-sm font-medium text-destructive">
          {reschedule.error}
        </p>
      )}
    </ReasonDialog>
  )
}

export function TaskTimelinePanel({ clubId, active }: { clubId: string; active: boolean }) {
  const vm = useTaskTimelineViewModel(clubId, active)
  const reschedule = useTimelineRescheduleViewModel()
  const wide = useMediaQuery('(min-width: 768px)')
  const draggable = wide && vm.rows.some(({ task }) => canReschedule(task))
  const captureRef = useRef<HTMLDivElement>(null)
  const image = useElementImageExport()
  const exportMenu =
    vm.rows.length > 0 && !vm.error ? (
      <ExportMenu
        formats={EXPORT_FORMATS}
        pending={vm.exporting || image.pending}
        onExport={(format) => (format === 'xlsx' ? vm.exportExcel() : image.exportImage(captureRef.current, vm.imageFileName))}
      />
    ) : null
  return (
    <div className="space-y-4">
      {vm.loading && !vm.error ? (
        <Skeleton role="status" aria-label="Đang tải timeline" className="h-72 rounded-2xl" />
      ) : (
        <>
          <Toolbar vm={vm} exportMenu={exportMenu} />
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
                {draggable && ' Việc bạn giao thì kéo hai đầu thanh để đổi thời gian.'}
              </p>
              <Chart vm={vm} reschedule={reschedule} draggable={wide} captureRef={captureRef} />
              <Legend />
              <RescheduleDialog reschedule={reschedule} />
            </>
          )}
        </>
      )}
    </div>
  )
}
