import { Minus, Plus } from 'lucide-react'
import type { PersonRef } from '@/api/commonTypes'
import { REASON_MAX } from '@/shared/lib/reasonRules'
import { cn } from '@/shared/lib/cn'
import { Button } from '@/shared/ui/Button'
import { Dialog, DialogContent } from '@/shared/ui/Dialog'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, Textarea } from '@/shared/ui/Input'
import { useAdjustPointsViewModel } from '../viewModel/useContributionViewModels'

interface AdjustPointsDialogProps {
  person: PersonRef | null
  open: boolean
  onOpenChange: (open: boolean) => void
}

/** FR-KPI-03: cộng hoặc trừ điểm, bắt buộc lý do; người được điều chỉnh nhận thông báo, máy chủ ghi nhật ký. */
export function AdjustPointsDialog({ person, open, onOpenChange }: AdjustPointsDialogProps) {
  const vm = useAdjustPointsViewModel(person, open, () => onOpenChange(false))
  return (
    <Dialog open={open} onOpenChange={(next) => !vm.pending && onOpenChange(next)}>
      <DialogContent
        title="Điều chỉnh điểm"
        description={person ? `${person.fullName}. Bản ghi điều chỉnh không sửa, không xóa được; muốn bù thì điều chỉnh ngược lại.` : undefined}
        footer={
          <>
            <Button variant="ghost" onClick={() => onOpenChange(false)} disabled={vm.pending}>
              Hủy bỏ
            </Button>
            <Button onClick={vm.submit} loading={vm.pending}>
              Lưu điều chỉnh
            </Button>
          </>
        }
      >
        <div className="space-y-4">
          <div role="radiogroup" aria-label="Cộng hay trừ" className="grid grid-cols-2 gap-2">
            {(['PLUS', 'MINUS'] as const).map((sign) => (
              <button
                key={sign}
                type="button"
                role="radio"
                aria-checked={vm.draft.sign === sign}
                onClick={() => vm.update({ sign })}
                className={cn(
                  'flex h-11 items-center justify-center gap-2 rounded-lg border text-sm font-semibold transition-colors',
                  vm.draft.sign === sign ? (sign === 'PLUS' ? 'border-status-success bg-status-success-soft text-status-success' : 'border-status-danger bg-status-danger-soft text-status-danger') : 'bg-card text-muted-foreground hover:text-foreground',
                )}
              >
                {sign === 'PLUS' ? <Plus aria-hidden className="size-4" /> : <Minus aria-hidden className="size-4" />}
                {sign === 'PLUS' ? 'Cộng điểm' : 'Trừ điểm'}
              </button>
            ))}
          </div>
          <FormField label="Số điểm" required error={vm.errors.points}>
            <Input inputMode="numeric" autoComplete="off" className="tabular-nums" value={vm.draft.points} onChange={(event) => vm.update({ points: event.target.value })} />
          </FormField>
          <FormField label="Lý do" required error={vm.errors.reason}>
            <Textarea rows={3} maxLength={REASON_MAX} value={vm.draft.reason} onChange={(event) => vm.update({ reason: event.target.value })} />
          </FormField>
          <FormAlert message={vm.errorMessage} />
        </div>
      </DialogContent>
    </Dialog>
  )
}
