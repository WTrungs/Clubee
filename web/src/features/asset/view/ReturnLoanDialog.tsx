import { useId } from 'react'
import { REASON_MAX } from '@/shared/lib/reasonRules'
import { Button } from '@/shared/ui/Button'
import { Dialog, DialogContent } from '@/shared/ui/Dialog'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, NativeSelect, Textarea } from '@/shared/ui/Input'
import type { AssetLoan } from '../model/assetTypes'
import { RESOLUTION_OPTIONS } from '../viewModel/assetDisplay'
import { useReturnLoanViewModel } from '../viewModel/useAssetLoanViewModels'
import { IncidentPhotoPicker } from './IncidentPhotoPicker'

interface ReturnLoanDialogProps {
  loan: AssetLoan | null
  open: boolean
  onOpenChange: (open: boolean) => void
  onReturned: (saved: AssetLoan) => void
}

const COUNTS = [
  { name: 'good', label: 'Tốt' },
  { name: 'damaged', label: 'Hỏng' },
  { name: 'lost', label: 'Mất' },
] as const

/** FR-AST-03, 04: nhận trả cả lượt, ghi số chiếc theo tình trạng khi trả; chiếc hỏng, mất thành sự cố. */
export function ReturnLoanDialog({ loan, open, onOpenChange, onReturned }: ReturnLoanDialogProps) {
  const formId = useId()
  const vm = useReturnLoanViewModel(loan, open, onReturned)
  const { register, formState } = vm.form
  return (
    <Dialog open={open} onOpenChange={(next) => !vm.pending && onOpenChange(next)}>
      <DialogContent
        title="Nhận trả tài sản"
        description={loan ? `${loan.borrower.fullName} trả ${loan.quantity} ${loan.asset.name}. Ghi số chiếc theo tình trạng lúc nhận.` : undefined}
        footer={
          <>
            <Button variant="ghost" onClick={() => onOpenChange(false)} disabled={vm.pending}>
              Hủy bỏ
            </Button>
            <Button type="submit" form={formId} loading={vm.pending}>
              Nhận trả
            </Button>
          </>
        }
      >
        <form id={formId} noValidate onSubmit={vm.submit} className="space-y-4">
          <fieldset className="space-y-2">
            <legend className="text-sm font-semibold">Số chiếc theo tình trạng khi trả</legend>
            <div className="grid grid-cols-3 gap-3">
              {COUNTS.map((field) => (
                <FormField key={field.name} label={field.label}>
                  <Input inputMode="numeric" autoComplete="off" className="tabular-nums" {...register(field.name)} />
                </FormField>
              ))}
            </div>
            <FormAlert message={formState.errors.good?.message ?? null} />
          </fieldset>
          {vm.broken > 0 && (
            <div className="space-y-4 rounded-xl border border-status-warning/30 bg-status-warning-soft/40 p-3">
              <p className="text-sm font-semibold">Chiếc hỏng, mất sẽ được ghi thành sự cố gắn với lượt mượn này.</p>
              <FormField label="Mô tả chiếc hỏng, mất" required error={formState.errors.note?.message}>
                <Textarea rows={3} maxLength={REASON_MAX} {...register('note')} />
              </FormField>
              <FormField label="Hướng xử lý" required error={formState.errors.resolution?.message}>
                <NativeSelect {...register('resolution')}>
                  <option value="">Chọn hướng xử lý</option>
                  {RESOLUTION_OPTIONS.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </NativeSelect>
              </FormField>
              <FormField label="Ghi chú xử lý" error={formState.errors.resolutionNote?.message}>
                <Textarea rows={2} maxLength={REASON_MAX} {...register('resolutionNote')} />
              </FormField>
              <IncidentPhotoPicker files={vm.photos} onChange={vm.setPhotos} disabled={vm.pending} />
            </div>
          )}
          <FormAlert message={vm.errorMessage} />
        </form>
      </DialogContent>
    </Dialog>
  )
}
