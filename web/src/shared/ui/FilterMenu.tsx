import { ListFilter, X } from 'lucide-react'
import { Popover as PopoverPrimitive } from 'radix-ui'
import { Children, useId, type ComponentProps, type ReactNode } from 'react'
import { cn } from '@/shared/lib/cn'
import { Button } from './Button'
import { FormField } from './FormField'
import { NativeSelect } from './Input'

/** Một bộ lọc đang bật, hiện thành chip dưới thanh công cụ; không có `onRemove` là bộ lọc bắt buộc (ví dụ kỳ báo cáo). */
export interface ActiveFilter {
  key: string
  label: string
  onRemove?: () => void
}

interface FilterBarProps {
  /** Ô tìm kiếm đứng trước nút Lọc và co giãn theo chỗ trống. */
  search?: ReactNode
  /** Nút khác đặt sau nút Lọc, ví dụ Xuất. */
  extra?: ReactNode
  active: ActiveFilter[]
  /** Trả mọi bộ lọc gỡ được về mặc định; không xóa từ khóa tìm kiếm. */
  onClear: () => void
  children: ReactNode
  className?: string
}

/** Thanh tìm kiếm kèm một nút Lọc mở bảng chọn mọi bộ lọc của danh sách; bộ lọc đang bật hiện thành chip gỡ được. */
export function FilterBar({ search, extra, active, onClear, children, className }: FilterBarProps) {
  const removable = active.filter((filter) => filter.onRemove)
  return (
    <div className={cn('space-y-3', className)}>
      <div className="flex flex-wrap items-center gap-2 sm:flex-nowrap">
        {search && <div className="min-w-0 flex-1">{search}</div>}
        {Children.toArray(children).length > 0 && (
          <FilterMenu count={removable.length} onClear={onClear} align={search ? 'end' : 'start'}>
            {children}
          </FilterMenu>
        )}
        {extra && <div className={cn('flex shrink-0 justify-end', search && 'w-full sm:w-auto')}>{extra}</div>}
      </div>
      <ActiveFilters active={active} onClear={onClear} />
    </div>
  )
}

function FilterMenu({ count, onClear, align, children }: { count: number; onClear: () => void; align: 'start' | 'end'; children: ReactNode }) {
  return (
    <PopoverPrimitive.Root>
      <PopoverPrimitive.Trigger asChild>
        <Button variant="outline" className="shrink-0" aria-label={count > 0 ? `Bộ lọc, ${count} đang bật` : 'Bộ lọc'}>
          <ListFilter aria-hidden />
          <span aria-hidden>Lọc</span>
          {count > 0 && (
            <span aria-hidden className="inline-flex size-5 items-center justify-center rounded-full bg-primary text-2xs font-bold text-primary-foreground tabular-nums">
              {count}
            </span>
          )}
        </Button>
      </PopoverPrimitive.Trigger>
      <PopoverPrimitive.Portal>
        <PopoverPrimitive.Content
          aria-label="Bộ lọc"
          align={align}
          sideOffset={8}
          collisionPadding={16}
          className="z-50 flex max-h-[min(36rem,var(--radix-popover-content-available-height))] w-[min(22rem,calc(100vw-2rem))] flex-col rounded-2xl border bg-popover text-popover-foreground shadow-lg data-[state=closed]:animate-pop-out data-[state=open]:animate-pop-in"
        >
          <div className="min-h-0 flex-1 space-y-4 overflow-y-auto p-4">{children}</div>
          <div className="flex items-center justify-between gap-2 border-t p-3">
            <Button variant="ghost" size="sm" onClick={onClear} disabled={count === 0}>
              Xóa bộ lọc
            </Button>
            <PopoverPrimitive.Close asChild>
              <Button size="sm">Xong</Button>
            </PopoverPrimitive.Close>
          </div>
        </PopoverPrimitive.Content>
      </PopoverPrimitive.Portal>
    </PopoverPrimitive.Root>
  )
}

function ActiveFilters({ active, onClear }: { active: ActiveFilter[]; onClear: () => void }) {
  if (active.length === 0) return null
  const removable = active.filter((filter) => filter.onRemove).length
  return (
    <div role="group" aria-label="Bộ lọc đang bật" className="flex flex-wrap items-center gap-2">
      {active.map((filter) => (
        <span
          key={filter.key}
          className={cn(
            'inline-flex h-8 max-w-full items-center gap-1 rounded-full text-sm font-medium',
            filter.onRemove ? 'bg-primary-soft pr-1 pl-3 text-on-primary-soft' : 'bg-muted px-3 text-foreground',
          )}
        >
          <span className="truncate">{filter.label}</span>
          {filter.onRemove && (
            <button
              type="button"
              aria-label={`Bỏ lọc ${filter.label}`}
              onClick={filter.onRemove}
              className="inline-flex size-6 shrink-0 items-center justify-center rounded-full transition-colors hover:bg-primary/15 pointer-coarse:size-8"
            >
              <X aria-hidden className="size-3.5" />
            </button>
          )}
        </span>
      ))}
      {removable >= 2 && (
        <Button variant="link" size="sm" onClick={onClear}>
          Xóa tất cả
        </Button>
      )}
    </div>
  )
}

/** Một nhóm trong bảng lọc, có tiêu đề hiện; dùng cho nhóm chip. */
export function FilterSection({ title, children }: { title: string; children: ReactNode }) {
  const titleId = useId()
  return (
    <div role="group" aria-labelledby={titleId} className="space-y-2">
      <p id={titleId} className="text-sm font-semibold">
        {title}
      </p>
      <div className="flex flex-wrap gap-2">{children}</div>
    </div>
  )
}

interface FilterSelectProps extends Omit<ComponentProps<'select'>, 'onChange' | 'value'> {
  label: string
  value: string
  onValueChange: (value: string) => void
}

/** Ô chọn trong bảng lọc, nhãn hiện cũng là tên của ô. */
export function FilterSelect({ label, value, onValueChange, children, ...props }: FilterSelectProps) {
  return (
    <FormField label={label}>
      <NativeSelect value={value} onChange={(event) => onValueChange(event.target.value)} {...props}>
        {children}
      </NativeSelect>
    </FormField>
  )
}
