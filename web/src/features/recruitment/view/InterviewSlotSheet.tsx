import { useId } from 'react'
import { Controller } from 'react-hook-form'
import { LocationInput } from '@/features/account/view/LocationInput'
import { INTERVIEW_CAPACITY_MAX, INTERVIEW_LOCATION_MAX } from '@/shared/lib/recruitmentRules'
import { Button } from '@/shared/ui/Button'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input } from '@/shared/ui/Input'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import type { InterviewSlot, RecruitmentDetail } from '../model/recruitmentTypes'
import { useInterviewSlotFormViewModel } from '../viewModel/useInterviewViewModels'

interface InterviewSlotSheetProps {
  clubId: string
  recruitment: RecruitmentDetail
  roundId: string
  roundName: string
  open: boolean
  editing: InterviewSlot | null
  onClose: () => void
}

/** FR-REC-05: ngày, giờ, nơi, sức chứa và giám khảo của một ca. */
export function InterviewSlotSheet({ clubId, recruitment, roundId, roundName, open, editing, onClose }: InterviewSlotSheetProps) {
  const vm = useInterviewSlotFormViewModel(clubId, recruitment, roundId, open, editing, onClose)
  const formId = useId()
  const { register, formState, control } = vm.form
  const errors = formState.errors
  return (
    <Sheet open={open} onOpenChange={(next) => !next && !vm.pending && onClose()}>
      <SheetContent
        title={vm.editing ? 'Sửa ca phỏng vấn' : 'Thêm ca phỏng vấn'}
        description={vm.editing ? `Vòng ${editing?.roundName ?? roundName}. Đổi giờ hoặc nơi thì ứng viên đã chọn ca được báo.` : `Vòng ${roundName}. Ứng viên đang ở vòng này được báo để chọn ca.`}
        footer={
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={onClose} disabled={vm.pending}>
              Hủy bỏ
            </Button>
            <Button type="submit" form={formId} loading={vm.pending}>
              {vm.editing ? 'Lưu thay đổi' : 'Thêm ca'}
            </Button>
          </div>
        }
      >
        <form id={formId} noValidate onSubmit={vm.submit} className="space-y-4 p-5">
          <FormField label="Ngày" required error={errors.date?.message}>
            <Input inputMode="numeric" placeholder="dd/mm/yyyy" maxLength={10} {...register('date')} />
          </FormField>
          <div className="grid grid-cols-2 gap-3">
            <FormField label="Bắt đầu" required error={errors.startTime?.message}>
              <Input inputMode="numeric" placeholder="hh:mm" maxLength={5} {...register('startTime')} />
            </FormField>
            <FormField label="Kết thúc" required error={errors.endTime?.message}>
              <Input inputMode="numeric" placeholder="hh:mm" maxLength={5} {...register('endTime')} />
            </FormField>
          </div>
          <Controller
            control={control}
            name="location"
            render={({ field }) => (
              <FormField label="Nơi phỏng vấn" required error={errors.location?.message}>
                <LocationInput value={field.value} onChange={field.onChange} onBlur={field.onBlur} maxLength={INTERVIEW_LOCATION_MAX} />
              </FormField>
            )}
          />
          <FormField label="Sức chứa" required error={errors.capacity?.message} hint={`Số ứng viên tối đa của ca, từ 1 đến ${INTERVIEW_CAPACITY_MAX}.`}>
            <Input inputMode="numeric" maxLength={2} className="tabular-nums" {...register('capacity')} />
          </FormField>
          <fieldset className="space-y-1">
            <legend className="text-sm font-semibold">Giám khảo của ca</legend>
            {recruitment.judges.length === 0 ? (
              <p className="text-sm text-muted-foreground">Đợt tuyển chưa có giám khảo; thêm ở Sửa đợt tuyển.</p>
            ) : (
              <Controller
                control={control}
                name="judgeIds"
                render={({ field }) => (
                  <ul className="space-y-1">
                    {recruitment.judges.map((judge) => {
                      const checked = field.value.includes(judge.id)
                      return (
                        <li key={judge.id}>
                          <label className="flex min-h-11 cursor-pointer items-center gap-3 rounded-lg px-2 text-sm hover:bg-muted/60">
                            <input
                              type="checkbox"
                              className="size-4 shrink-0 accent-primary"
                              checked={checked}
                              onChange={() => field.onChange(checked ? field.value.filter((id) => id !== judge.id) : [...field.value, judge.id])}
                            />
                            {judge.fullName}
                          </label>
                        </li>
                      )
                    })}
                  </ul>
                )}
              />
            )}
            {errors.judgeIds?.message && <p className="text-sm text-destructive">{errors.judgeIds.message}</p>}
          </fieldset>
          <FormAlert message={vm.errorMessage} />
        </form>
      </SheetContent>
    </Sheet>
  )
}
