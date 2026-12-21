import { CalendarRange } from 'lucide-react'
import type { TermSummary } from '@/features/club/model/clubTypes'
import { ClubCover } from '@/features/club/view/ClubCover'
import { cn } from '@/shared/lib/cn'

interface OrgBannerProps {
  clubName: string
  coverUrl: string | null
  term: TermSummary | null
}

export function OrgBanner({ clubName, coverUrl, term }: OrgBannerProps) {
  return (
    <section
      aria-label="Nhiệm kỳ hiện tại"
      className={cn(
        'relative isolate overflow-hidden rounded-3xl bg-brand p-5 text-brand-foreground shadow-sm sm:p-8',
        coverUrl && 'flex min-h-40 flex-col justify-end sm:min-h-52',
      )}
    >
      {coverUrl && (
        <>
          <ClubCover coverUrl={coverUrl} className="absolute inset-0 -z-10 size-full" />
          <span aria-hidden className="absolute inset-0 -z-10 bg-linear-to-t from-brand via-brand/80 to-brand/20" />
        </>
      )}
      <p className="flex items-center gap-1.5 text-sm font-semibold text-brand-foreground/85">
        <CalendarRange aria-hidden className="size-4" />
        {term ? `${term.name}${term.status === 'HANDING_OVER' ? ' - Đang bàn giao' : ''}` : 'Chưa có nhiệm kỳ đang chạy'}
      </p>
      <p className="mt-1 text-2xl font-extrabold tracking-tight text-balance sm:text-4xl">{clubName}</p>
    </section>
  )
}
