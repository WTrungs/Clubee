import { cn } from '@/shared/lib/cn'

export function CountBadge({ label, className }: { label: string; className?: string }) {
  return (
    <span
      aria-hidden
      className={cn('inline-flex h-5 min-w-5 shrink-0 items-center justify-center rounded-full bg-destructive px-1 text-2xs font-bold text-destructive-foreground', className)}
    >
      <span className="block translate-x-[0.5px] leading-none [text-box:trim-both_cap_alphabetic]">{label}</span>
    </span>
  )
}
