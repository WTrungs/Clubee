import { useState } from 'react'
import { formatDate } from '@/shared/format/formatDate'
import { useFileDownload } from '@/shared/hooks/useFileDownload'
import type { ExportFormat } from '@/shared/lib/exportFormat'
import { attendanceRepository } from '../model/attendanceRepository'
import type { AttendanceActivityRef, AttendanceExportFilter } from '../model/attendanceTypes'

export const ATTENDANCE_EXPORT_OPTIONS: Array<{ value: AttendanceExportFilter; label: string; hint: string }> = [
  { value: 'PRESENT', label: 'Có mặt', hint: 'Gồm cả người đi muộn, dùng để xét điểm rèn luyện.' },
  { value: 'ABSENT', label: 'Vắng', hint: 'Gồm vắng có phép và vắng không phép.' },
  { value: 'ALL', label: 'Tất cả', hint: 'Mọi người trong danh sách, kể cả người chưa được điểm danh.' },
]

export function exportDayText(day: string | null, days: string[]): string | null {
  if (!day || days.length === 0) return null
  const date = formatDate(`${day}T12:00:00+07:00`)
  return days.length > 1 ? `Xuất ngày ${date} (ngày ${days.indexOf(day) + 1}/${days.length}). Muốn xuất ngày khác thì chọn ngày đó trước.` : `Xuất ngày ${date}.`
}

export function useAttendanceExportViewModel(activity: AttendanceActivityRef, day: string | null) {
  const [open, setOpen] = useState(false)
  const [status, setStatus] = useState<AttendanceExportFilter>('PRESENT')
  const [format, setFormat] = useState<ExportFormat>('xlsx')
  const exporter = useFileDownload('diem-danh')
  return {
    open,
    setOpen: (next: boolean) => {
      if (!exporter.pending) setOpen(next)
    },
    status,
    setStatus,
    format,
    setFormat,
    pending: exporter.pending,
    submit: () => exporter.download(() => attendanceRepository.exportList(activity, { day, status, format }), () => setOpen(false)),
  }
}

export type AttendanceExportViewModel = ReturnType<typeof useAttendanceExportViewModel>
