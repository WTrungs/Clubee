import { RefreshCw } from 'lucide-react'
import { useCallback, useEffect, useId, useState } from 'react'
import { formatMoney } from '@/shared/format/formatMoney'
import { formatFileSize } from '@/shared/lib/validateUploadFile'
import { Button } from '@/shared/ui/Button'
import { Dialog, DialogContent } from '@/shared/ui/Dialog'
import { FileInput } from '@/shared/ui/FileInput'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, Textarea } from '@/shared/ui/Input'
import { MoneyInput } from '@/shared/ui/MoneyInput'
import type { TransactionDetail } from '../model/financeTypes'
import { usePostExpenseViewModel, type PostExpenseViewModel } from '../viewModel/usePostExpenseViewModel'

function Preview({ vm }: { vm: PostExpenseViewModel }) {
  if (vm.balanceError) {
    return (
      <div role="alert" className="flex flex-col gap-2 rounded-xl border border-destructive/30 bg-status-danger-soft p-3 text-sm sm:flex-row sm:items-center">
        <p className="flex-1 text-status-danger">Không tải được số dư hiện tại: {vm.balanceError}</p>
        <Button variant="outline" size="sm" onClick={vm.retryBalance} className="self-start sm:self-auto">
          <RefreshCw aria-hidden />
          Thử lại
        </Button>
      </div>
    )
  }
  const recorded = vm.outcome?.recorded ?? null
  return (
    <div className="space-y-3">
      <dl className="grid grid-cols-1 gap-3 rounded-xl border bg-muted/40 p-3 text-sm sm:grid-cols-3">
        <div className="min-w-0">
          <dt className="text-xs text-muted-foreground">Số dư hiện tại</dt>
          <dd className="mt-0.5 font-medium tabular-nums">{vm.balance === null ? 'Đang tải…' : formatMoney(vm.balance)}</dd>
        </div>
        <div className="min-w-0">
          <dt className="text-xs text-muted-foreground">Ghi vào sổ</dt>
          <dd className="mt-0.5 font-medium tabular-nums">{recorded === null ? '—' : formatMoney(recorded)}</dd>
        </div>
        <div className="min-w-0">
          <dt className="text-xs text-muted-foreground">Sau khi ghi sổ</dt>
          <dd className="mt-0.5 font-medium tabular-nums">{vm.balance === null || recorded === null ? '—' : formatMoney(vm.balance - recorded)}</dd>
        </div>
      </dl>
      {vm.balance !== null && recorded !== null && vm.balance < recorded && (
        <p role="alert" className="text-sm font-medium text-destructive">
          Quỹ không đủ tiền cho khoản này. Ghi khoản thu trước rồi mới ghi sổ.
        </p>
      )}
      {vm.outcome?.kind === 'OVER' && (
        <p className="rounded-xl bg-status-warning-soft p-3 text-sm text-status-warning">
          Chi vượt {formatMoney(vm.outcome.excess)} so với số đã duyệt. Sổ ghi {formatMoney(vm.approved)}; phần vượt thành khoản chi bổ sung đứng tên {vm.proposer}, chờ ban chủ nhiệm duyệt
          riêng.
        </p>
      )}
      {vm.outcome?.kind === 'UNDER' && <p className="text-sm text-muted-foreground">Chi ít hơn số đã duyệt {formatMoney(vm.approved - vm.outcome.recorded)}; sổ ghi đúng số thực chi.</p>}
    </div>
  )
}

function PostForm({ clubId, transaction, onClose, onConflict, onPendingChange }: PostExpenseDialogProps & { transaction: TransactionDetail }) {
  const formId = useId()
  const vm = usePostExpenseViewModel(clubId, transaction, onClose, onConflict)
  const { register, formState } = vm.form
  const errors = formState.errors
  useEffect(() => onPendingChange(vm.pending), [vm.pending, onPendingChange])
  useEffect(() => () => onPendingChange(false), [onPendingChange])
  return (
    <DialogContent
      title="Ghi sổ khoản chi"
      description="Chỉ ghi sổ khi tiền đã chi thật. Giao dịch đã ghi sổ không sửa được, sai thì phải tạo điều chỉnh."
      onEscapeKeyDown={(event) => vm.pending && event.preventDefault()}
      onPointerDownOutside={(event) => vm.pending && event.preventDefault()}
      footer={
        <>
          <Button variant="ghost" onClick={onClose} disabled={vm.pending}>
            Hủy bỏ
          </Button>
          <Button type="submit" form={formId} loading={vm.pending}>
            Ghi sổ
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={vm.submit} className="space-y-4">
        <p className="text-sm">
          Số đã duyệt: <span className="font-semibold tabular-nums">{formatMoney(vm.approved)}</span>
        </p>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <FormField label="Số thực chi" required error={errors.actualAmount?.message}>
            <MoneyInput {...register('actualAmount')} />
          </FormField>
          <FormField label="Ngày chi" required error={errors.spentDate?.message}>
            <Input inputMode="numeric" placeholder="dd/mm/yyyy" maxLength={10} {...register('spentDate')} />
          </FormField>
        </div>
        <div className="space-y-1.5">
          <p className="text-sm font-semibold">Hóa đơn, chứng từ chi</p>
          {vm.receiptOnOriginal ? (
            <p className="text-xs text-muted-foreground">Hóa đơn của phần chi vượt đã nộp ở khoản chi gốc; chỉ đính kèm thêm nếu có hóa đơn mới.</p>
          ) : (
            vm.threshold !== null && <p className="text-xs text-muted-foreground">Số thực chi trên {formatMoney(vm.threshold)} phải có hóa đơn, chứng từ.</p>
          )}
          {vm.existingReceipts.length > 0 && (
            <ul aria-label="Hóa đơn đã nộp" className="space-y-1 text-sm">
              {vm.existingReceipts.map((file) => (
                <li key={file.id} className="flex gap-2">
                  <span className="min-w-0 flex-1 truncate">{file.name}</span>
                  <span className="shrink-0 text-xs text-muted-foreground tabular-nums">{formatFileSize(file.size)}</span>
                </li>
              ))}
            </ul>
          )}
          <FileInput files={vm.files} onChange={vm.setFiles} disabled={vm.pending} label="Đính kèm hóa đơn" />
          {vm.filesError && (
            <p role="alert" className="text-xs font-medium text-destructive">
              {vm.filesError}
            </p>
          )}
        </div>
        <FormField label="Ghi chú" error={errors.note?.message}>
          <Textarea rows={2} maxLength={500} {...register('note')} />
        </FormField>
        <Preview vm={vm} />
        <FormAlert message={vm.errorMessage} />
      </form>
    </DialogContent>
  )
}

interface PostExpenseDialogProps {
  clubId: string
  transaction: TransactionDetail | null
  onClose: () => void
  onConflict: () => void
  onPendingChange: (pending: boolean) => void
}

export function PostExpenseDialog(props: PostExpenseDialogProps) {
  const { transaction, onClose, onPendingChange } = props
  const [pending, setPending] = useState(false)
  const handlePending = useCallback(
    (next: boolean) => {
      setPending(next)
      onPendingChange(next)
    },
    [onPendingChange],
  )
  return (
    <Dialog open={transaction !== null} onOpenChange={(open) => !open && !pending && onClose()}>
      {transaction && <PostForm {...props} transaction={transaction} onPendingChange={handlePending} />}
    </Dialog>
  )
}
