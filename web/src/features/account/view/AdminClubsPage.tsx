import { motion } from 'motion/react'
import { SearchX } from 'lucide-react'
import { clubStatusDisplay } from '@/features/club/viewModel/clubStatusDisplay'
import type { ClubStatus } from '@/features/club/model/clubTypes'
import { formatDate } from '@/shared/format/formatDate'
import { cn } from '@/shared/lib/cn'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Badge } from '@/shared/ui/Badge'
import { FilterBar, FilterSelect } from '@/shared/ui/FilterMenu'
import { Pagination, SearchInput } from '@/shared/ui/ListControls'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { ClubMonogram } from './ClubMonogram'
import { useAdminClubsViewModel } from '../viewModel/useAdminClubsViewModel'

const STATUSES = Object.keys(clubStatusDisplay) as ClubStatus[]

export function AdminClubsPage() {
  const vm = useAdminClubsViewModel()
  return (
    <div>
      <PageHeader eyebrow="Quản trị hệ thống" title="CLB" />
      <FilterBar
        className="mb-3"
        search={<SearchInput label="Tìm CLB" placeholder="Tìm theo tên CLB…" value={vm.keyword} onValueChange={vm.setKeyword} />}
        active={vm.status ? [{ key: 'status', label: clubStatusDisplay[vm.status].label, onRemove: () => vm.setStatus('') }] : []}
        onClear={() => vm.setStatus('')}
      >
        <FilterSelect label="Trạng thái" value={vm.status} onValueChange={(value) => vm.setStatus(value as ClubStatus | '')}>
          <option value="">Mọi trạng thái</option>
          {STATUSES.map((status) => (
            <option key={status} value={status}>
              {clubStatusDisplay[status].label}
            </option>
          ))}
        </FilterSelect>
      </FilterBar>
      {!vm.loading && !vm.error && <p className="mb-3 text-sm text-muted-foreground">{vm.totalElements} CLB</p>}
      {vm.loading && (
        <div className="space-y-3" role="status" aria-label="Đang tải danh sách CLB">
          <Skeleton className="h-20 rounded-2xl" />
          <Skeleton className="h-20 rounded-2xl" />
        </div>
      )}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {!vm.loading && !vm.error && vm.clubs.length === 0 && <EmptyState icon={SearchX} title="Không có CLB phù hợp" />}
      {vm.clubs.length > 0 && (
        <motion.ul
          key={vm.page}
          variants={listVariants}
          initial="initial"
          animate="animate"
          aria-label="Danh sách CLB"
          aria-busy={vm.refreshing || undefined}
          className={cn('space-y-3 transition-opacity duration-200', vm.refreshing && 'pointer-events-none opacity-60')}
        >
          {vm.clubs.map((club) => (
            <motion.li key={club.id} variants={itemVariants} className="flex items-center gap-3 rounded-2xl border bg-card p-4 shadow-sm">
              <ClubMonogram clubId={club.id} shortName={club.shortName} logoUrl={club.logoUrl} />
              <div className="min-w-0 flex-1 space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <p className="font-semibold [overflow-wrap:anywhere]">{club.name}</p>
                  <Badge tone={clubStatusDisplay[club.status].tone}>{clubStatusDisplay[club.status].label}</Badge>
                </div>
                <p className="text-xs text-muted-foreground">
                  {club.field} - {club.memberCount} thành viên - Thành lập {formatDate(club.foundedOn)}
                </p>
              </div>
            </motion.li>
          ))}
        </motion.ul>
      )}
      {!vm.error && <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} className="mt-5" />}
    </div>
  )
}
