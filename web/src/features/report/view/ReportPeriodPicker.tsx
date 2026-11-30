import type { ReactNode } from 'react'
import { formatDate } from '@/shared/format/formatDate'
import { Button } from '@/shared/ui/Button'
import { FilterBar, FilterSelect, type ActiveFilter } from '@/shared/ui/FilterMenu'
import { FormField } from '@/shared/ui/FormField'
import { Input } from '@/shared/ui/Input'
import type { ReportPeriodKind } from '../model/reportPeriodTypes'
import { REPORT_PERIOD_KINDS, reportPeriodKindLabel } from '../viewModel/reportPeriodDisplay'
import type { ReportPeriodParams } from '../viewModel/useReportPeriodParams'

/** Nhãn chip của kỳ đang xem, ví dụ "Tháng 11/2026" hoặc "01/11/2026 – 15/11/2026". */
function reportPeriodLabel(params: ReportPeriodParams, loading: boolean): string {
  if (params.query.period === 'CUSTOM') {
    return params.query.from && params.query.to ? `${formatDate(params.query.from)} – ${formatDate(params.query.to)}` : 'Chưa chọn khoảng ngày'
  }
  return params.options.find((option) => option.key === params.key)?.label ?? (loading ? 'Đang tải kỳ…' : 'Chưa có kỳ nào')
}

interface ReportPeriodPickerProps {
  params: ReportPeriodParams
  loading: boolean
  /** Ô chọn thêm của báo cáo (Ban, CLB) đặt cùng bảng lọc. */
  children?: ReactNode
  /** Chip của các ô chọn thêm. */
  active?: ActiveFilter[]
  onClear?: () => void
  search?: ReactNode
  extra?: ReactNode
  className?: string
}

/** Chọn kỳ dùng chung cho các báo cáo (FR-FIN-12, FR-RPT-02..04): nằm trong nút Lọc, kỳ đang xem luôn hiện thành chip. */
export function ReportPeriodPicker({ params, loading, children, active = [], onClear, search, extra, className }: ReportPeriodPickerProps) {
  return (
    <FilterBar
      className={className}
      search={search}
      extra={extra}
      active={[{ key: 'period', label: reportPeriodLabel(params, loading) }, ...active]}
      onClear={onClear ?? (() => undefined)}
    >
      {children}
      <FilterSelect label="Loại kỳ" value={params.period} onValueChange={(value) => params.setPeriod(value as ReportPeriodKind)}>
        {REPORT_PERIOD_KINDS.map((kind) => (
          <option key={kind} value={kind}>
            {reportPeriodKindLabel[kind]}
          </option>
        ))}
      </FilterSelect>
      {params.period !== 'CUSTOM' ? (
        <FilterSelect label="Kỳ" value={params.key ?? ''} onValueChange={params.setKey} disabled={params.options.length === 0}>
          {params.options.length === 0 && <option value="">{loading ? 'Đang tải…' : 'Chưa có kỳ nào'}</option>}
          {params.options.map((option) => (
            <option key={option.key} value={option.key}>
              {option.label}
            </option>
          ))}
        </FilterSelect>
      ) : (
        <div className="space-y-3">
          <div className="grid grid-cols-2 gap-3">
            <FormField label="Từ ngày" error={params.customError?.field === 'from' ? params.customError.message : undefined}>
              <Input inputMode="numeric" placeholder="dd/mm/yyyy" value={params.customFrom} onChange={(event) => params.setCustomFrom(event.target.value)} />
            </FormField>
            <FormField label="Đến ngày" error={params.customError?.field === 'to' ? params.customError.message : undefined}>
              <Input inputMode="numeric" placeholder="dd/mm/yyyy" value={params.customTo} onChange={(event) => params.setCustomTo(event.target.value)} />
            </FormField>
          </div>
          <Button variant="outline" onClick={params.applyCustom} className="w-full">
            Xem
          </Button>
        </div>
      )}
    </FilterBar>
  )
}
