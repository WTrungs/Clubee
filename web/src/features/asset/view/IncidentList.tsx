import { ShieldCheck } from 'lucide-react'
import { formatDateTime } from '@/shared/format/formatDate'
import { Badge } from '@/shared/ui/Badge'
import { Pagination } from '@/shared/ui/ListControls'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { INCIDENT_KIND_DISPLAY, resolutionLabel } from '../viewModel/assetDisplay'
import type { useAssetIncidentsViewModel } from '../viewModel/useAssetIncidentViewModels'

type IncidentsViewModel = ReturnType<typeof useAssetIncidentsViewModel>

/** FR-AST-04: lịch sử sự cố, mới nhất trước; không có nút sửa, xóa. */
export function IncidentList({ vm, showAsset = true }: { vm: IncidentsViewModel; showAsset?: boolean }) {
  if (vm.error) return <ErrorState error={vm.error} onRetry={vm.retry} />
  if (vm.loading) {
    return (
      <div role="status" aria-label="Đang tải sự cố">
        <Skeleton className="h-32 w-full rounded-2xl" />
      </div>
    )
  }
  if (vm.rows.length === 0) return <EmptyState icon={ShieldCheck} title="Chưa có sự cố nào" />
  return (
    <>
      <ul className="space-y-2" aria-label="Sự cố">
        {vm.rows.map((incident) => {
          const kind = INCIDENT_KIND_DISPLAY[incident.kind]
          return (
            <li key={incident.id} className="space-y-2 rounded-2xl border bg-card p-4 text-sm shadow-sm">
              <p className="flex flex-wrap items-center gap-2 font-semibold">
                <Badge tone={kind.tone} dot>
                  {kind.label} {incident.quantity}
                </Badge>
                {showAsset && <span className="[overflow-wrap:anywhere]">{incident.asset.name}</span>}
              </p>
              <p className="[overflow-wrap:anywhere]">{incident.description}</p>
              <p className="text-muted-foreground [overflow-wrap:anywhere]">
                Hướng xử lý: {resolutionLabel(incident.resolution)}
                {incident.resolutionNote ? `. ${incident.resolutionNote}` : ''}
              </p>
              {incident.photoUrls.length > 0 && (
                <ul className="flex flex-wrap gap-2" aria-label="Ảnh sự cố">
                  {incident.photoUrls.map((url, index) => (
                    <li key={index}>
                      <img src={url} alt={`Ảnh ${index + 1} của sự cố`} className="size-20 rounded-lg border object-cover" />
                    </li>
                  ))}
                </ul>
              )}
              <p className="text-xs text-muted-foreground">
                {incident.borrower ? `Khi ${incident.borrower.fullName} mượn · ` : ''}
                {incident.reportedBy.fullName} ghi lúc {formatDateTime(incident.reportedAt)}
              </p>
            </li>
          )
        })}
      </ul>
      <Pagination page={vm.page} totalPages={vm.totalPages} totalElements={vm.totalElements} pageSize={vm.pageSize} onPageChange={vm.setPage} className="mt-4" />
    </>
  )
}

/** Sự cố của một tài sản trong sheet chi tiết. */
export function AssetIncidentsSection({ vm }: { vm: IncidentsViewModel }) {
  return (
    <section aria-labelledby="asset-incidents" className="space-y-2 border-t pt-4">
      <h3 id="asset-incidents" className="text-sm font-bold">
        Sự cố ({vm.totalElements})
      </h3>
      <IncidentList vm={vm} showAsset={false} />
    </section>
  )
}
