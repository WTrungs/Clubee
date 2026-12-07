import { useId } from 'react'
import { REASON_MAX } from '@/shared/lib/reasonRules'
import { Button } from '@/shared/ui/Button'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, Textarea } from '@/shared/ui/Input'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import type { AssetDetail } from '../model/assetTypes'
import { useLoanRequestViewModel } from '../viewModel/useAssetLoanViewModels'

interface LoanRequestSheetProps {
  asset: AssetDetail | null
  open: boolean
  onClose: () => void
}

/** FR-AST-02: số chiếc, mục đích, ngày mượn, hạn trả; yêu cầu ở Chờ duyệt tới khi người quản lý giao. */
export function LoanRequestSheet({ asset, open, onClose }: LoanRequestSheetProps) {
  const vm = useLoanRequestViewModel(asset, open, onClose)
  const formId = useId()
  const { register, formState } = vm.form
  return (
    <Sheet open={open} onOpenChange={(next) => !next && !vm.pending && onClose()}>
      <SheetContent
        title={`Mượn ${asset?.name ?? 'tài sản'}`}
        description={asset ? `Còn ${asset.available} chiếc mượn được. Người quản lý tài sản duyệt rồi giao cho bạn.` : undefined}
        footer={
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={onClose} disabled={vm.pending}>
              Hủy bỏ
            </Button>
            <Button type="submit" form={formId} loading={vm.pending}>
              Gửi yêu cầu
            </Button>
          </div>
        }
      >
        <form id={formId} noValidate onSubmit={vm.submit} className="space-y-4 p-5">
          <FormField label="Số chiếc" required error={formState.errors.quantity?.message}>
            <Input inputMode="numeric" autoComplete="off" className="tabular-nums" {...register('quantity')} />
          </FormField>
          <FormField label="Mục đích" required error={formState.errors.purpose?.message}>
            <Textarea rows={3} maxLength={REASON_MAX} {...register('purpose')} />
          </FormField>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label="Ngày mượn" required error={formState.errors.borrowDate?.message}>
              <Input placeholder="dd/mm/yyyy" maxLength={10} {...register('borrowDate')} />
            </FormField>
            <FormField label="Hạn trả" required error={formState.errors.dueDate?.message}>
              <Input placeholder="dd/mm/yyyy" maxLength={10} {...register('dueDate')} />
            </FormField>
          </div>
          <FormAlert message={vm.errorMessage} />
        </form>
      </SheetContent>
    </Sheet>
  )
}
