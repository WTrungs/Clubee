import { Ban, BookCheck, Check, FileText, RefreshCw, Scale, Undo2, X } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { useQueryUpdater } from '@/shared/hooks/useQueryState'
import { useChainedReturnState, useGoBack } from '@/shared/hooks/useReturnNavigation'
import type { FileRef } from '@/api/commonTypes'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { formatMoney } from '@/shared/format/formatMoney'
import { formatFileSize } from '@/shared/lib/validateUploadFile'
import { BackButton } from '@/shared/ui/BackButton'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import type { TransactionDetail, TransactionRef, TransactionTransitionAction } from '../model/financeTypes'
import { financeCategoryLabel, transactionActionLabel, transactionTypeLabel } from '../viewModel/financeDisplay'
import { useTransactionActionsViewModel, type TransactionActionsViewModel } from '../viewModel/useTransactionActionsViewModel'
import { transactionPath } from '../viewModel/financePaths'
import { useCanViewAdvances, useTransactionDetail } from '../viewModel/useTransactionDetail'
import { AdjustmentSheet } from './AdjustmentSheet'
import { AdvanceDetailSheet } from './AdvanceDetailSheet'
import { AmountText, TransactionStatusBadge } from './FinanceMeta'
import { PostExpenseDialog } from './PostExpenseDialog'

function DetailRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="min-w-0">
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="mt-0.5 text-sm font-medium break-words">{children}</dd>
    </div>
  )
}

const dateLabel = (transaction: TransactionDetail) => {
  if (transaction.type === 'INCOME') return 'Ngày thu'
  if (transaction.type === 'EXPENSE') return 'Ngày chi'
  return 'Ngày ghi sổ'
}

const creatorLabel = (transaction: TransactionDetail) => {
  if (transaction.type === 'EXPENSE') return 'Người đề xuất'
  if (transaction.type === 'TRANSFER') return 'Người quyết toán'
  return 'Người ghi'
}

const actionIcon: Record<TransactionTransitionAction, ReactNode> = {
  APPROVE: <Check aria-hidden />,
  POST: <BookCheck aria-hidden />,
  REJECT: <X aria-hidden />,
  WITHDRAW: <Undo2 aria-hidden />,
  CANCEL: <Ban aria-hidden />,
}

/** Số dư trước và sau khi duyệt một điều chỉnh giảm quỹ (BR-FIN-08). */
function BalancePreview({ amount, actions }: { amount: number; actions: TransactionActionsViewModel }) {
  const balance = actions.currentBalance
  if (actions.balanceError) {
    return (
      <div role="alert" className="flex flex-col gap-2 rounded-xl border border-destructive/30 bg-status-danger-soft p-3 text-sm sm:flex-row sm:items-center">
        <p className="flex-1 text-status-danger">Không tải được số dư hiện tại: {actions.balanceError}</p>
        <Button variant="outline" size="sm" onClick={actions.retryBalance} className="self-start sm:self-auto">
          <RefreshCw aria-hidden />
          Thử lại
        </Button>
      </div>
    )
  }
  return (
    <>
      <dl className="grid grid-cols-1 gap-3 rounded-xl border bg-muted/40 p-3 text-sm sm:grid-cols-2">
        <DetailRow label="Số dư hiện tại">{balance === null ? 'Đang tải…' : formatMoney(balance)}</DetailRow>
        <DetailRow label="Sau khi ghi sổ">{balance === null ? '—' : formatMoney(balance - amount)}</DetailRow>
      </dl>
      {balance !== null && balance < amount && (
        <p role="alert" className="mt-3 text-sm font-medium text-destructive">
          Quỹ không đủ tiền cho khoản này. Ghi khoản thu trước rồi mới ghi sổ.
        </p>
      )}
    </>
  )
}

function ActionDialogs({ data, actions }: { data: TransactionDetail; actions: TransactionActionsViewModel }) {
  const close = (open: boolean) => !open && actions.closeDialog()
  const adjustment = data.type === 'ADJUSTMENT'
  return (
    <>
      <ReasonDialog
        open={actions.dialog === 'REJECT'}
        onOpenChange={close}
        title={adjustment ? 'Từ chối điều chỉnh' : 'Từ chối khoản chi'}
        description={adjustment ? 'Thủ quỹ tạo điều chỉnh sẽ nhận thông báo kèm lý do.' : 'Người đề xuất sẽ nhận thông báo kèm lý do.'}
        label="Lý do từ chối"
        confirmLabel="Từ chối"
        confirmVariant="destructive"
        pending={actions.pending}
        onConfirm={(reason) => actions.confirm(reason)}
      />
      <ReasonDialog
        open={actions.dialog === 'CANCEL'}
        onOpenChange={close}
        title="Hủy khoản chi"
        description="Khoản chi đã duyệt sẽ không được chi nữa và không khôi phục được. Người đề xuất, người duyệt và Thủ quỹ nhận thông báo kèm lý do."
        label="Lý do hủy"
        confirmLabel="Hủy khoản chi"
        dismissLabel="Giữ khoản chi"
        confirmVariant="destructive"
        pending={actions.pending}
        onConfirm={(reason) => actions.confirm(reason)}
      />
      <ConfirmDialog
        open={actions.dialog === 'WITHDRAW'}
        onOpenChange={close}
        title={adjustment ? 'Rút điều chỉnh' : 'Rút đề xuất'}
        description={
          adjustment
            ? 'Điều chỉnh này sẽ không còn chờ duyệt. Muốn điều chỉnh lại thì tạo điều chỉnh mới.'
            : 'Khoản này sẽ không còn chờ duyệt. Muốn chi lại thì gửi đề xuất mới.'
        }
        confirmLabel={adjustment ? 'Rút điều chỉnh' : 'Rút đề xuất'}
        pending={actions.pending}
        onConfirm={() => actions.confirm()}
      />
      <ConfirmDialog
        open={actions.dialog === 'APPROVE' && adjustment}
        onOpenChange={close}
        title="Duyệt điều chỉnh giảm quỹ"
        description="Duyệt xong điều chỉnh được ghi sổ ngay: số dư giảm và không sửa được, sai thì phải tạo điều chỉnh khác."
        confirmLabel="Duyệt"
        pending={actions.pending}
        onConfirm={() => actions.confirm()}
      >
        <BalancePreview amount={data.amount} actions={actions} />
      </ConfirmDialog>
    </>
  )
}

/** Giao dịch liên quan (gốc hoặc điều chỉnh); bấm để mở trang của giao dịch đó. */
function RelatedTransaction({ item, onOpen, disabled }: { item: TransactionRef; onOpen: (id: string) => void; disabled: boolean }) {
  return (
    <button
      type="button"
      onClick={() => onOpen(item.id)}
      disabled={disabled}
      className="flex w-full cursor-pointer items-start gap-3 rounded-lg border bg-card px-3 py-2 text-left text-sm transition-colors duration-200 hover:bg-muted disabled:cursor-not-allowed disabled:opacity-60"
    >
      <span className="min-w-0 flex-1">
        <span className="block font-medium break-words">{item.description}</span>
        <span className="mt-1 block">
          <TransactionStatusBadge status={item.status} />
        </span>
      </span>
      <AmountText amount={item.amount} flow={item.flow} className="shrink-0 text-right" />
    </button>
  )
}

function FileGroup({ title, files, empty }: { title: string; files: FileRef[]; empty: string }) {
  return (
    <section aria-label={title} className="space-y-2">
      <h2 className="text-sm font-semibold">{title}</h2>
      {files.length === 0 ? (
        <p className="text-sm text-muted-foreground">{empty}</p>
      ) : (
        <ul className="space-y-1.5">
          {files.map((file) => (
            <li key={file.id} className="flex items-center gap-2 rounded-lg border bg-card px-3 py-2 text-sm">
              <FileText aria-hidden className="size-4 shrink-0 text-muted-foreground" />
              <span className="min-w-0 flex-1 truncate">{file.name}</span>
              <span className="shrink-0 text-xs text-muted-foreground tabular-nums">{formatFileSize(file.size)}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

interface DetailBodyProps {
  clubId: string
  transactionId: string
  fundId: string | null
  onOpenTransaction: (id: string) => void
  onOpenAdvance?: (id: string) => void
  onBack: () => void
}

function DetailBody({ clubId, transactionId, fundId, onOpenTransaction, onOpenAdvance, onBack }: DetailBodyProps) {
  const detail = useTransactionDetail(clubId, transactionId, fundId)
  // Lần hỏi lại bị từ chối thì không hiện nội dung cũ (BR-SEC-02).
  const data = detail.isSuccess ? detail.data : undefined
  const actions = useTransactionActionsViewModel(clubId, data)
  const [adjustOpen, setAdjustOpen] = useState(false)
  const [postPending, setPostPending] = useState(false)
  const busy = actions.pending || postPending
  const samePerson = data?.approver && data.poster && data.approver.id === data.poster.id
  const canAdjust = data?.allowedActions.includes('ADJUST') ?? false
  const canViewAdvance = useCanViewAdvances(clubId, data?.advanceId ? data.fundId : null)
  return (
    <div>
      <BackButton onClick={onBack} disabled={busy} className="mb-3" />
      {detail.isPending && (
        <div className="space-y-3" role="status" aria-label="Đang tải giao dịch">
          <Skeleton className="h-9 w-48" />
          <Skeleton className="h-24 w-full rounded-2xl" />
          <Skeleton className="h-40 w-full rounded-2xl" />
        </div>
      )}
      {detail.isError && <ErrorState error={detail.error} onRetry={() => void detail.refetch()} />}
      {data && (
        <>
          <PageHeader
            eyebrow={data.fundName}
            title={transactionTypeLabel[data.type]}
            className="mb-5"
            actions={
              (actions.actions.length > 0 || canAdjust) && (
                <div className="flex w-full flex-col gap-2 sm:w-auto sm:flex-row sm:flex-wrap sm:justify-end">
                  {canAdjust && (
                    <Button variant="outline" onClick={() => setAdjustOpen(true)} disabled={busy}>
                      <Scale aria-hidden />
                      Tạo điều chỉnh
                    </Button>
                  )}
                  {actions.actions.map((action) => (
                    <Button
                      key={action}
                      variant={action === 'APPROVE' || action === 'POST' ? 'primary' : 'outline'}
                      loading={actions.pendingAction === action && actions.dialog === null}
                      disabled={actions.pending || postPending}
                      onClick={() => actions.request(action)}
                      className={action === 'REJECT' || action === 'CANCEL' ? 'text-destructive' : undefined}
                    >
                      {actionIcon[action]}
                      {transactionActionLabel[action]}
                    </Button>
                  ))}
                </div>
              )
            }
          />
          <ConflictBanner show={actions.conflict} onReload={actions.reloadAfterConflict} message="Khoản này vừa được người khác xử lý. Tải lại để xem trạng thái mới nhất." />
          <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_20rem] lg:items-start">
            <div className="min-w-0 space-y-6">
              <section aria-label="Số tiền và mô tả" className="rounded-2xl border bg-card p-4 sm:p-5">
                <div className="space-y-2">
                  <div className="flex flex-wrap gap-2">
                    <TransactionStatusBadge status={data.status} />
                    {samePerson && (
                      <Badge tone="warning" title="Một người vừa duyệt vừa ghi sổ khoản này; mọi thành viên xem được để giám sát.">
                        Cùng người duyệt và ghi sổ
                      </Badge>
                    )}
                  </div>
                  <AmountText amount={data.amount} flow={data.flow} className="block text-3xl tracking-tight" />
                  <p className="text-sm leading-relaxed break-words">{data.description}</p>
                </div>
              </section>
              {data.postNote && (
                <div className="rounded-2xl border bg-muted/40 p-4 text-sm">
                  <p className="font-semibold">Ghi chú khi ghi sổ</p>
                  <p className="mt-1 break-words whitespace-pre-line">{data.postNote}</p>
                </div>
              )}

              {data.supplementOf && (
                <section aria-label="Khoản chi gốc" className="space-y-2">
                  <h2 className="text-sm font-semibold">Khoản chi gốc</h2>
                  <p className="text-xs text-muted-foreground">Khoản này là phần chi vượt số đã duyệt của khoản gốc, cần duyệt riêng.</p>
                  <RelatedTransaction item={data.supplementOf} onOpen={onOpenTransaction} disabled={actions.pending} />
                </section>
              )}

              {data.supplements.length > 0 && (
                <section aria-label="Khoản chi bổ sung" className="space-y-2">
                  <h2 className="text-sm font-semibold">Khoản chi bổ sung</h2>
                  <ul className="space-y-1.5">
                    {data.supplements.map((item) => (
                      <li key={item.id}>
                        <RelatedTransaction item={item} onOpen={onOpenTransaction} disabled={actions.pending} />
                      </li>
                    ))}
                  </ul>
                </section>
              )}

              {data.original && (
                <section aria-label="Giao dịch gốc" className="space-y-2">
                  <h2 className="text-sm font-semibold">Giao dịch gốc</h2>
                  <RelatedTransaction item={data.original} onOpen={onOpenTransaction} disabled={actions.pending} />
                </section>
              )}

              {data.adjustments.length > 0 && (
                <section aria-label="Các điều chỉnh" className="space-y-2">
                  <h2 className="text-sm font-semibold">Các điều chỉnh</h2>
                  <ul className="space-y-1.5">
                    {data.adjustments.map((item) => (
                      <li key={item.id}>
                        <RelatedTransaction item={item} onOpen={onOpenTransaction} disabled={actions.pending} />
                      </li>
                    ))}
                  </ul>
                </section>
              )}

              {data.rejectionReason && (
                <div className="rounded-2xl border border-destructive/30 bg-status-danger-soft p-4 text-sm">
                  <p className="font-semibold text-status-danger">Lý do từ chối</p>
                  <p className="mt-1 break-words whitespace-pre-line">{data.rejectionReason}</p>
                </div>
              )}

              {data.cancellationReason && (
                <div className="rounded-2xl border bg-muted/40 p-4 text-sm">
                  <p className="font-semibold">Lý do hủy</p>
                  <p className="mt-1 break-words whitespace-pre-line">{data.cancellationReason}</p>
                </div>
              )}

              {data.type === 'EXPENSE' ? (
                <>
                  <FileGroup title="Báo giá, dự toán" files={data.attachments} empty="Không có báo giá đính kèm." />
                  <FileGroup title="Hóa đơn, chứng từ chi" files={data.receipts} empty={data.supplementOf ? 'Hóa đơn nằm ở khoản chi gốc.' : data.status === 'POSTED' ? 'Không có hóa đơn đính kèm.' : 'Nộp hóa đơn khi ghi sổ.'} />
                </>
              ) : (
                <FileGroup title="Chứng từ" files={data.attachments} empty="Không có chứng từ đính kèm." />
              )}
            </div>
            <section aria-label="Thông tin giao dịch" className="space-y-4 rounded-2xl border bg-card p-4 sm:p-5">
              <h2 className="text-sm font-bold">Thông tin</h2>
              <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-1">
                <DetailRow label="Hạng mục">{financeCategoryLabel[data.category]}</DetailRow>
                <DetailRow label={dateLabel(data)}>{data.occurredOn ? formatDate(data.occurredOn) : data.status === 'CANCELLED' ? 'Không chi (đã hủy)' : 'Chưa ghi sổ'}</DetailRow>
                {data.advanceId && onOpenAdvance && canViewAdvance && (
                  <DetailRow label="Tạm ứng">
                    <button type="button" className="font-semibold text-primary underline-offset-2 hover:underline" onClick={() => data.advanceId && onOpenAdvance(data.advanceId)}>
                      Xem tạm ứng
                    </button>
                  </DetailRow>
                )}
                {data.counterpartFundName &&
                  (data.flow === 'IN' ? <DetailRow label="Chuyển từ">{data.fundName}</DetailRow> : <DetailRow label="Chuyển sang">{data.counterpartFundName}</DetailRow>)}
                <DetailRow label={creatorLabel(data)}>
                  {data.proposer.fullName}
                  <span className="block text-xs font-normal text-muted-foreground">{formatDateTime(data.createdAt)}</span>
                </DetailRow>
                {data.approver && (
                  <DetailRow label={data.status === 'REJECTED' ? 'Người từ chối' : 'Người duyệt'}>
                    {data.approver.fullName}
                    {data.decidedAt && <span className="block text-xs font-normal text-muted-foreground">{formatDateTime(data.decidedAt)}</span>}
                  </DetailRow>
                )}
                {data.cancelledBy && (
                  <DetailRow label="Người hủy">
                    {data.cancelledBy.fullName}
                    {data.cancelledAt && <span className="block text-xs font-normal text-muted-foreground">{formatDateTime(data.cancelledAt)}</span>}
                  </DetailRow>
                )}
                {data.actualAmount !== null && data.approvedAmount !== null && data.actualAmount !== data.approvedAmount && (
                  <>
                    <DetailRow label="Số đã duyệt">{formatMoney(data.approvedAmount)}</DetailRow>
                    <DetailRow label="Số thực chi">{formatMoney(data.actualAmount)}</DetailRow>
                  </>
                )}
                {data.poster && data.type !== 'INCOME' && (
                  <DetailRow label="Người ghi sổ">
                    {data.poster.fullName}
                    {data.postedAt && <span className="block text-xs font-normal text-muted-foreground">{formatDateTime(data.postedAt)}</span>}
                  </DetailRow>
                )}
              </dl>
            </section>
          </div>
          <ActionDialogs data={data} actions={actions} />
          <PostExpenseDialog
            clubId={clubId}
            transaction={actions.dialog === 'POST' ? data : null}
            onClose={actions.closeDialog}
            onConflict={actions.markConflict}
            onPendingChange={setPostPending}
          />
          <AdjustmentSheet open={adjustOpen} original={data} onClose={() => setAdjustOpen(false)} />
        </>
      )}
    </div>
  )
}

/** Chi tiết một giao dịch; `?fund=` là quỹ đang xem để chuyển quỹ hiện đúng chiều tiền. */
export function TransactionDetailPage() {
  const { clubId } = useCurrentClub()
  const { transactionId = '' } = useParams()
  const [searchParams, update] = useQueryUpdater()
  const navigate = useNavigate()
  const chained = useChainedReturnState()
  const goBack = useGoBack(`/clubs/${encodeURIComponent(clubId)}/finance`)
  const fundId = searchParams.get('fund')
  const advanceId = searchParams.get('adv')
  const openTransaction = (id: string) => void navigate(transactionPath(clubId, id, fundId), { state: chained })
  return (
    <>
      <DetailBody
        key={transactionId}
        clubId={clubId}
        transactionId={transactionId}
        fundId={fundId}
        onOpenTransaction={openTransaction}
        onOpenAdvance={(id) => update((next) => next.set('adv', id))}
        onBack={goBack}
      />
      <AdvanceDetailSheet advanceId={advanceId} onClose={() => update((next) => next.delete('adv'))} onOpenTransaction={openTransaction} />
    </>
  )
}
