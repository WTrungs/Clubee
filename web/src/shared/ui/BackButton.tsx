import { ArrowLeft } from 'lucide-react'
import { cn } from '@/shared/lib/cn'

interface BackButtonProps {
  onClick: () => void
  disabled?: boolean
  label?: string
  className?: string
}

export function BackButton({ onClick, disabled = false, label = 'Quay lại', className }: BackButtonProps) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      className={cn(
        'inline-flex min-h-11 items-center gap-1.5 text-sm font-semibold text-muted-foreground transition-colors hover:text-foreground disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-9',
        className,
      )}
    >
      <ArrowLeft aria-hidden className="size-4" />
      {label}
    </button>
  )
}
