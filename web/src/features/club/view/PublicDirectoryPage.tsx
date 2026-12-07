import { motion } from 'motion/react'
import { SearchX } from 'lucide-react'
import { Link } from 'react-router'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { ClubMonogram } from '@/features/account/view/ClubMonogram'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Badge } from '@/shared/ui/Badge'
import { FilterBar, FilterSelect } from '@/shared/ui/FilterMenu'
import { Pagination, SearchInput } from '@/shared/ui/ListControls'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import { useOpenActivitiesViewModel, usePublicDirectoryViewModel } from '../viewModel/usePublicClubViewModels'
import { OpenActivitiesPanel } from './ActivityViews'
import { ClubCover } from './ClubCover'

const TABS = [
  { value: 'clubs', label: 'Câu lạc bộ' },
  { value: 'activities', label: 'Hoạt động đang mở' },
]

/** FR-CLB-05: danh bạ CLB đang hoạt động, ai cũng xem được kể cả khi chưa đăng nhập (SRS 3.5). */
export function PublicDirectoryPage() {
  const [searchParams, setSearchParams] = useQueryParams()
  const tab = searchParams.get('tab') === 'activities' ? 'activities' : 'clubs'
  const activities = useOpenActivitiesViewModel('public', tab === 'activities')
  return (
    <div>
      <PageHeader title="Danh sách CLB" />
      <Tabs value={tab} onValueChange={(value) => setSearchParams(value === 'clubs' ? {} : { tab: value }, { replace: true })}>
        <TabsBar aria-label="Khám phá" active={tab} items={TABS} />
        <TabsContent value="clubs" className="pt-5">
          <ClubsPanel />
        </TabsContent>
        <TabsContent value="activities" className="pt-5">
          <OpenActivitiesPanel vm={activities} />
        </TabsContent>
      </Tabs>
    </div>
  )
}

function ClubsPanel() {
  const vm = usePublicDirectoryViewModel()
  return (
    <div>
      <FilterBar
        className="mb-5"
        search={<SearchInput label="Tìm CLB theo tên" placeholder="Tìm theo tên CLB…" value={vm.keyword} onValueChange={vm.setKeyword} />}
        active={vm.field ? [{ key: 'field', label: vm.field, onRemove: () => vm.setField('') }] : []}
        onClear={() => vm.setField('')}
      >
        <FilterSelect label="Lĩnh vực" value={vm.field} onValueChange={vm.setField}>
          <option value="">Mọi lĩnh vực</option>
          {vm.fields.map((field) => (
            <option key={field} value={field}>
              {field}
            </option>
          ))}
        </FilterSelect>
      </FilterBar>

      {vm.loading ? (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3" role="status" aria-label="Đang tải danh sách CLB">
          {[0, 1, 2].map((item) => (
            <Skeleton key={item} className="h-48 rounded-2xl" />
          ))}
        </div>
      ) : vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.refetch} />
      ) : vm.clubs.length === 0 ? (
        <EmptyState icon={SearchX} title="Không có CLB phù hợp" />
      ) : (
        <>
          <motion.ul
            key={`${vm.page}-${vm.field}`}
            aria-label="Danh sách CLB"
            variants={listVariants}
            initial="initial"
            animate="animate"
            className="mb-5 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3"
          >
            {vm.clubs.map((club) => (
              <motion.li key={club.id} variants={itemVariants} className="min-w-0">
                <Link
                  to={`/explore/${encodeURIComponent(club.id)}`}
                  className="flex h-full flex-col gap-3 overflow-hidden rounded-2xl border bg-card p-5 shadow-sm transition-[border-color,box-shadow,transform] duration-200 hover:-translate-y-0.5 hover:border-primary/40 hover:shadow-lg"
                >
                  <div className="-mx-5 -mt-5 mb-1">
                    <ClubCover coverUrl={club.coverUrl} className="h-24 w-full" />
                  </div>
                  <div className="flex items-start gap-3">
                    <ClubMonogram clubId={club.id} shortName={club.shortName} logoUrl={club.logoUrl} />
                    <div className="min-w-0">
                      <h2 className="font-bold [overflow-wrap:anywhere]">{club.name}</h2>
                      <p className="mt-1 flex flex-wrap items-center gap-1.5">
                        <Badge tone="neutral">{club.field}</Badge>
                        {club.openRecruitmentCount > 0 && (
                          <Badge tone="success">
                            Đang tuyển
                          </Badge>
                        )}
                      </p>
                    </div>
                  </div>
                  <p className="line-clamp-3 text-sm text-muted-foreground">{club.description}</p>
                </Link>
              </motion.li>
            ))}
          </motion.ul>
          <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} />
        </>
      )}

    </div>
  )
}
