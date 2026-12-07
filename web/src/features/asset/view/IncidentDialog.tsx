import { useId } from 'react'
import { REASON_MAX } from '@/shared/lib/reasonRules'
import { Button } from '@/shared/ui/Button'
import { Dialog, DialogContent } from '@/shared/ui/Dialog'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, NativeSelect, Textarea } from '@/shared/ui/Input'
import type { AssetDetail } from '../model/assetTypes'
import { RESOLUTION_OPTIONS } from '../viewModel/assetDisplay'
import { useIncidentFormViewModel } from '../viewModel/useAssetIncidentViewModels'
import { IncidentPhotoPicker } from './IncidentPhotoPicker'

interface IncidentDialogProps {
  asset: AssetDetail | null
  open: boolean
  onOpenChange: (open: boolean) => void
}

/** FR-AST-04: sự cố chỉ ghi thêm, không sửa, không xóa. */
export function IncidentDialog({ asset, open, onOpenChange }: IncidentDialogProps) {
  const formId = useId()
  const vm = useIncidentFormViewModel(asset, open, () => onOpenChange(false))
  const { register, formState } = vm.form
  return (
    <Dialog open={open} onOpenChange={(next) => !vm.pending && onOpenChange(next)}>
      <DialogContent
        title="Ghi sự cố"
        description={asset ? `${asset.name}: chiếc Tốt chưa cho mượn chuyển sang Hỏng hoặc Mất. Sự cố đã ghi không sửa, không xóa được.` : undefined}
        footer={
          <>
            <Button variant="ghost" onClick={() => onOpenChange(false)} disabled={vm.pending}>
              Hủy bỏ
            </Button>
            <Button type="submit" form={formId} loading={vm.pending}>
              Ghi sự cố
            </Button>
          </>
        }
      >
        <form id={formId} noValidate onSubmit={vm.submit} className="space-y-4">
          <div className="grid grid-cols-2 gap-3">
            <FormField label="Loại sự cố" required error={formState.errors.kind?.message}>
              <NativeSelect {...register('kind')}>
                <option value="DAMAGED">Hỏng</option>
                <option value="LOST">Mất</option>
              </NativeSelect>
            </FormField>
            <FormField label="Số chiếc" required error={formState.errors.quantity?.message}>
              <Input inputMode="numeric" autoComplete="off" className="tabular-nums" {...register('quantity')} />
            </FormField>
          </div>
          <FormField label="Mô tả" required error={formState.errors.description?.message}>
            <Textarea rows={3} maxLength={REASON_MAX} {...register('description')} />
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
          <FormAlert message={vm.errorMessage} />
        </form>
      </DialogContent>
    </Dialog>
  )
}
