import { Controller } from 'react-hook-form'
import { useId } from 'react'
import { ASSET_CONDITION_KEYS, ASSET_CONDITION_LABELS, ASSET_LOCATION_MAX, ASSET_NAME_MAX, ASSET_NOTE_MAX } from '@/shared/lib/assetRules'
import { LocationInput } from '@/features/account/view/LocationInput'
import { REASON_MAX } from '@/shared/lib/reasonRules'
import { Button } from '@/shared/ui/Button'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, NativeSelect, Textarea } from '@/shared/ui/Input'
import { MoneyInput } from '@/shared/ui/MoneyInput'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import type { AssetDetail } from '../model/assetTypes'
import { ASSET_CATEGORY_OPTIONS } from '../viewModel/assetDisplay'
import { useAssetFormViewModel } from '../viewModel/useAssetViewModels'

interface AssetFormSheetProps {
  open: boolean
  editing: AssetDetail | null
  onClose: () => void
  onSaved: (saved: AssetDetail) => void
}

/** FR-AST-01: tên, loại, số chiếc theo tình trạng, giá trị, vị trí lưu trữ, người giữ. */
export function AssetFormSheet({ open, editing, onClose, onSaved }: AssetFormSheetProps) {
  const vm = useAssetFormViewModel(open, editing, onSaved)
  const formId = useId()
  const { register, formState } = vm.form
  return (
    <Sheet open={open} onOpenChange={(next) => !next && !vm.pending && onClose()}>
      <SheetContent
        title={vm.editing ? 'Sửa tài sản' : 'Thêm tài sản'}
        description={vm.editing ? 'Đổi số chiếc theo tình trạng thì ghi lý do; mọi thay đổi vào lịch sử tài sản.' : 'Tài sản mới hiện ở danh mục cho mọi thành viên.'}
        footer={
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={onClose} disabled={vm.pending}>
              Hủy bỏ
            </Button>
            <Button type="submit" form={formId} loading={vm.pending} disabled={vm.conflict}>
              {vm.editing ? 'Lưu thay đổi' : 'Thêm tài sản'}
            </Button>
          </div>
        }
      >
        <form id={formId} noValidate onSubmit={vm.submit} className="space-y-4 p-5">
          <ConflictBanner show={vm.conflict} onReload={vm.reload} message="Tài sản vừa được người khác cập nhật. Tải lại để xem số liệu mới nhất." />
          <FormField label="Tên tài sản" required error={formState.errors.name?.message}>
            <Input maxLength={ASSET_NAME_MAX} {...register('name')} />
          </FormField>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label="Loại" required error={formState.errors.category?.message}>
              <NativeSelect {...register('category')}>
                <option value="">Chọn loại</option>
                {ASSET_CATEGORY_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </NativeSelect>
            </FormField>
            <FormField label="Giá trị mỗi chiếc" error={formState.errors.unitValue?.message} hint="Để trống nếu không rõ.">
              <MoneyInput {...register('unitValue')} />
            </FormField>
          </div>
          <fieldset className="space-y-2">
            <legend className="text-sm font-semibold">Số chiếc theo tình trạng</legend>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
              {ASSET_CONDITION_KEYS.map((key) => (
                <FormField key={key} label={ASSET_CONDITION_LABELS[key]} error={formState.errors[key]?.message}>
                  <Input inputMode="numeric" autoComplete="off" className="tabular-nums" {...register(key)} />
                </FormField>
              ))}
            </div>
          </fieldset>
          {vm.needsChangeNote && (
            <FormField label="Lý do đổi số chiếc" required error={formState.errors.changeNote?.message} hint="Ví dụ: sửa xong 1 chiếc, thanh lý chiếc hỏng.">
              <Textarea rows={2} maxLength={REASON_MAX} {...register('changeNote')} />
            </FormField>
          )}
          <Controller
            control={vm.form.control}
            name="location"
            render={({ field }) => (
              <FormField label="Vị trí lưu trữ" required error={formState.errors.location?.message}>
                <LocationInput value={field.value} onChange={field.onChange} onBlur={field.onBlur} maxLength={ASSET_LOCATION_MAX} />
              </FormField>
            )}
          />
          <FormField label="Người đang giữ" error={formState.errors.custodianId?.message} hint="Thành viên giữ tài sản thay CLB; để trống nếu cất ở kho.">
            <NativeSelect {...register('custodianId')}>
              <option value="">Cất ở kho</option>
              {editing?.custodian && !vm.custodians.some((candidate) => candidate.id === editing.custodian?.id) && <option value={editing.custodian.id}>{editing.custodian.fullName}</option>}
              {vm.custodians.map((candidate) => (
                <option key={candidate.id} value={candidate.id}>
                  {candidate.fullName}
                  {candidate.departmentName ? ` - ${candidate.departmentName}` : ''}
                </option>
              ))}
            </NativeSelect>
          </FormField>
          <FormField label="Ghi chú" error={formState.errors.note?.message}>
            <Textarea rows={3} maxLength={ASSET_NOTE_MAX} {...register('note')} />
          </FormField>
          <FormAlert message={vm.errorMessage} />
        </form>
      </SheetContent>
    </Sheet>
  )
}
