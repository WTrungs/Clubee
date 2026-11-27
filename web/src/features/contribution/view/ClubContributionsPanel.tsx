import { SlidersHorizontal, UsersRound } from 'lucide-react'
import { useState } from 'react'
import type { PersonRef } from '@/api/commonTypes'
import { ReportPeriodPicker } from '@/features/report/view/ReportPeriodPicker'
import { formatPoints } from '@/shared/lib/contributionRules'
import { cn } from '@/shared/lib/cn'
import { Button } from '@/shared/ui/Button'
import { ExportMenu } from '@/shared/ui/ExportMenu'
import { Pagination, SearchInput } from '@/shared/ui/ListControls'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { ReportPeriodQuery } from '@/features/report/model/reportPeriodTypes'
import { SOURCE_LABELS } from '../viewModel/contributionDisplay'
import { useClubContributionsViewModel, useMemberContributionViewModel } from '../viewModel/useContributionViewModels'
import { AdjustPointsDialog } from './AdjustPointsDialog'
import { ContributionSummaryView } from './ContributionRecords'

function MemberSheet({ person, period, clubId, onClose, onAdjust }: { person: PersonRef | null; period: ReportPeriodQuery; clubId: string; onClose: () => void; onAdjust: (person: PersonRef) => void }) {
  const vm = useMemberContributionViewModel(person, period)
  return (
    <Sheet open={person !== null} onOpenChange={(open) => !open && onClose()}>
      <SheetContent title={person ? `Điểm của ${person.fullName}` : 'Điểm đóng góp'} description={vm.summary?.range.label}>
        <div className="space-y-4 p-5">
          {person && (
            <Button variant="outline" size="sm" onClick={() => onAdjust(person)}>
              <SlidersHorizontal aria-hidden />
              Điều chỉnh điểm
            </Button>
          )}
          {vm.error ? <ErrorState error={vm.error} onRetry={vm.retry} /> : vm.loading || !vm.summary ? <Skeleton className="h-40 w-full rounded-2xl" /> : <ContributionSummaryView summary={vm.summary} clubId={clubId} />}
        </div>
      </SheetContent>
    </Sheet>
  )
}

/** FR-KPI-04: ban chủ nhiệm xem tổng điểm của mọi thành viên trong kỳ; mở một người để xem bản ghi, điều chỉnh (FR-KPI-03). */
export function ClubContributionsPanel({ active }: { active: boolean }) {
  const vm = useClubContributionsViewModel(active)
  const [adjusting, setAdjusting] = useState<PersonRef | null>(null)
  return (
    <div className="space-y-5">
      <ReportPeriodPicker params={vm.period.params} loading={vm.period.loading} />
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <SearchInput label="Tìm thành viên" placeholder="Tìm theo tên…" value={vm.keyword} onValueChange={vm.setKeyword} className="w-full sm:w-72" />
        <ExportMenu onExport={vm.exportReport} pending={vm.exporting} label="Xuất báo cáo đóng góp" />
      </div>
      {vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.retry} />
      ) : vm.loading ? (
        <div role="status" aria-label="Đang tải điểm">
          <Skeleton className="h-64 w-full rounded-2xl" />
        </div>
      ) : vm.rows.length === 0 ? (
        <EmptyState icon={UsersRound} title="Không có thành viên phù hợp" />
      ) : (
        <>
          <ul className="divide-y overflow-hidden rounded-2xl border bg-card shadow-sm" aria-label="Điểm theo thành viên">
            {vm.rows.map((row) => (
              <li key={row.person.id}>
                <button type="button" onClick={() => vm.open(row.person)} className="flex w-full items-center gap-3 p-4 text-left transition-colors hover:bg-muted/50">
                  <span className="min-w-0 flex-1">
                    <span className="block font-semibold [overflow-wrap:anywhere]">{row.person.fullName}</span>
                    <span className="block text-xs text-muted-foreground [overflow-wrap:anywhere]">
                      {row.departmentName ? `Ban ${row.departmentName}` : 'Chưa có ban'}
                      {row.bySource.length > 0 && ` · ${row.bySource.map((item) => `${SOURCE_LABELS[item.source]} ${formatPoints(item.points)}`).join(', ')}`}
                    </span>
                  </span>
                  <span className={cn('shrink-0 text-lg font-bold tabular-nums', row.total < 0 && 'text-status-danger')}>{formatPoints(row.total)}</span>
                </button>
              </li>
            ))}
          </ul>
          <Pagination page={vm.page} totalPages={vm.totalPages} totalElements={vm.totalElements} pageSize={vm.pageSize} onPageChange={vm.setPage} />
        </>
      )}
      <MemberSheet person={vm.opened} period={vm.period.query} clubId={vm.clubId} onClose={vm.close} onAdjust={setAdjusting} />
      <AdjustPointsDialog person={adjusting} open={adjusting !== null} onOpenChange={(open) => !open && setAdjusting(null)} />
    </div>
  )
}
