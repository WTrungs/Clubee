import { Check, PackageCheck, X } from 'lucide-react'
import type { ReactNode } from 'react'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import { loanBadge, returnedText } from '../viewModel/assetDisplay'
import { useLoanDetailViewModel } from '../viewModel/useAssetLoanViewModels'
import { ReturnLoanDialog } from './ReturnLoanDialog'

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="min-w-0">
      <dt className="text-xs font-semibold text-muted-foreground">{label}</dt>
      <dd className="[overflow-wrap:anywhere]">{children}</dd>
    </div>
  )
}

/** FR-AST-03: chi tiết lượt mượn; người quản lý duyệt và giao, từ chối hoặc nhận trả. */
export function LoanDetailSheet({ loanId, onClose }: { loanId: string | null; onClose: () => void }) {
  const vm = useLoanDetailViewModel(loanId)
  const loan = vm.loan
  const badge = loan ? loanBadge(loan) : null
  return (
    <Sheet open={loanId !== null} onOpenChange={(open) => !open && onClose()}>
      <SheetContent
        title={loan ? `Mượn ${loan.asset.name}` : 'Lượt mượn'}
        description={loan ? `${loan.borrower.fullName} · ${loan.quantity} chiếc` : undefined}
        footer={
          loan &&
          (vm.canApprove || vm.canReceive) && (
            <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
              {vm.canReject && (
                <Button variant="outline" onClick={() => vm.setRejecting(true)}>
                  <X aria-hidden />
                  Từ chối
                </Button>
              )}
              {vm.canApprove && (
                <Button onClick={vm.approve} loading={vm.approving}>
                  <Check aria-hidden />
                  Duyệt và giao
                </Button>
              )}
              {vm.canReceive && (
                <Button onClick={() => vm.setReturning(true)}>
                  <PackageCheck aria-hidden />
                  Nhận trả
                </Button>
              )}
            </div>
          )
        }
      >
        {vm.error ? (
          <ErrorState error={vm.error} onRetry={vm.retry} className="m-5" />
        ) : vm.loading || !loan || !badge ? (
          <div className="space-y-3 p-5" role="status" aria-label="Đang tải lượt mượn">
            <Skeleton className="h-6 w-1/2" />
            <Skeleton className="h-24 w-full rounded-xl" />
          </div>
        ) : (
          <div className="space-y-4 p-5">
            <Badge tone={badge.tone} dot>
              {badge.label}
            </Badge>
            <dl className="grid grid-cols-1 gap-4 text-sm sm:grid-cols-2">
              <Field label="Mục đích">{loan.purpose}</Field>
              <Field label="Thời gian">
                {formatDate(loan.borrowOn)} đến {formatDate(loan.dueOn)}
              </Field>
              <Field label="Gửi yêu cầu">{formatDateTime(loan.requestedAt)}</Field>
              {loan.decidedBy && loan.decidedAt && (
                <Field label={loan.status === 'REJECTED' ? 'Từ chối' : 'Duyệt và giao'}>
                  {loan.decidedBy.fullName} · {formatDateTime(loan.decidedAt)}
                </Field>
              )}
              {loan.returnedAt && loan.returnedBy && (
                <Field label="Nhận trả">
                  {loan.returnedBy.fullName} · {formatDateTime(loan.returnedAt)}
                  <span className="block text-muted-foreground">{returnedText(loan.returned)}</span>
                </Field>
              )}
            </dl>
            {loan.rejectReason && <p className="rounded-xl bg-muted p-3 text-sm [overflow-wrap:anywhere]">Lý do từ chối: {loan.rejectReason}</p>}
            {loan.returnNote && <p className="rounded-xl bg-status-warning-soft p-3 text-sm text-status-warning [overflow-wrap:anywhere]">{loan.returnNote}</p>}
            {loan.overdue && <p className="rounded-xl bg-status-danger-soft p-3 text-sm text-status-danger">Đã quá hạn trả ngày {formatDate(loan.dueOn)}.</p>}
          </div>
        )}
      </SheetContent>
      <ReasonDialog
        open={vm.rejecting}
        onOpenChange={vm.setRejecting}
        title="Từ chối yêu cầu mượn"
        description={loan ? `${loan.borrower.fullName} sẽ nhận được lý do.` : undefined}
        confirmLabel="Từ chối"
        pending={vm.rejectPending}
        onConfirm={vm.reject}
      />
      <ReturnLoanDialog
        loan={loan}
        open={vm.returning}
        onOpenChange={vm.setReturning}
        onReturned={() => vm.setReturning(false)}
      />
    </Sheet>
  )
}
