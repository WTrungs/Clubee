import { motion } from 'motion/react'
import { BellOff, CheckCheck, SearchX, Settings2 } from 'lucide-react'
import { Link } from 'react-router'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Button } from '@/shared/ui/Button'
import { FilterBar, FilterSection } from '@/shared/ui/FilterMenu'
import { FilterChip, Pagination, SearchInput } from '@/shared/ui/ListControls'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { Tabs, TabsBar } from '@/shared/ui/Tabs'
import { NOTIFICATION_CATEGORIES, notificationCategoryDisplay } from '../viewModel/notificationDisplay'
import { useNotificationInboxViewModel } from '../viewModel/useNotificationInboxViewModel'
import { NotificationDetailSheet } from './NotificationDetailSheet'
import { NotificationItem } from './NotificationItem'
import { SentAnnouncementsPanel } from './SentAnnouncementsPanel'

/** FR-NOT-03: hộp thông báo gộp mọi CLB. */
export function NotificationsPage() {
  const vm = useNotificationInboxViewModel()
  return (
    <div>
      <PageHeader
        title="Thông báo"
        actions={
          <>
            <Button variant="outline" onClick={vm.markAllRead} loading={vm.markingAll} disabled={vm.unreadCount === 0} className="w-full sm:w-auto">
              <CheckCheck aria-hidden />
              Đánh dấu đã đọc tất cả
            </Button>
            <Button asChild variant="ghost" className="w-full sm:w-auto">
              <Link to="/settings?tab=notifications">
                <Settings2 aria-hidden />
                Tùy chọn
              </Link>
            </Button>
          </>
        }
      />

      <Tabs value={vm.tab} onValueChange={vm.setTab}>
        <TabsBar
          aria-label="Lọc thông báo"
          active={vm.tab}
          items={[
            { value: 'all', label: 'Tất cả' },
            { value: 'unread', label: 'Chưa đọc', count: vm.unreadCount },
            ...(vm.hasSent || vm.tab === 'sent' ? [{ value: 'sent', label: 'Đã gửi' }] : []),
          ]}
        />
      </Tabs>

      {vm.tab === 'sent' ? (
        <SentAnnouncementsPanel />
      ) : (
        <>

      <FilterBar
        className="mt-4"
        search={<SearchInput label="Tìm thông báo" placeholder="Tìm theo tiêu đề, tên CLB…" value={vm.keyword} onValueChange={vm.setKeyword} />}
        active={vm.category ? [{ key: 'category', label: notificationCategoryDisplay[vm.category].label, onRemove: () => vm.category && vm.toggleCategory(vm.category) }] : []}
        onClear={() => vm.category && vm.toggleCategory(vm.category)}
      >
        <FilterSection title="Loại thông báo">
          {NOTIFICATION_CATEGORIES.map((category) => (
            <FilterChip key={category} label={notificationCategoryDisplay[category].label} selected={vm.category === category} onToggle={() => vm.toggleCategory(category)} />
          ))}
        </FilterSection>
      </FilterBar>

      <section className="mt-4 rounded-2xl border bg-card p-2 shadow-sm">
        {vm.loading && (
          <div className="space-y-2 p-2" role="status" aria-label="Đang tải thông báo">
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
          </div>
        )}
        {vm.error && !vm.loading && <ErrorState error={vm.error} onRetry={vm.retry} className="border-0" />}
        {!vm.loading && !vm.error && vm.items.length === 0 && (
          <EmptyState
            icon={vm.filtered ? SearchX : BellOff}
            title={vm.filtered ? 'Không có thông báo phù hợp' : 'Chưa có thông báo nào'}
            className="border-0"
          />
        )}
        {!vm.error && vm.items.length > 0 && (
          <motion.ul key={`${vm.tab}-${vm.category ?? ''}-${vm.page}`} variants={listVariants} initial="initial" animate="animate" className="divide-y">
            {vm.items.map((item) => (
              <motion.li key={item.id} variants={itemVariants} className="py-1">
                <NotificationItem item={item} onOpen={vm.open} />
              </motion.li>
            ))}
          </motion.ul>
        )}
      </section>

      <Pagination className="mt-4" page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} />
        </>
      )}
      <NotificationDetailSheet id={vm.openedId} onClose={vm.closeDetail} />
    </div>
  )
}
