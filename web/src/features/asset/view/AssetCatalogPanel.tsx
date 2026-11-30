import { Boxes, SearchX } from 'lucide-react'
import type { ReactNode } from 'react'
import { FilterBar, FilterSelect } from '@/shared/ui/FilterMenu'
import { Pagination, SearchInput } from '@/shared/ui/ListControls'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { AssetCategory } from '../model/assetTypes'
import { ASSET_CATEGORY_OPTIONS, assetCategoryLabel } from '../viewModel/assetDisplay'
import type { useAssetCatalogViewModel } from '../viewModel/useAssetViewModels'
import { ConditionBadges } from './ConditionBadges'

type CatalogViewModel = ReturnType<typeof useAssetCatalogViewModel>

function AvailableText({ available, onLoan }: { available: number; onLoan: number }) {
  return (
    <span className="text-xs text-muted-foreground">
      <span className="font-semibold text-foreground tabular-nums">{available}</span> mượn được{onLoan > 0 ? ` - ${onLoan} đang cho mượn` : ''}
    </span>
  )
}

/** FR-AST-01: danh mục tài sản; bảng ở màn rộng, thẻ ở màn hẹp. */
export function AssetCatalogPanel({ vm, empty }: { vm: CatalogViewModel; empty: ReactNode }) {
  return (
    <div>
      <FilterBar
        className="mb-4"
        search={<SearchInput label="Tìm tài sản" placeholder="Tìm theo tên, vị trí…" value={vm.keyword} onValueChange={vm.setKeyword} />}
        active={vm.category ? [{ key: 'category', label: assetCategoryLabel(vm.category), onRemove: () => vm.setCategory('') }] : []}
        onClear={() => vm.setCategory('')}
      >
        <FilterSelect label="Loại" value={vm.category} onValueChange={(value) => vm.setCategory(value as AssetCategory | '')}>
          <option value="">Mọi loại</option>
          {ASSET_CATEGORY_OPTIONS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </FilterSelect>
      </FilterBar>
      {vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.retry} />
      ) : vm.loading ? (
        <div role="status" aria-label="Đang tải tài sản">
          <Skeleton className="h-64 w-full rounded-2xl" />
        </div>
      ) : vm.rows.length === 0 ? (
        vm.filtered ? <EmptyState icon={SearchX} title="Không có tài sản phù hợp" /> : (empty ?? <EmptyState icon={Boxes} title="Chưa có tài sản nào" />)
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-2xl border bg-card shadow-sm md:block">
            <table className="w-full text-sm" aria-label="Danh mục tài sản">
              <thead className="bg-muted/50 text-left text-xs text-muted-foreground">
                <tr>
                  <th className="px-4 py-2.5 font-semibold">Tài sản</th>
                  <th className="px-4 py-2.5 font-semibold">Tình trạng</th>
                  <th className="px-4 py-2.5 font-semibold">Mượn được</th>
                  <th className="px-4 py-2.5 font-semibold">Vị trí, người giữ</th>
                </tr>
              </thead>
              <tbody className="divide-y">
                {vm.rows.map((asset) => (
                  <tr key={asset.id} className="align-top">
                    <td className="max-w-0 px-4 py-3 lg:w-1/3">
                      <button type="button" onClick={() => vm.open(asset.id)} className="text-left font-semibold [overflow-wrap:anywhere] hover:text-primary">
                        {asset.name}
                      </button>
                      <span className="block text-xs text-muted-foreground">
                        {assetCategoryLabel(asset.category)} - {asset.total} chiếc
                      </span>
                    </td>
                    <td className="px-4 py-3">
                      <ConditionBadges quantities={asset.quantities} />
                    </td>
                    <td className="px-4 py-3">
                      <AvailableText available={asset.available} onLoan={asset.onLoan} />
                    </td>
                    <td className="max-w-0 px-4 py-3 [overflow-wrap:anywhere]">
                      {asset.location}
                      <span className="block text-xs text-muted-foreground">{asset.custodian ? `Người giữ: ${asset.custodian.fullName}` : 'Cất ở kho'}</span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <ul className="space-y-2 md:hidden" aria-label="Danh mục tài sản">
            {vm.rows.map((asset) => (
              <li key={asset.id} className="space-y-2 rounded-2xl border bg-card p-4 shadow-sm">
                <button type="button" onClick={() => vm.open(asset.id)} className="block text-left font-semibold [overflow-wrap:anywhere] hover:text-primary">
                  {asset.name}
                </button>
                <p className="text-xs text-muted-foreground [overflow-wrap:anywhere]">
                  {assetCategoryLabel(asset.category)} - {asset.location}
                </p>
                <ConditionBadges quantities={asset.quantities} />
                <AvailableText available={asset.available} onLoan={asset.onLoan} />
              </li>
            ))}
          </ul>
          <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} className="mt-4" />
        </>
      )}
    </div>
  )
}
