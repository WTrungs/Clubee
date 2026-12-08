import type { ComponentProps } from 'react'
import { cn } from '@/shared/lib/cn'
import type { RoleColor } from '@/shared/lib/roleTemplates'
import { roleColorClass } from './roleColors'

interface RoleBadgeProps extends ComponentProps<'span'> {
  color: RoleColor
}

export function RoleBadge({ color, className, children, ...props }: RoleBadgeProps) {
  return (
    <span
      className={cn('inline-flex h-6 max-w-full items-center rounded-full px-2.5 text-xs font-semibold whitespace-nowrap', roleColorClass[color], className)}
      {...props}
    >
      <span className="truncate">{children}</span>
    </span>
  )
}
