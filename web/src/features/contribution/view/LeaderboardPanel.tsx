import { Trophy } from 'lucide-react'
import { ReportPeriodPicker } from '@/features/report/view/ReportPeriodPicker'
import { formatPoints } from '@/shared/lib/contributionRules'
import { cn } from '@/shared/lib/cn'
import { Badge } from '@/shared/ui/Badge'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { LeaderboardRow } from '../model/contributionTypes'
import { useLeaderboardViewModel } from '../viewModel/useContributionViewModels'

/** Vòng tô màu cho ba hạng đầu; số hạng luôn hiện nên không chỉ dựa vào màu. */
const PODIUM_TONES = ['bg-status-warning-soft text-status-warning', 'bg-status-neutral-soft text-status-neutral', 'bg-status-progress-soft text-status-progress']

function Row({ row }: { row: LeaderboardRow }) {
  return (
    <li className={cn('flex items-center gap-3 px-4 py-3', row.isMe && 'bg-primary/5')}>
      <span
        className={cn(
          'inline-flex size-8 shrink-0 items-center justify-center rounded-full text-sm font-bold tabular-nums',
          row.rank <= 3 ? PODIUM_TONES[row.rank - 1] : 'text-muted-foreground',
        )}
      >
        <span className="sr-only">Hạng </span>
        {row.rank}
      </span>
      <span className="min-w-0 flex-1">
        <span className="flex flex-wrap items-center gap-1.5 font-semibold [overflow-wrap:anywhere]">
          {row.person.fullName}
          {row.isMe && <Badge tone="info">Bạn</Badge>}
        </span>
        <span className="block text-xs text-muted-foreground">{row.departmentName ? `Ban ${row.departmentName}` : 'Chưa có ban'}</span>
      </span>
      <span className={cn('shrink-0 text-lg font-bold tabular-nums', row.total < 0 && 'text-status-danger')}>{formatPoints(row.total)}</span>
    </li>
  )
}

/** FR-KPI-05: bảng xếp hạng toàn CLB theo kỳ; đồng điểm thì đồng hạng. */
export function LeaderboardPanel({ active }: { active: boolean }) {
  const vm = useLeaderboardViewModel(active)
  const board = vm.board
  return (
    <div className="space-y-5">
      <ReportPeriodPicker params={vm.period.params} loading={vm.period.loading} />
      {vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.retry} />
      ) : !board ? (
        <div role="status" aria-label="Đang tải bảng xếp hạng">
          <Skeleton className="h-64 w-full rounded-2xl" />
        </div>
      ) : board.rows.length === 0 ? (
        <EmptyState icon={Trophy} title="Chưa có ai trong bảng xếp hạng" />
      ) : (
        <>
          {board.me && !board.rows.some((row) => row.isMe) && (
            <p className="rounded-xl bg-muted p-3 text-sm">
              Bạn đứng hạng {board.me.rank} với {formatPoints(board.me.total)} điểm.
            </p>
          )}
          <ol className="divide-y overflow-hidden rounded-2xl border bg-card shadow-sm" aria-label="Bảng xếp hạng">
            {board.rows.map((row) => (
              <Row key={row.person.id} row={row} />
            ))}
          </ol>
        </>
      )}
    </div>
  )
}
