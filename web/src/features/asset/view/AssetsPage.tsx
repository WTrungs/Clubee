import { Boxes, Plus } from 'lucide-react'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { Button } from '@/shared/ui/Button'
import { PageHeader } from '@/shared/ui/PageHeader'
import { EmptyState } from '@/shared/ui/StateViews'
import { useAssetCatalogViewModel } from '../viewModel/useAssetViewModels'
import { AssetCatalogPanel } from './AssetCatalogPanel'
import { AssetDetailSheet } from './AssetDetailSheet'
import { AssetFormSheet } from './AssetFormSheet'

/** FR-AST-01..04: tài sản của CLB. */
export function AssetsPage() {
  const { club } = useCurrentClub()
  const catalog = useAssetCatalogViewModel()
  return (
    <div>
      <PageHeader
        eyebrow={club.name}
        title="Tài sản"
        description={catalog.canManage ? 'Nhập, theo dõi tình trạng và người giữ tài sản của CLB.' : 'Tài sản của CLB và số chiếc còn mượn được.'}
        actions={
          catalog.canManage && (
            <Button onClick={catalog.openCreate}>
              <Plus aria-hidden />
              Thêm tài sản
            </Button>
          )
        }
      />
      <AssetCatalogPanel
        vm={catalog}
        empty={<EmptyState icon={Boxes} title="Chưa có tài sản nào" description={catalog.canManage ? 'Bấm Thêm tài sản để nhập tài sản đầu tiên.' : 'CLB chưa nhập tài sản nào.'} />}
      />
      <AssetDetailSheet assetId={catalog.openedId} onClose={catalog.close} onEdit={catalog.openEdit} />
      <AssetFormSheet open={catalog.editor.open} editing={catalog.editor.editing} onClose={catalog.closeEditor} onSaved={catalog.afterSave} />
    </div>
  )
}
