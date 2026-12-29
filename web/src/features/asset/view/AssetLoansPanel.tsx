import { PackageOpen, SearchX } from 'lucide-react'
import { getErrorMessage } from '@/api/apiError'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { FilterBar, FilterSection, FilterSelect } from '@/shared/ui/FilterMenu'
import { FilterChip, Pagination } from '@/shared/ui/ListControls'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { blockerText, LOAN_KIND_FILTERS, LOAN_STATUS_DISPLAY, LOAN_STATUS_FILTERS, REJECT_NOT_ENOUGH } from '../viewModel/assetDisplay'
import { useLoanActionsViewModel, type useAssetLoansViewModel } from '../viewModel/useAssetLoanViewModels'
import { LoanCard } from './LoanCard'
import { ReturnLoanDialog } from './ReturnLoanDialog'

type LoansViewModel = ReturnType<typeof useAssetLoansViewModel>

function Filters({ vm }: { vm: LoansViewModel }) {
  const assetLabel = vm.assetOptions.find((option) => option.value === vm.assetId)?.label
  const kindLabel = LOAN_KIND_FILTERS.find((option) => option.value === vm.kind)?.label
  return (
    <FilterBar
      className="mb-4"
      active={[
        ...(vm.status ? [{ key: 'status', label: LOAN_STATUS_DISPLAY[vm.status].label, onRemove: () => vm.status && vm.toggleStatus(vm.status) }] : []),
        ...(vm.assetId ? [{ key: 'asset', label: assetLabel ?? 'Tài sản', onRemove: () => vm.setAssetId('') }] : []),
        ...(vm.kind ? [{ key: 'kind', label: kindLabel ?? 'Loại mượn', onRemove: () => vm.kind && vm.toggleKind(vm.kind) }] : []),
        ...(vm.overdue ? [{ key: 'overdue', label: 'Quá hạn', onRemove: vm.toggleOverdue }] : []),
        ...(vm.mine ? [{ key: 'mine', label: 'Của tôi', onRemove: vm.toggleMine }] : []),
      ]}
      onClear={vm.clearFilters}
    >
      <FilterSection title="Trạng thái">
        {LOAN_STATUS_FILTERS.map((status) => (
          <FilterChip key={status} label={LOAN_STATUS_DISPLAY[status].label} selected={vm.status === status} onToggle={() => vm.toggleStatus(status)} />
        ))}
      </FilterSection>
      <FilterSelect label="Tài sản" value={vm.assetId} onValueChange={vm.setAssetId}>
        <option value="">Tất cả</option>
        {vm.assetOptions.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </FilterSelect>
      <FilterSection title="Loại mượn">
        {LOAN_KIND_FILTERS.map((option) => (
          <FilterChip key={option.value} label={option.label} selected={vm.kind === option.value} onToggle={() => vm.toggleKind(option.value)} />
        ))}
      </FilterSection>
      <FilterSection title="Khác">
        <FilterChip label="Quá hạn" selected={vm.overdue} onToggle={vm.toggleOverdue} />
        {vm.canManage && <FilterChip label="Của tôi" selected={vm.mine} onToggle={vm.toggleMine} />}
      </FilterSection>
    </FilterBar>
  )
}

/** FR-AST-02, 03: lượt mượn dạng thẻ đủ thông tin; chờ duyệt theo thứ tự ưu tiên, rồi quá hạn, đang mượn. */
export function AssetLoansPanel({ vm }: { vm: LoansViewModel }) {
  const actions = useLoanActionsViewModel()
  const card = (loan: (typeof vm.rows)[number]) => (
    <LoanCard
      loan={loan}
      focused={loan.id === vm.focusedId}
      approving={actions.approvingId === loan.id}
      onApprove={actions.approve}
      onReject={actions.setRejecting}
      onReceive={actions.setReturning}
      onWithdraw={actions.setWithdrawing}
    />
  )
  return (
    <div>
      <Filters vm={vm} />
      {vm.pinned && (
        <section aria-label="Lượt mượn đang xem" className="mb-4 space-y-2">
          <div className="flex items-center justify-between gap-2">
            <p className="text-sm font-semibold text-muted-foreground">Lượt mượn từ thông báo</p>
            <Button size="sm" variant="ghost" onClick={vm.clearFocus}>
              Bỏ chọn
            </Button>
          </div>
          {card(vm.pinned)}
        </section>
      )}
      {vm.pinnedError !== null && (
        <div role="alert" className="mb-4 flex flex-wrap items-center gap-2 text-sm text-destructive">
          <span>Không mở được lượt mượn từ thông báo. {getErrorMessage(vm.pinnedError)}</span>
          <Button size="sm" variant="outline" onClick={vm.clearFocus}>
            Bỏ chọn
          </Button>
        </div>
      )}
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
          <ul className="space-y-3" aria-label="Lượt mượn">
            {vm.rows.map((loan) => (
              <li key={loan.id}>{card(loan)}</li>
            ))}
          </ul>
          <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} className="mt-4" />
        </>
      )}
      <ConfirmDialog
        open={actions.confirming !== null}
        onOpenChange={(open) => !open && actions.closeConfirm()}
        title="Duyệt trước lượt ưu tiên hơn?"
        description="Các lượt sau được ưu tiên hơn (mượn cho chương trình, ngày mượn sớm hơn hoặc gửi trước) sẽ không còn đủ món nếu duyệt lượt này."
        confirmLabel="Vẫn duyệt"
        pending={actions.confirmPending}
        onConfirm={actions.confirmApprove}
      >
        <ul aria-label="Lượt sẽ thiếu món" className="list-disc space-y-1 pl-5 text-sm [overflow-wrap:anywhere]">
          {actions.confirming?.approveConflicts.map((blocker) => (
            <li key={blocker.id}>{blockerText(blocker)}</li>
          ))}
        </ul>
      </ConfirmDialog>
      <ConfirmDialog
        open={actions.withdrawing !== null}
        onOpenChange={(open) => !open && actions.setWithdrawing(null)}
        title="Rút yêu cầu mượn"
        description={actions.withdrawing ? `Yêu cầu mượn ${actions.withdrawing.quantity} ${actions.withdrawing.asset.name} sẽ chuyển sang Đã rút. Muốn mượn lại thì gửi yêu cầu mới.` : undefined}
        confirmLabel="Rút yêu cầu"
        confirmVariant="destructive"
        pending={actions.withdrawPending}
        onConfirm={actions.confirmWithdraw}
      />
      <ReasonDialog
        open={actions.rejecting !== null}
        onOpenChange={(open) => !open && actions.setRejecting(null)}
        title="Từ chối yêu cầu mượn"
        description={actions.rejecting ? `${actions.rejecting.borrower.fullName} sẽ nhận được lý do.` : undefined}
        initialReason={actions.rejecting?.priority && !actions.rejecting.priority.enough ? REJECT_NOT_ENOUGH : ''}
        confirmLabel="Từ chối"
        pending={actions.rejectPending}
        onConfirm={actions.reject}
      />
      <ReturnLoanDialog loan={actions.returning} open={actions.returning !== null} onOpenChange={(open) => !open && actions.setReturning(null)} onReturned={() => actions.setReturning(null)} />
    </div>
  )
}
