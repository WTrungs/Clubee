import { motion } from 'motion/react'
import { KanbanSquare, List } from 'lucide-react'
import { cn } from '@/shared/lib/cn'
import { spring } from '@/shared/motion/presets'
import { FilterBar, FilterSection, FilterSelect, type ActiveFilter } from '@/shared/ui/FilterMenu'
import { FilterChip, SearchInput } from '@/shared/ui/ListControls'
import type { DueFilter, TaskPriority } from '../model/taskTypes'
import { ALL_STATUSES, BOARD_STATUSES, PRIORITIES, taskPriorityDisplay, taskStatusDisplay } from '../viewModel/taskDisplay'
import type { TaskView, TaskWorkspaceViewModel } from '../viewModel/useTaskWorkspaceViewModel'

const dueOptions: Array<{ value: DueFilter | ''; label: string }> = [
  { value: '', label: 'Mọi hạn' },
  { value: 'OVERDUE', label: 'Quá hạn' },
  { value: 'THIS_WEEK', label: 'Trong 7 ngày' },
  { value: 'LATER', label: 'Sau 7 ngày' },
]

function ViewToggle({ view, onChange }: { view: TaskView; onChange: (view: TaskView) => void }) {
  const options: Array<{ value: TaskView; label: string; icon: typeof List }> = [
    { value: 'board', label: 'Bảng', icon: KanbanSquare },
    { value: 'list', label: 'Danh sách', icon: List },
  ]
  return (
    <div role="group" aria-label="Kiểu hiển thị" className="inline-flex shrink-0 rounded-xl border bg-card p-1 shadow-sm">
      {options.map(({ value, label, icon: Icon }) => (
        <button
          key={value}
          type="button"
          aria-pressed={view === value}
          onClick={() => onChange(value)}
          className={cn('relative inline-flex h-9 items-center gap-1.5 rounded-lg px-3 text-sm font-semibold transition-colors', view === value ? 'text-on-primary-soft' : 'text-muted-foreground hover:text-foreground')}
        >
          {view === value && <motion.span layoutId="task-view-toggle" transition={spring} className="absolute inset-0 rounded-lg bg-primary-soft" />}
          <Icon aria-hidden className="relative size-4" />
          <span className="relative">{label}</span>
        </button>
      ))}
    </div>
  )
}

export function TaskFiltersBar({ vm, hideStatusChips }: { vm: TaskWorkspaceViewModel; hideStatusChips: boolean }) {
  const { filters } = vm
  const statusesChanged = filters.statuses.length !== BOARD_STATUSES.length || BOARD_STATUSES.some((status) => !filters.statuses.includes(status))
  const club = filters.clubOptions.find((item) => item.id === filters.clubId)
  const event = filters.eventOptions.find((item) => item.id === filters.eventId)
  const department = filters.departmentOptions.find((item) => item.id === filters.departmentId)
  const assignee = filters.peopleOptions.find((item) => item.id === filters.assigneeId)
  const active: ActiveFilter[] = [
    ...(statusesChanged
      ? filters.statuses.map((status) => ({ key: `status-${status}`, label: taskStatusDisplay[status].label, onRemove: () => filters.toggleStatus(status) }))
      : []),
    ...(filters.priority ? [{ key: 'priority', label: `Ưu tiên ${taskPriorityDisplay[filters.priority].label.toLowerCase()}`, onRemove: () => filters.setPriority('') }] : []),
    ...(filters.due ? [{ key: 'due', label: dueOptions.find((option) => option.value === filters.due)?.label ?? '', onRemove: () => filters.setDue('') }] : []),
    ...(filters.clubId ? [{ key: 'club', label: club?.name ?? '', onRemove: () => filters.setClubId('') }] : []),
    ...(filters.eventId ? [{ key: 'event', label: event?.name ?? '', onRemove: () => filters.setEventId('') }] : []),
    ...(filters.departmentId ? [{ key: 'department', label: department?.name ?? 'Ban', onRemove: () => filters.setDepartmentId('') }] : []),
    ...(filters.assigneeId ? [{ key: 'assignee', label: assignee ? `Người thực hiện: ${assignee.fullName}` : 'Người thực hiện', onRemove: () => filters.setAssigneeId('') }] : []),
  ]
  return (
    <FilterBar
      className="mb-5"
      search={<SearchInput label="Tìm công việc" placeholder="Tìm theo tên, mô tả…" value={filters.keyword} onValueChange={filters.setKeyword} />}
      extra={<ViewToggle view={vm.view} onChange={vm.setView} />}
      active={active}
      onClear={filters.clear}
    >
      {!hideStatusChips && (
        <FilterSection title="Trạng thái">
          {ALL_STATUSES.map((status) => (
            <FilterChip key={status} label={taskStatusDisplay[status].label} selected={filters.statuses.includes(status)} onToggle={() => filters.toggleStatus(status)} />
          ))}
        </FilterSection>
      )}
      <FilterSelect label="Mức ưu tiên" value={filters.priority} onValueChange={(value) => filters.setPriority(value as TaskPriority | '')}>
        <option value="">Mọi mức ưu tiên</option>
        {PRIORITIES.map((priority) => (
          <option key={priority} value={priority}>
            {taskPriorityDisplay[priority].label}
          </option>
        ))}
      </FilterSelect>
      <FilterSelect label="Hạn" value={filters.due} onValueChange={(value) => filters.setDue(value as DueFilter | '')}>
        {dueOptions.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </FilterSelect>
      {vm.source.kind === 'mine' && filters.clubOptions.length > 1 && (
        <FilterSelect label="CLB" value={filters.clubId} onValueChange={filters.setClubId}>
          <option value="">Mọi CLB</option>
          {filters.clubOptions.map((item) => (
            <option key={item.id} value={item.id}>
              {item.name}
            </option>
          ))}
        </FilterSelect>
      )}
      {filters.departmentOptions.length > 0 && (
        <FilterSelect label="Ban" value={filters.departmentId} onValueChange={filters.setDepartmentId}>
          <option value="">Mọi ban</option>
          {filters.departmentOptions.map((item) => (
            <option key={item.id} value={item.id}>
              {item.name}
            </option>
          ))}
        </FilterSelect>
      )}
      {filters.peopleOptions.length > 0 && (
        <FilterSelect label="Người thực hiện" value={filters.assigneeId} onValueChange={filters.setAssigneeId}>
          <option value="">Mọi người</option>
          {filters.peopleOptions.map((item) => (
            <option key={item.id} value={item.id}>
              {item.fullName}
            </option>
          ))}
        </FilterSelect>
      )}
      {filters.eventOptions.length > 0 && (
        <FilterSelect label="Sự kiện" value={filters.eventId} onValueChange={filters.setEventId}>
          <option value="">Mọi sự kiện</option>
          {filters.eventOptions.map((item) => (
            <option key={item.id} value={item.id}>
              {item.name}
            </option>
          ))}
        </FilterSelect>
      )}
    </FilterBar>
  )
}
