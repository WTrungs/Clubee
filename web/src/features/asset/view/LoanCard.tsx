import { Check, PackageCheck, TriangleAlert, Undo2, X } from 'lucide-react'
import { useEffect, useRef, type ReactNode } from 'react'
import { Link } from 'react-router'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { cn } from '@/shared/lib/cn'
import { AttentionDot } from '@/shared/ui/AttentionDot'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import type { AssetLoan } from '../model/assetTypes'
import { approveLabel, blockerText, loanBadge, loanProgramText, returnedText } from '../viewModel/assetDisplay'

function Field({ label, children, wide = false }: { label: string; children: ReactNode; wide?: boolean }) {
  return (
    <div className={cn('min-w-0', wide && 'sm:col-span-2')}>
      <dt className="text-xs font-semibold text-muted-foreground">{label}</dt>
      <dd className="[overflow-wrap:anywhere]">{children}</dd>
    </div>
  )
}

interface LoanCardProps {
  loan: AssetLoan
  focused: boolean
  approving: boolean
  onApprove: (loan: AssetLoan) => void
  onReject: (loan: AssetLoan) => void
  onReceive: (loan: AssetLoan) => void
  onWithdraw: (loan: AssetLoan) => void
}

export function LoanCard({ loan, focused, approving, onApprove, onReject, onReceive, onWithdraw }: LoanCardProps) {
  const ref = useRef<HTMLElement>(null)
  useEffect(() => {
    if (focused) ref.current?.scrollIntoView({ block: 'center' })
  }, [focused])
  const badge = loanBadge(loan)
  const can = (action: AssetLoan['allowedActions'][number]) => loan.allowedActions.includes(action)
  const decidedLabel = loan.status === 'REJECTED' ? 'Từ chối' : loan.decidedAt !== null && loan.decidedAt.slice(0, 10) < loan.borrowOn ? 'Duyệt, giữ món' : 'Duyệt và giao'
  return (
    <article
      ref={ref}
      aria-label={`${loan.quantity} ${loan.asset.name} của ${loan.borrower.fullName}`}
      aria-current={focused || undefined}
      className={cn('space-y-3 rounded-2xl border bg-card p-4 shadow-sm transition-shadow duration-200', focused && 'ring-2 ring-primary')}
    >
      <div className="flex flex-col gap-2 sm:flex-row sm:items-start">
        <div className="flex min-w-0 flex-1 items-start gap-1.5">
          <h3 className="min-w-0 font-semibold [overflow-wrap:anywhere]">
            {loan.quantity} {loan.asset.name}
          </h3>
          {loan.actionRequired && <AttentionDot className="mt-2" />}
        </div>
        <div className="flex flex-wrap gap-1.5">
          {loan.priority && (
            <Badge tone="neutral">
              Ưu tiên {loan.priority.rank}/{loan.priority.total}
            </Badge>
          )}
          {loan.priority && !loan.priority.enough && <Badge tone="danger">Không đủ</Badge>}
          <Badge tone={badge.tone}>{badge.label}</Badge>
        </div>
      </div>
      <dl className="grid grid-cols-1 gap-3 text-sm sm:grid-cols-2">
        <Field label="Người mượn">
          {loan.borrower.fullName}
          {loan.borrowerDepartment && <span className="text-muted-foreground"> - Ban {loan.borrowerDepartment}</span>}
        </Field>
        <Field label="Mượn cho">{loanProgramText(loan.program)}</Field>
        <Field label="Mục đích" wide>
          {loan.purpose}
        </Field>
        <Field label="Thời gian">
          {formatDate(loan.borrowOn)} đến {formatDate(loan.dueOn)}
        </Field>
        <Field label="Gửi yêu cầu">{formatDateTime(loan.requestedAt)}</Field>
        {loan.decidedBy && loan.decidedAt && (
          <Field label={decidedLabel}>
            {loan.decidedBy.fullName} - {formatDateTime(loan.decidedAt)}
          </Field>
        )}
        {loan.withdrawnAt && <Field label="Rút yêu cầu">{formatDateTime(loan.withdrawnAt)}</Field>}
        {loan.returnedAt && loan.returnedBy && (
          <Field label="Nhận trả">
            {loan.returnedBy.fullName} - {formatDateTime(loan.returnedAt)}
            <span className="block text-muted-foreground">{returnedText(loan.returned)}</span>
          </Field>
        )}
      </dl>
      {loan.awaitingPickup && <p className="rounded-xl bg-status-info-soft p-3 text-sm text-status-info">Đã duyệt, chờ nhận từ ngày {formatDate(loan.borrowOn)}. Món được giữ cho khoảng ngày này.</p>}
      {loan.rejectReason && <p className="rounded-xl bg-muted p-3 text-sm [overflow-wrap:anywhere]">Lý do từ chối: {loan.rejectReason}</p>}
      {loan.returnNote && <p className="rounded-xl bg-status-warning-soft p-3 text-sm text-status-warning [overflow-wrap:anywhere]">{loan.returnNote}</p>}
      {loan.overdue && <p className="rounded-xl bg-status-danger-soft p-3 text-sm text-status-danger">Đã quá hạn trả ngày {formatDate(loan.dueOn)}.</p>}
      {loan.priority && !loan.priority.enough && (
        <div className="rounded-xl bg-status-danger-soft p-3 text-sm text-status-danger">
          <p className="flex items-center gap-1.5 font-semibold">
            <TriangleAlert aria-hidden className="size-4 shrink-0" />
            Không đủ món trong khoảng ngày này
          </p>
          <ul aria-label="Lượt đang giữ món" className="mt-1.5 list-disc space-y-0.5 pl-5 [overflow-wrap:anywhere]">
            {loan.priority.blockers.map((blocker) => (
              <li key={blocker.id}>{blockerText(blocker)}</li>
            ))}
          </ul>
        </div>
      )}
      {loan.incidentCount > 0 && (
        <Link to="?tab=incidents" preventScrollReset className="inline-block text-sm font-semibold text-primary underline-offset-4 hover:underline">
          Xem {loan.incidentCount} sự cố của lượt này
        </Link>
      )}
      {(can('APPROVE') || can('REJECT') || can('RECEIVE_RETURN') || can('WITHDRAW')) && (
        <div className="flex flex-col-reverse gap-2 border-t pt-3 sm:flex-row sm:justify-end">
          {can('WITHDRAW') && (
            <Button size="sm" variant="outline" onClick={() => onWithdraw(loan)}>
              <Undo2 aria-hidden />
              Rút yêu cầu
            </Button>
          )}
          {can('REJECT') && (
            <Button size="sm" variant="outline" onClick={() => onReject(loan)}>
              <X aria-hidden />
              Từ chối
            </Button>
          )}
          {can('APPROVE') && (
            <Button size="sm" onClick={() => onApprove(loan)} loading={approving}>
              <Check aria-hidden />
              {approveLabel(loan)}
            </Button>
          )}
          {can('RECEIVE_RETURN') && (
            <Button size="sm" onClick={() => onReceive(loan)}>
              <PackageCheck aria-hidden />
              Nhận trả
            </Button>
          )}
        </div>
      )}
    </article>
  )
}
