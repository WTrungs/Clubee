import { Check, Link2, Plus, Search, X } from 'lucide-react'
import { useId, useState } from 'react'
import { cn } from '@/shared/lib/cn'
import { Button } from '@/shared/ui/Button'
import { Dialog, DialogContent } from '@/shared/ui/Dialog'
import { Input } from '@/shared/ui/Input'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import { MAX_PREREQUISITES } from '../model/taskTypes'
import { usePrerequisitePicker, type PrerequisiteOption } from '../viewModel/usePrerequisitePicker'
import { DueLabel, TaskStatusBadge } from './TaskMeta'

interface PrerequisiteFieldProps {
  clubId: string
  excludeTaskId: string | null
  selected: PrerequisiteOption[]
  onToggle: (option: PrerequisiteOption) => void
  error?: string
  disabled?: boolean
}

function OptionMeta({ option }: { option: PrerequisiteOption }) {
  const done = option.status === 'DONE' || option.status === 'CANCELLED'
  return (
    <span className="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-muted-foreground">
      {option.scopeName && <span>{option.scopeName}</span>}
      <TaskStatusBadge status={option.status} />
      {option.dueAt && <DueLabel dueAt={option.dueAt} overdue={option.overdue} done={done} />}
    </span>
  )
}

function PickerDialog({ clubId, excludeTaskId, selected, onToggle, open, onOpenChange }: Omit<PrerequisiteFieldProps, 'error' | 'disabled'> & { open: boolean; onOpenChange: (open: boolean) => void }) {
  const picker = usePrerequisitePicker(clubId, excludeTaskId, open)
  const full = selected.length >= MAX_PREREQUISITES
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent
        title="Chọn việc tiền đề"
        description={`Việc này nên làm sau các việc được chọn. Đã chọn ${selected.length}/${MAX_PREREQUISITES}.`}
        footer={<Button onClick={() => onOpenChange(false)}>Xong</Button>}
      >
        <div className="space-y-3">
          <div className="relative">
            <Search aria-hidden className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input value={picker.keyword} onChange={(event) => picker.setKeyword(event.target.value)} placeholder="Tìm theo tên việc" aria-label="Tìm việc tiền đề" className="pl-9" />
          </div>
          {picker.loading && (
            <div className="space-y-2" role="status" aria-label="Đang tải danh sách việc">
              <Skeleton className="h-14 w-full" />
              <Skeleton className="h-14 w-full" />
            </div>
          )}
          {picker.error && <ErrorState error={picker.error} onRetry={picker.retry} />}
          {!picker.loading && !picker.error && picker.candidates.length === 0 && <p className="py-4 text-center text-sm text-muted-foreground">Không có việc phù hợp.</p>}
          {picker.candidates.length > 0 && (
            <ul className="max-h-80 space-y-2 overflow-y-auto" aria-label="Việc có thể chọn">
              {picker.candidates.map((option) => {
                const checked = selected.some((item) => item.id === option.id)
                return (
                  <li key={option.id}>
                    <button
                      type="button"
                      aria-pressed={checked}
                      disabled={!checked && full}
                      onClick={() => onToggle(option)}
                      className={cn(
                        'flex w-full items-start gap-3 rounded-xl border p-3 text-left transition-colors disabled:cursor-not-allowed disabled:opacity-50',
                        checked ? 'border-primary bg-primary-soft' : 'bg-card hover:border-input/70',
                      )}
                    >
                      <span
                        aria-hidden
                        className={cn('mt-0.5 flex size-5 shrink-0 items-center justify-center rounded-md border', checked && 'border-primary bg-primary text-primary-foreground')}
                      >
                        {checked && <Check className="size-3.5" />}
                      </span>
                      <span className="min-w-0 flex-1 space-y-1">
                        <span className="block text-sm font-semibold">{option.title}</span>
                        <OptionMeta option={option} />
                      </span>
                    </button>
                  </li>
                )
              })}
            </ul>
          )}
        </div>
      </DialogContent>
    </Dialog>
  )
}

export function PrerequisiteField({ clubId, excludeTaskId, selected, onToggle, error, disabled = false }: PrerequisiteFieldProps) {
  const [open, setOpen] = useState(false)
  const errorId = useId()
  return (
    <fieldset className="space-y-2" aria-describedby={error ? errorId : undefined}>
      <legend className="text-sm font-semibold">Việc tiền đề</legend>
      <p className="text-xs text-muted-foreground">Không bắt buộc, tối đa {MAX_PREREQUISITES} việc của CLB. Việc tiền đề chưa xong chỉ được nhắc, không chặn.</p>
      {selected.length > 0 && (
        <ul className="space-y-2" aria-label="Việc tiền đề đã chọn">
          {selected.map((option) => (
            <li key={option.id} className="flex items-start gap-2 rounded-xl border bg-card p-2.5">
              <Link2 aria-hidden className="mt-0.5 size-4 shrink-0 text-muted-foreground" />
              <span className="min-w-0 flex-1 space-y-1">
                <span className="block text-sm font-semibold">{option.title}</span>
                <OptionMeta option={option} />
              </span>
              <button
                type="button"
                onClick={() => onToggle(option)}
                disabled={disabled}
                aria-label={`Bỏ việc tiền đề “${option.title}”`}
                className="inline-flex size-8 shrink-0 items-center justify-center rounded-md text-muted-foreground hover:bg-muted hover:text-foreground disabled:opacity-50"
              >
                <X aria-hidden className="size-4" />
              </button>
            </li>
          ))}
        </ul>
      )}
      <Button type="button" variant="outline" size="sm" onClick={() => setOpen(true)} disabled={disabled}>
        <Plus aria-hidden />
        Chọn việc tiền đề
      </Button>
      {error && (
        <p id={errorId} role="alert" className="text-xs font-medium text-destructive">
          {error}
        </p>
      )}
      <PickerDialog clubId={clubId} excludeTaskId={excludeTaskId} selected={selected} onToggle={onToggle} open={open} onOpenChange={setOpen} />
    </fieldset>
  )
}
