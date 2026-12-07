import type { ComponentProps } from 'react'
import { cn } from '@/shared/lib/cn'
import { toneVariants, type Tone } from './tone'

interface BadgeProps extends ComponentProps<'span'> {
  tone?: Tone
}

export function Badge({ className, tone = 'neutral', children, ...props }: BadgeProps) {
  return (
    <span
      className={cn(
        'inline-flex h-6 max-w-full items-center gap-1.5 rounded-full px-2.5 text-xs font-semibold whitespace-nowrap',
        toneVariants({ tone }),
        className,
      )}
      {...props}
    >
      <span className="truncate">{children}</span>
    </span>
  )
}
