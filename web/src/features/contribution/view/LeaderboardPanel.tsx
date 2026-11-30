import { Medal, Trophy } from 'lucide-react'
import { ReportPeriodPicker } from '@/features/report/view/ReportPeriodPicker'
import { formatPoints } from '@/shared/lib/contributionRules'
import { cn } from '@/shared/lib/cn'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { LeaderboardRow } from '../model/contributionTypes'
import { useLeaderboardViewModel } from '../viewModel/useContributionViewModels'

const MEDAL_TONES = ['text-status-warning', 'text-status-neutral', 'text-status-progress']

function Row({ row }: { row: LeaderboardRow }) {
  return (
    <li className={cn('flex items-center gap-3 p-4', row.isMe && 'bg-primary/5')}>
      <span className="flex w-10 shrink-0 items-center justify-center text-base font-bold tabular-nums">
        {row.rank <= 3 ? <Medal aria-label={`Hạng ${row.rank}`} className={cn('size-6', MEDAL_TONES[row.rank - 1])} /> : row.rank}
      </span>
      <span className="min-w-0 flex-1">
        <span className="block font-semibold [overflow-wrap:anywhere]">
          {row.person.fullName}
          {row.isMe && <span className="ml-1.5 text-xs font-semibold text-primary">(bạn)</span>}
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
      {vm.canConfigure && <p className="text-sm text-muted-foreground">Ban chủ nhiệm luôn xem được bảng này; thành viên chỉ thấy khi bật Bảng xếp hạng ở Tham số CLB.</p>}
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
