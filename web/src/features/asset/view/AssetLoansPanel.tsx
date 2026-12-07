import { PackageOpen, SearchX } from 'lucide-react'
import { formatDate } from '@/shared/format/formatDate'
import { Badge } from '@/shared/ui/Badge'
import { FilterBar, FilterSection } from '@/shared/ui/FilterMenu'
import { FilterChip, Pagination } from '@/shared/ui/ListControls'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { LOAN_STATUS_DISPLAY, LOAN_STATUS_FILTERS, loanBadge } from '../viewModel/assetDisplay'
import type { useAssetLoansViewModel } from '../viewModel/useAssetLoanViewModels'
import { LoanDetailSheet } from './LoanDetailSheet'

type LoansViewModel = ReturnType<typeof useAssetLoansViewModel>

/** FR-AST-02, 03: lượt mượn; chờ duyệt và quá hạn đứng đầu. */
export function AssetLoansPanel({ vm }: { vm: LoansViewModel }) {
  return (
    <div>
      <FilterBar
        className="mb-4"
        active={[
          ...(vm.status ? [{ key: 'status', label: LOAN_STATUS_DISPLAY[vm.status].label, onRemove: () => vm.status && vm.toggleStatus(vm.status) }] : []),
          ...(vm.overdue ? [{ key: 'overdue', label: 'Quá hạn', onRemove: vm.toggleOverdue }] : []),
          ...(vm.mine ? [{ key: 'mine', label: 'Của tôi', onRemove: vm.toggleMine }] : []),
        ]}
        onClear={() => {
          if (vm.status) vm.toggleStatus(vm.status)
          if (vm.overdue) vm.toggleOverdue()
          if (vm.mine) vm.toggleMine()
        }}
      >
        <FilterSection title="Trạng thái">
          {LOAN_STATUS_FILTERS.map((status) => (
            <FilterChip key={status} label={LOAN_STATUS_DISPLAY[status].label} selected={vm.status === status} onToggle={() => vm.toggleStatus(status)} />
          ))}
        </FilterSection>
        <FilterSection title="Khác">
          <FilterChip label="Quá hạn" selected={vm.overdue} onToggle={vm.toggleOverdue} />
          {vm.canManage && <FilterChip label="Của tôi" selected={vm.mine} onToggle={vm.toggleMine} />}
        </FilterSection>
      </FilterBar>
      {vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.retry} />
      ) : vm.loading ? (
        <div role="status" aria-label="Đang tải lượt mượn">
          <Skeleton className="h-48 w-full rounded-2xl" />
        </div>
      ) : vm.rows.length === 0 ? (
        vm.filtered ? (
          <EmptyState icon={SearchX} title="Không có lượt mượn phù hợp" />
        ) : (
          <EmptyState icon={PackageOpen} title="Chưa có lượt mượn nào" />
        )
      ) : (
        <>
          <ul className="space-y-2" aria-label="Lượt mượn">
            {vm.rows.map((loan) => {
              const badge = loanBadge(loan)
              return (
                <li key={loan.id}>
                  <button
                    type="button"
                    onClick={() => vm.open(loan.id)}
                    className="flex w-full flex-col gap-1.5 rounded-2xl border bg-card p-4 text-left shadow-sm transition-[border-color,box-shadow] duration-200 hover:border-primary/40 hover:shadow-md sm:flex-row sm:items-center sm:gap-4"
                  >
                    <span className="min-w-0 flex-1">
                      <span className="block font-semibold [overflow-wrap:anywhere]">
                        {loan.quantity} {loan.asset.name}
                      </span>
                      <span className="block text-xs text-muted-foreground [overflow-wrap:anywhere]">
                        {loan.borrower.fullName} - {formatDate(loan.borrowOn)} đến {formatDate(loan.dueOn)}
                      </span>
                    </span>
                    <Badge tone={badge.tone} className="self-start sm:self-center">
                      {badge.label}
                    </Badge>
                  </button>
                </li>
              )
            })}
          </ul>
          <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} className="mt-4" />
        </>
      )}
      <LoanDetailSheet loanId={vm.openedId} onClose={vm.close} />
    </div>
  )
}
