import type { LucideIcon } from 'lucide-react'
import { motion } from 'motion/react'
import { cn } from '@/shared/lib/cn'
import { spring } from '@/shared/motion/presets'

export interface ViewToggleOption<V extends string> {
  value: V
  label: string
  icon: LucideIcon
}

interface ViewToggleProps<V extends string> {
  options: ReadonlyArray<ViewToggleOption<V>>
  value: V
  onChange: (value: V) => void
  layoutId: string
  label?: string
}

export function ViewToggle<V extends string>({ options, value, onChange, layoutId, label = 'Kiểu hiển thị' }: ViewToggleProps<V>) {
  return (
    <div role="group" aria-label={label} className="inline-flex shrink-0 rounded-xl border bg-card p-1 shadow-sm">
      {options.map(({ value: option, label: text, icon: Icon }) => (
        <button
          key={option}
          type="button"
          aria-pressed={value === option}
          onClick={() => onChange(option)}
          className={cn(
            'relative inline-flex h-9 items-center gap-1.5 rounded-lg px-2.5 text-sm font-semibold transition-colors sm:px-3',
            value === option ? 'text-on-primary-soft' : 'text-muted-foreground hover:text-foreground',
          )}
        >
          {value === option && <motion.span layoutId={layoutId} transition={spring} className="absolute inset-0 rounded-lg bg-primary-soft" />}
          <Icon aria-hidden className="relative size-4" />
          <span className="relative">
            <span className="sr-only sm:not-sr-only">{text}</span>
          </span>
        </button>
      ))}
    </div>
  )
}
