import { ReportPeriodPicker } from '@/features/report/view/ReportPeriodPicker'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import { useMyContributionsViewModel } from '../viewModel/useContributionViewModels'
import { ContributionSummaryView } from './ContributionRecords'

/** FR-KPI-04: điểm của tôi theo kỳ. */
export function MyContributionsPanel({ active }: { active: boolean }) {
  const vm = useMyContributionsViewModel(active)
  return (
    <div className="space-y-5">
      <ReportPeriodPicker params={vm.period.params} loading={vm.period.loading} />
      {vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.retry} />
      ) : !vm.summary ? (
        <div role="status" aria-label="Đang tải điểm">
          <Skeleton className="h-48 w-full rounded-2xl" />
        </div>
      ) : (
        <ContributionSummaryView summary={vm.summary} clubId={vm.clubId} />
      )}
    </div>
  )
}
