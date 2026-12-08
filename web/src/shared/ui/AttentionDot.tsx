import { cn } from '@/shared/lib/cn'

const NOWRAP_TAIL_MAX = 24

export function AttentionDot({ className }: { className?: string }) {
  return (
    <span className={cn('inline-block size-2 shrink-0 rounded-full bg-destructive', className)}>
      <span className="sr-only">Cần bạn xử lý</span>
    </span>
  )
}

export function AttentionText({ text, attention }: { text: string; attention: boolean }) {
  if (!attention) return text
  const cut = text.lastIndexOf(' ') + 1
  const tail = text.slice(cut)
  const dot = <AttentionDot className="ml-1.5 align-middle" />
  if (tail.length > NOWRAP_TAIL_MAX) {
    return (
      <>
        {text}
        {dot}
      </>
    )
  }
  return (
    <>
      {text.slice(0, cut)}
      <span className="whitespace-nowrap">
        {tail}
        {dot}
      </span>
    </>
  )
}
