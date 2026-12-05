import { CalendarRange } from 'lucide-react'
import type { TermSummary } from '@/features/club/model/clubTypes'
import { ClubCover } from '@/features/club/view/ClubCover'
import { Avatar } from '@/shared/ui/Avatar'
import { Button } from '@/shared/ui/Button'
import { RoleBadge } from '@/shared/ui/RoleBadge'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import type { Position } from '../model/orgTypes'
import { positionTitle } from '../viewModel/orgDisplay'

interface BoardBlockProps {
  clubName: string
  coverUrl: string | null
  term: TermSummary | null
  board: Position[]
  loading: boolean
  error: unknown
  onRevoke: (position: Position) => void
}

function BoardTile({ position, onRevoke }: { position: Position; onRevoke: (position: Position) => void }) {
  return (
    <li className="flex flex-col gap-3 rounded-2xl bg-card p-4 text-card-foreground shadow-sm">
      <div className="flex items-center gap-3">
        <Avatar name={position.holder.fullName} size="lg" />
        <div className="min-w-0 flex-1 space-y-1.5">
          <p className="font-bold [overflow-wrap:anywhere]">{position.holder.fullName}</p>
          <RoleBadge color={position.roleRef.color}>{position.roleRef.name}</RoleBadge>
          {position.status === 'UPCOMING' && <p className="text-xs font-semibold text-muted-foreground">Chưa hiệu lực</p>}
        </div>
      </div>
      {position.allowedActions.includes('REVOKE') && (
        <Button
          size="sm"
          variant="outline"
          className="mt-auto self-end"
          onClick={() => onRevoke(position)}
          aria-label={`Thu hồi ${positionTitle(position)} của ${position.holder.fullName}`}
        >
          Thu hồi
        </Button>
      )}
    </li>
  )
}

/** Banner đầu trang Cơ cấu: CLB, nhiệm kỳ đang chạy và ban chủ nhiệm (FR-ORG-07). */
export function BoardBlock({ clubName, coverUrl, term, board, loading, error, onRevoke }: BoardBlockProps) {
  return (
    <section aria-label="Ban chủ nhiệm" className="relative isolate overflow-hidden rounded-3xl bg-brand p-5 text-brand-foreground shadow-sm sm:p-8">
      {coverUrl && (
        <>
          <ClubCover coverUrl={coverUrl} className="absolute inset-0 -z-10 size-full" />
          <span aria-hidden className="absolute inset-0 -z-10 bg-linear-to-t from-brand via-brand/85 to-brand/40" />
        </>
      )}
      <p className="flex items-center gap-1.5 text-sm font-semibold text-brand-foreground/85">
        <CalendarRange aria-hidden className="size-4" />
        {term ? `${term.name}${term.status === 'HANDING_OVER' ? ' - Đang bàn giao' : ''}` : 'Chưa có nhiệm kỳ đang chạy'}
      </p>
      <p className="mt-1 text-2xl font-extrabold tracking-tight text-balance sm:text-4xl">{clubName}</p>
      <h2 className="mt-6 mb-3 text-xs font-bold tracking-wider text-brand-foreground/85 uppercase">Ban chủ nhiệm</h2>
      {loading && (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3" role="status" aria-label="Đang tải ban chủ nhiệm">
          {[0, 1].map((item) => (
            <Skeleton key={item} className="h-20 rounded-2xl bg-brand-foreground/15" />
          ))}
        </div>
      )}
      {Boolean(error) && <ErrorState error={error} className="rounded-xl bg-card text-card-foreground" />}
      {!loading && !error && board.length === 0 && <p className="text-sm text-brand-foreground/85">Chưa gán ban chủ nhiệm.</p>}
      {!loading && !error && board.length > 0 && (
        <ul className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {board.map((position) => (
            <BoardTile key={position.id} position={position} onRevoke={onRevoke} />
          ))}
        </ul>
      )}
    </section>
  )
}
