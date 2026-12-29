import { Download } from 'lucide-react'
import type { ReactElement } from 'react'
import { EXPORT_FORMATS, type ExportFormat } from '@/shared/lib/exportFormat'
import { Button } from './Button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from './DropdownMenu'

interface ExportMenuBaseProps {
  pending: boolean
  label?: string
}

type ExportOption<F extends string> = { value: F; label: string }

/** FR-RPT-07: nút Xuất báo cáo, mặc định chọn Excel hoặc PDF; tệp do máy chủ sinh theo kỳ, bộ lọc đang chọn. */
export function ExportMenu(props: ExportMenuBaseProps & { onExport: (format: ExportFormat) => void; formats?: undefined }): ReactElement
export function ExportMenu<F extends string>(props: ExportMenuBaseProps & { onExport: (format: F) => void; formats: ReadonlyArray<ExportOption<F>> }): ReactElement
export function ExportMenu({
  onExport,
  pending,
  label = 'Xuất',
  formats = EXPORT_FORMATS,
}: ExportMenuBaseProps & { onExport(format: string): void; formats?: ReadonlyArray<ExportOption<string>> }) {
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="outline" size="sm" loading={pending}>
          <Download aria-hidden />
          {label}
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        {formats.map((format) => (
          <DropdownMenuItem key={format.value} onSelect={() => onExport(format.value)}>
            {format.label}
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
