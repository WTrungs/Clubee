import { Boxes, Plus } from 'lucide-react'
import { useState } from 'react'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { Button } from '@/shared/ui/Button'
import { PageHeader } from '@/shared/ui/PageHeader'
import { EmptyState } from '@/shared/ui/StateViews'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import type { AssetDetail } from '../model/assetTypes'
import { useAssetLoansViewModel } from '../viewModel/useAssetLoanViewModels'
import { useAssetCatalogViewModel, useUrlParam, type AssetTab } from '../viewModel/useAssetViewModels'
import { AssetCatalogPanel } from './AssetCatalogPanel'
import { AssetDetailSheet } from './AssetDetailSheet'
import { AssetFormSheet } from './AssetFormSheet'
import { AssetLoansPanel } from './AssetLoansPanel'
import { LoanRequestSheet } from './LoanRequestSheet'

/** FR-AST-01..04: tài sản của CLB; tab Lượt mượn mở thẳng được từ thông báo (`?tab=loans&loan=`). */
export function AssetsPage() {
  const { club } = useCurrentClub()
  const [tabParam, setTabParam] = useUrlParam('tab')
  const tab: AssetTab = tabParam === 'loans' ? 'loans' : 'catalog'
  const catalog = useAssetCatalogViewModel()
  const loans = useAssetLoansViewModel(tab === 'loans')
  const [borrowing, setBorrowing] = useState<AssetDetail | null>(null)
  return (
    <div>
      <PageHeader
        eyebrow={club.name}
        title="Tài sản"
        description={catalog.canManage ? 'Nhập tài sản, duyệt cho mượn, nhận trả và theo dõi tình trạng.' : 'Tài sản của CLB, số chiếc còn mượn được và lượt mượn của bạn.'}
        actions={
          catalog.canManage && (
            <Button onClick={catalog.openCreate}>
              <Plus aria-hidden />
              Thêm tài sản
            </Button>
          )
        }
      />
      <Tabs value={tab} onValueChange={(value) => setTabParam(value === 'catalog' ? null : value)}>
        <TabsBar
          aria-label="Tài sản"
          active={tab}
          className="mb-5"
          items={[
            { value: 'catalog', label: 'Danh mục' },
            { value: 'loans', label: catalog.canManage ? 'Lượt mượn' : 'Lượt mượn của tôi' },
          ]}
        />
        <TabsContent value="catalog">
          <AssetCatalogPanel
            vm={catalog}
            empty={<EmptyState icon={Boxes} title="Chưa có tài sản nào" description={catalog.canManage ? 'Bấm Thêm tài sản để nhập tài sản đầu tiên.' : 'CLB chưa nhập tài sản nào.'} />}
          />
        </TabsContent>
        <TabsContent value="loans">
          <AssetLoansPanel vm={loans} />
        </TabsContent>
      </Tabs>
      <AssetDetailSheet assetId={catalog.openedId} onClose={catalog.close} onEdit={catalog.openEdit} onBorrow={setBorrowing} />
      <AssetFormSheet open={catalog.editor.open} editing={catalog.editor.editing} onClose={catalog.closeEditor} onSaved={catalog.afterSave} />
      <LoanRequestSheet asset={borrowing} open={borrowing !== null} onClose={() => setBorrowing(null)} />
    </div>
  )
}
