import type { TaskStatus, TaskTimeline } from '@/features/task/model/taskTypes'
import { taskStatusDisplay } from '@/features/task/viewModel/taskDisplay'
import { filterTimeline, rangeDays, type TimelineFilters, type TimelineStatusFilter } from '@/features/task/viewModel/timelineLayout'
import { formatDate, formatDateTime, toVnDateKey } from '@/shared/format/formatDate'
import type { ExportCell, ExportDocument, ExportFill } from './mockExport'

const BAR_COLORS: Record<TaskStatus, string> = {
  ASSIGNED: 'FFBFDBFE',
  IN_PROGRESS: 'FFC4B5FD',
  PENDING_REVIEW: 'FFFDE68A',
  DONE: 'FFBBF7D0',
  CANCELLED: 'FFE2E8F0',
}
const OVERDUE_COLOR = 'FFFCA5A5'

const STATUS_FILTERS: TimelineStatusFilter[] = ['OPEN', 'ALL', 'ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW', 'DONE', 'CANCELLED']

export function timelineFiltersOf(url: URL): TimelineFilters | null {
  const status = (url.searchParams.get('status') ?? 'OPEN') as TimelineStatusFilter
  if (!STATUS_FILTERS.includes(status)) return null
  return { status, ownerId: url.searchParams.get('ownerId') ?? '', overdueOnly: url.searchParams.get('overdue') === 'true' }
}

const statusFilterLabel = (status: TimelineStatusFilter) => (status === 'OPEN' ? 'Còn làm' : status === 'ALL' ? 'Tất cả' : taskStatusDisplay[status].label)

const FIXED_COLUMNS = ['Việc', 'Phạm vi', 'Người chính', 'Trạng thái', 'Bắt đầu', 'Hạn', 'Việc tiền đề']

export function timelineExportDocument(timeline: TaskTimeline, filters: TimelineFilters, clubName: string): { document: ExportDocument; rows: number } {
  const tasks = filterTimeline(timeline.tasks, filters)
  const titles = new Map(timeline.tasks.map((task) => [task.id, task.title]))
  const days = rangeDays(timeline)
  const fills: ExportFill[] = []
  const rows: ExportCell[][] = tasks.map((task, rowIndex) => {
    const first = toVnDateKey(task.startAt)
    const last = toVnDateKey(task.dueAt)
    days.forEach((day, dayIndex) => {
      if (day >= first && day <= last) fills.push({ row: rowIndex, column: FIXED_COLUMNS.length + dayIndex, argb: task.overdue ? OVERDUE_COLOR : BAR_COLORS[task.status] })
    })
    return [
      task.title,
      task.scopeName,
      task.owner.fullName,
      `${taskStatusDisplay[task.status].label}${task.overdue ? ', quá hạn' : ''}`,
      formatDateTime(task.startAt),
      formatDateTime(task.dueAt),
      task.prerequisiteIds.map((id) => titles.get(id) ?? '').filter(Boolean).join('; '),
      ...days.map(() => ''),
    ]
  })
  const owner = timeline.tasks.find((task) => task.owner.id === filters.ownerId)?.owner.fullName
  const filterText = [statusFilterLabel(filters.status), owner ? `người chính ${owner}` : null, filters.overdueOnly ? 'chỉ việc quá hạn' : null].filter(Boolean).join(', ')
  return {
    rows: rows.length,
    document: {
      title: 'Timeline công việc',
      subtitle: `${clubName} · ${timeline.scope.name}`,
      details: [`Từ ${formatDate(timeline.from)} đến ${formatDate(timeline.to)}`, `Bộ lọc: ${filterText}`, 'Ô tô màu là ngày nằm trong khoảng từ bắt đầu tới hạn; màu đỏ là việc quá hạn.'],
      fileBase: 'timeline-cong-viec',
      sheets: [
        {
          name: 'Timeline',
          columns: [
            { label: 'Việc', width: 36 },
            { label: 'Phạm vi', width: 24 },
            { label: 'Người chính', width: 22 },
            { label: 'Trạng thái', width: 20 },
            { label: 'Bắt đầu', width: 18 },
            { label: 'Hạn', width: 18 },
            { label: 'Việc tiền đề', width: 30 },
            ...days.map((day) => ({ label: formatDate(day).slice(0, 5), width: 6 })),
          ],
          rows,
          fills,
        },
      ],
    },
  }
}
