import { useId } from 'react'
import { EXPORT_FORMATS } from '@/shared/lib/exportFormat'
import { Button } from '@/shared/ui/Button'
import { Dialog, DialogContent } from '@/shared/ui/Dialog'
import { WarningNote } from '@/shared/ui/WarningNote'
import { ATTENDANCE_EXPORT_OPTIONS, exportDayText, type AttendanceExportViewModel } from '../viewModel/useAttendanceExportViewModel'

const optionClass =
  'flex cursor-pointer items-start gap-3 rounded-xl border bg-card p-3 text-sm transition-colors duration-150 hover:bg-muted has-[:checked]:border-primary has-[:checked]:bg-primary-soft'

export function AttendanceExportDialog({ vm, day, days, closed }: { vm: AttendanceExportViewModel; day: string | null; days: string[]; closed: boolean }) {
  const formId = useId()
  const dayText = exportDayText(day, days)
  return (
    <Dialog open={vm.open} onOpenChange={vm.setOpen}>
      <DialogContent
        title="Xuất danh sách điểm danh"
        description={dayText ?? 'Tệp có đầu trang ghi tên hoạt động, CLB, thời gian, địa điểm, người xuất và thời điểm xuất.'}
        footer={
          <>
            <Button variant="ghost" onClick={() => vm.setOpen(false)} disabled={vm.pending}>
              Hủy bỏ
            </Button>
            <Button type="submit" form={formId} loading={vm.pending}>
              Xuất tệp
            </Button>
          </>
        }
      >
        <form
          id={formId}
          className="space-y-4"
          onSubmit={(event) => {
            event.preventDefault()
            vm.submit()
          }}
        >
          {!closed && <WarningNote>Điểm danh chưa chốt nên danh sách còn có thể thay đổi. Tệp sẽ ghi rõ “Chưa chốt”.</WarningNote>}
          <fieldset className="space-y-2">
            <legend className="mb-2 text-sm font-semibold">Danh sách</legend>
            {ATTENDANCE_EXPORT_OPTIONS.map((option) => (
              <label key={option.value} className={optionClass}>
                <input
                  type="radio"
                  name={`${formId}-status`}
                  value={option.value}
                  checked={vm.status === option.value}
                  onChange={() => vm.setStatus(option.value)}
                  className="mt-0.5 size-4 shrink-0 accent-primary"
                />
                <span className="min-w-0 font-semibold">
                  {option.label}
                  <span className="block font-normal text-muted-foreground">{option.hint}</span>
                </span>
              </label>
            ))}
          </fieldset>
          <fieldset className="space-y-2">
            <legend className="mb-2 text-sm font-semibold">Định dạng</legend>
            <div className="grid grid-cols-2 gap-2">
              {EXPORT_FORMATS.map((format) => (
                <label key={format.value} className={optionClass}>
                  <input
                    type="radio"
                    name={`${formId}-format`}
                    value={format.value}
                    checked={vm.format === format.value}
                    onChange={() => vm.setFormat(format.value)}
                    className="mt-0.5 size-4 shrink-0 accent-primary"
                  />
                  <span className="font-semibold">{format.label}</span>
                </label>
              ))}
            </div>
          </fieldset>
          <p className="text-sm text-muted-foreground">Cột MSSV, khoa, lớp chỉ có khi CLB dùng MSSV và bạn được xem MSSV của người trong danh sách. Mỗi lần xuất được ghi vào nhật ký thao tác.</p>
        </form>
      </DialogContent>
    </Dialog>
  )
}
