import { motion } from 'motion/react'
import { CalendarPlus, CalendarX2, LayoutGrid, Lightbulb, List } from 'lucide-react'
import { listVariants } from '@/shared/motion/presets'
import { Button } from '@/shared/ui/Button'
import { FilterBar, FilterSection, type ActiveFilter } from '@/shared/ui/FilterMenu'
import { FilterChip, Pagination, SearchInput } from '@/shared/ui/ListControls'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import { ViewToggle, type ViewToggleOption } from '@/shared/ui/ViewToggle'
import { useCoHostInvitationsViewModel } from '../viewModel/useCoHostInvitationsViewModel'
import { useEventListViewModel, type EventListLayout, type EventListViewModel } from '../viewModel/useEventListViewModel'
import { EventCard } from './EventCard'
import { EventListView } from './EventListView'
import { EventFormSheet } from './EventFormSheet'
import { SharedEventsPanel } from './SharedEventsPanel'

const layoutOptions: ReadonlyArray<ViewToggleOption<EventListLayout>> = [
  { value: 'cards', label: 'Thẻ', icon: LayoutGrid },
  { value: 'list', label: 'Danh sách', icon: List },
]

function ClubEvents({ vm }: { vm: EventListViewModel }) {
  const selected = vm.filters.find((filter) => filter.key === vm.filterKey)
  const active: ActiveFilter[] = selected && selected.key !== 'all' ? [{ key: 'status', label: selected.label, onRemove: () => vm.setFilterKey('all') }] : []
  return (
    <>
      <FilterBar
        className="mb-5"
        search={<SearchInput label="Tìm sự kiện" placeholder="Tìm theo tên, địa điểm…" value={vm.keyword} onValueChange={vm.setKeyword} />}
        extra={<ViewToggle options={layoutOptions} value={vm.layout} onChange={vm.setLayout} layoutId="event-layout-toggle" />}
        active={active}
        onClear={() => vm.setFilterKey('all')}
      >
        <FilterSection title="Trạng thái">
          {vm.filters.map((filter) => (
            <FilterChip key={filter.key} label={filter.label} selected={vm.filterKey === filter.key} onToggle={() => vm.setFilterKey(filter.key)} />
          ))}
        </FilterSection>
      </FilterBar>

      {vm.loading && (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" role="status" aria-label="Đang tải sự kiện">
          {[0, 1, 2].map((item) => (
            <Skeleton key={item} className="h-80 rounded-2xl" />
          ))}
        </div>
      )}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {!vm.loading && !vm.error && vm.events.length === 0 && (
        <EmptyState icon={CalendarX2} title="Chưa có sự kiện phù hợp" />
      )}
      {!vm.loading && vm.events.length > 0 && vm.layout === 'list' && <EventListView events={vm.events} animationKey={`${vm.filterKey}-${vm.page}`} />}
      {!vm.loading && vm.events.length > 0 && vm.layout === 'cards' && (
        <motion.ul
          key={`${vm.filterKey}-${vm.page}`}
          variants={listVariants}
          initial="initial"
          animate="animate"
          className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-3"
        >
          {vm.events.map((event) => (
            <EventCard key={event.id} event={event} />
          ))}
        </motion.ul>
      )}
      <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} />
    </>
  )
}

export function EventListPage() {
  const vm = useEventListViewModel()
  const shared = useCoHostInvitationsViewModel(vm.clubId, vm.canViewShared)

  return (
    <div>
      <PageHeader
        eyebrow={vm.clubName}
        title="Sự kiện"
        actions={
          vm.formMode && (
            <Button onClick={() => vm.setFormOpen(true)}>
              {vm.formMode === 'create' ? <CalendarPlus aria-hidden /> : <Lightbulb aria-hidden />}
              {vm.formMode === 'create' ? 'Tạo sự kiện' : 'Đề xuất sự kiện'}
            </Button>
          )
        }
      />

      {vm.canViewShared ? (
        <Tabs value={vm.tab} onValueChange={vm.setTab}>
          <TabsBar
            aria-label="Nhóm sự kiện"
            active={vm.tab}
            className="mb-5"
            items={[
              { value: 'club', label: 'Sự kiện của CLB', count: vm.tabCounts.club },
              { value: 'shared', label: 'Sự kiện chung', count: vm.tabCounts.shared },
            ]}
          />
          <TabsContent value="club">
            <ClubEvents vm={vm} />
          </TabsContent>
          <TabsContent value="shared">
            <SharedEventsPanel vm={shared} />
          </TabsContent>
        </Tabs>
      ) : (
        <ClubEvents vm={vm} />
      )}

      {vm.formMode && <EventFormSheet clubId={vm.clubId} clubName={vm.clubName} mode={vm.formMode} open={vm.formOpen} onOpenChange={vm.setFormOpen} />}
    </div>
  )
}
