import { Boxes, Plus } from 'lucide-react'
import { useState } from 'react'
import { useNavAttention, useNavCount } from '@/features/account/viewModel/useNavCounts'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { Button } from '@/shared/ui/Button'
import { PageHeader } from '@/shared/ui/PageHeader'
import { EmptyState } from '@/shared/ui/StateViews'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import type { AssetDetail } from '../model/assetTypes'
import { useAssetIncidentsViewModel } from '../viewModel/useAssetIncidentViewModels'
import { useAssetLoansViewModel } from '../viewModel/useAssetLoanViewModels'
import { useAssetCatalogViewModel, useUrlParam, type AssetTab } from '../viewModel/useAssetViewModels'
import { AssetCatalogPanel } from './AssetCatalogPanel'
import { AssetDetailSheet } from './AssetDetailSheet'
import { AssetFormSheet } from './AssetFormSheet'
import { AssetLoansPanel } from './AssetLoansPanel'
import { IncidentDialog } from './IncidentDialog'
import { AssetIncidentsSection, IncidentList } from './IncidentList'
import { LoanRequestSheet } from './LoanRequestSheet'

/** FR-AST-01..04: tài sản của CLB; tab Lượt mượn mở thẳng được từ thông báo (`?tab=loans&loan=`). */
export function AssetsPage() {
  const { club } = useCurrentClub()
  const [tabParam, setTabParam] = useUrlParam('tab')
  const catalog = useAssetCatalogViewModel()
  const tab: AssetTab = tabParam === 'loans' ? 'loans' : tabParam === 'incidents' && catalog.canManage ? 'incidents' : 'catalog'
  const loans = useAssetLoansViewModel(tab === 'loans')
  const pendingLoans = useNavCount(club.id, 'assets', catalog.canManage)
  const needsAction = useNavAttention(club.id)
  const [borrowing, setBorrowing] = useState<AssetDetail | null>(null)
  const [incidentFor, setIncidentFor] = useState<AssetDetail | null>(null)
  const incidents = useAssetIncidentsViewModel(null, catalog.canManage && tab === 'incidents')
  const assetIncidents = useAssetIncidentsViewModel(catalog.openedId, catalog.canManage && catalog.openedId !== null)
  return (
    <div>
      <PageHeader
        eyebrow={club.name}
        title="Tài sản"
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
            { value: 'loans', label: catalog.canManage ? 'Lượt mượn' : 'Lượt mượn của tôi', count: catalog.canManage ? pendingLoans : undefined, attention: needsAction('loans') },
            ...(catalog.canManage ? [{ value: 'incidents', label: 'Sự cố' }] : []),
          ]}
        />
        <TabsContent value="catalog">
          <AssetCatalogPanel
            vm={catalog}
            empty={<EmptyState icon={Boxes} title="Chưa có tài sản nào" />}
          />
        </TabsContent>
        <TabsContent value="loans">
          <AssetLoansPanel vm={loans} />
        </TabsContent>
        {catalog.canManage && (
          <TabsContent value="incidents">
            <IncidentList vm={incidents} />
          </TabsContent>
        )}
      </Tabs>
      <AssetDetailSheet
        assetId={catalog.openedId}
        onClose={catalog.close}
        onEdit={catalog.openEdit}
        onBorrow={setBorrowing}
        onRecordIncident={setIncidentFor}
        extra={() => catalog.canManage && <AssetIncidentsSection vm={assetIncidents} />}
      />
      <AssetFormSheet open={catalog.editor.open} editing={catalog.editor.editing} onClose={catalog.closeEditor} onSaved={catalog.afterSave} />
      <LoanRequestSheet asset={borrowing} open={borrowing !== null} onClose={() => setBorrowing(null)} />
      <IncidentDialog asset={incidentFor} open={incidentFor !== null} onOpenChange={(open) => !open && setIncidentFor(null)} />
    </div>
  )
}
