import { Avatar } from '@/shared/ui/Avatar'
import { Button } from '@/shared/ui/Button'
import { RoleBadge } from '@/shared/ui/RoleBadge'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import type { Position } from '../model/orgTypes'
import { positionTitle } from '../viewModel/orgDisplay'

interface BoardBlockProps {
  board: Position[]
  loading: boolean
  error: unknown
  onRevoke: (position: Position) => void
}

function BoardTile({ position, onRevoke }: { position: Position; onRevoke: (position: Position) => void }) {
  return (
    <li className="flex flex-col gap-3 rounded-xl border p-4">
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

/** Ban chủ nhiệm của nhiệm kỳ đang chạy, đặt dưới banner trang Cơ cấu (FR-ORG-07). */
export function BoardBlock({ board, loading, error, onRevoke }: BoardBlockProps) {
  return (
    <section aria-label="Ban chủ nhiệm" className="rounded-2xl border bg-card p-4 text-card-foreground shadow-sm sm:p-5">
      <h2 className="mb-3 text-base font-bold">Ban chủ nhiệm</h2>
      {loading && (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3" role="status" aria-label="Đang tải ban chủ nhiệm">
          {[0, 1].map((item) => (
            <Skeleton key={item} className="h-20 rounded-xl" />
          ))}
        </div>
      )}
      {Boolean(error) && <ErrorState error={error} />}
      {!loading && !error && board.length === 0 && <p className="text-sm text-muted-foreground">Chưa gán ban chủ nhiệm.</p>}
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
