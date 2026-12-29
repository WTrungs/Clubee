import { History, PackagePlus, PencilLine, TriangleAlert } from 'lucide-react'
import type { ReactNode } from 'react'
import { formatDateTime } from '@/shared/format/formatDate'
import { formatMoney } from '@/shared/format/formatMoney'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import type { AssetDetail } from '../model/assetTypes'
import { assetCategoryLabel, availabilityText, HISTORY_KIND_LABELS } from '../viewModel/assetDisplay'
import { useAssetDetailViewModel } from '../viewModel/useAssetViewModels'
import { ConditionBadges } from './ConditionBadges'

interface AssetDetailSheetProps {
  assetId: string | null
  onClose: () => void
  onEdit: (asset: AssetDetail) => void
  onBorrow?: (asset: AssetDetail) => void
  onRecordIncident?: (asset: AssetDetail) => void
  /** Mục thêm dưới thông tin chính, ví dụ sự cố của tài sản. */
  extra?: (asset: AssetDetail) => ReactNode
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="min-w-0">
      <dt className="text-xs font-semibold text-muted-foreground">{label}</dt>
      <dd className="[overflow-wrap:anywhere]">{children}</dd>
    </div>
  )
}

/** FR-AST-01: thông tin, tình trạng và lịch sử tình trạng, người giữ của một tài sản. */
export function AssetDetailSheet({ assetId, onClose, onEdit, onBorrow, onRecordIncident, extra }: AssetDetailSheetProps) {
  const vm = useAssetDetailViewModel(assetId)
  const asset = vm.asset
  return (
    <Sheet open={assetId !== null} onOpenChange={(open) => !open && onClose()}>
      <SheetContent title={asset?.name ?? 'Tài sản'} description={asset ? assetCategoryLabel(asset.category) : undefined}>
        {vm.error ? (
          <ErrorState error={vm.error} onRetry={vm.retry} className="m-5" />
        ) : vm.loading || !asset ? (
          <div className="space-y-3 p-5" role="status" aria-label="Đang tải tài sản">
            <Skeleton className="h-6 w-1/2" />
            <Skeleton className="h-32 w-full rounded-xl" />
          </div>
        ) : (
          <div className="space-y-5 p-5">
            <div className="space-y-2">
              <ConditionBadges quantities={asset.quantities} />
              <p className="text-sm text-muted-foreground">{availabilityText(asset.available, asset.quantities.good, asset.onLoan)}</p>
            </div>
            <dl className="grid grid-cols-1 gap-4 text-sm sm:grid-cols-2">
              <Field label="Vị trí lưu trữ">{asset.location}</Field>
              <Field label="Người đang giữ">{asset.custodian?.fullName ?? 'Cất ở kho'}</Field>
              {asset.unitValue !== null && <Field label="Giá trị mỗi chiếc">{formatMoney(asset.unitValue)}</Field>}
              {asset.totalValue !== null && <Field label="Giá trị còn giữ (Tốt, Hỏng)">{formatMoney(asset.totalValue)}</Field>}
            </dl>
            {asset.note && <p className="text-sm leading-relaxed whitespace-pre-line text-muted-foreground [overflow-wrap:anywhere]">{asset.note}</p>}
            {(vm.canEdit || vm.canBorrow || vm.canRecordIncident) && (
              <div className="flex flex-wrap gap-2">
                {vm.canBorrow && onBorrow && (
                  <Button size="sm" onClick={() => onBorrow(asset)}>
                    <PackagePlus aria-hidden />
                    Mượn
                  </Button>
                )}
                {vm.canEdit && (
                  <Button variant="outline" size="sm" onClick={() => onEdit(asset)}>
                    <PencilLine aria-hidden />
                    Sửa
                  </Button>
                )}
                {vm.canRecordIncident && onRecordIncident && (
                  <Button variant="outline" size="sm" onClick={() => onRecordIncident(asset)}>
                    <TriangleAlert aria-hidden />
                    Ghi sự cố
                  </Button>
                )}
              </div>
            )}
            {extra?.(asset)}
            {asset.history.length > 0 && (
              <section aria-labelledby="asset-history" className="space-y-2 border-t pt-4">
                <h3 id="asset-history" className="flex items-center gap-2 text-sm font-bold">
                  <History aria-hidden className="size-4 text-muted-foreground" />
                  Lịch sử ({asset.history.length})
                </h3>
                <ol aria-label="Lịch sử tài sản" className="space-y-2">
                  {asset.history.map((entry, index) => (
                    <li key={`${entry.at}-${index}`} className="rounded-xl bg-muted/60 p-3 text-sm">
                      <p className="flex flex-wrap items-center gap-1.5 font-semibold">
                        <Badge tone="neutral">{HISTORY_KIND_LABELS[entry.kind]}</Badge>
                        <span className="[overflow-wrap:anywhere]">{entry.summary}</span>
                      </p>
                      {entry.note && <p className="mt-1 [overflow-wrap:anywhere]">{entry.note}</p>}
                      <p className="mt-1 text-xs text-muted-foreground">
                        {entry.by.fullName} - {formatDateTime(entry.at)}
                      </p>
                    </li>
                  ))}
                </ol>
              </section>
            )}
          </div>
        )}
      </SheetContent>
    </Sheet>
  )
}
