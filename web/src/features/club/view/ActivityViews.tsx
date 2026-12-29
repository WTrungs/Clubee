import { motion } from 'motion/react'
import { CalendarClock, CalendarSearch, ClipboardList, Globe, MapPin } from 'lucide-react'
import { Link } from 'react-router'
import { formatEventTime } from '@/features/event/viewModel/eventDisplay'
import { formatDateTime } from '@/shared/format/formatDate'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Badge } from '@/shared/ui/Badge'
import { FilterBar, FilterSelect } from '@/shared/ui/FilterMenu'
import { Pagination, SearchInput } from '@/shared/ui/ListControls'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { OpenActivity, PublicActivitySummary } from '../model/clubTypes'
import { OPEN_ACTIVITY_TYPE_LABEL, type useOpenActivitiesViewModel } from '../viewModel/usePublicClubViewModels'

function Place({ format, location }: { format: PublicActivitySummary['format']; location: string | null }) {
  return (
    <span className="flex items-center gap-1.5 text-sm text-muted-foreground">
      {format === 'ONLINE' ? <Globe aria-hidden className="size-4 shrink-0" /> : <MapPin aria-hidden className="size-4 shrink-0" />}
      <span className="[overflow-wrap:anywhere]">{format === 'ONLINE' ? 'Trực tuyến' : (location ?? 'Chưa có địa điểm')}</span>
    </span>
  )
}

export function PublicActivityCard({ activity }: { activity: PublicActivitySummary }) {
  return (
    <article aria-labelledby={`activity-${activity.id}`} className="flex h-full min-w-0 flex-col gap-2 rounded-2xl border bg-card p-4 shadow-sm">
      <h3 id={`activity-${activity.id}`} className="font-semibold [overflow-wrap:anywhere]">
        {activity.name}
      </h3>
      <span className="flex items-center gap-1.5 text-sm text-muted-foreground">
        <CalendarClock aria-hidden className="size-4 shrink-0" />
        {formatEventTime(activity)}
      </span>
      <Place format={activity.format} location={activity.location} />
      {activity.excerpt && <p className="line-clamp-3 text-sm">{activity.excerpt}</p>}
    </article>
  )
}

function OpenActivityCard({ activity }: { activity: OpenActivity }) {
  const href = activity.type === 'EVENT' ? `/explore/events/${encodeURIComponent(activity.id)}` : `/recruitments/${encodeURIComponent(activity.id)}`
  return (
    <Link
      to={href}
      className="flex h-full min-w-0 flex-col gap-2 rounded-2xl border bg-card p-4 shadow-sm transition-[border-color,box-shadow] hover:border-primary/40 hover:shadow-md"
    >
      <span className="flex flex-wrap items-center gap-1.5">
        <Badge tone={activity.type === 'EVENT' ? 'info' : 'success'}>{OPEN_ACTIVITY_TYPE_LABEL[activity.type]}</Badge>
        <Badge tone="neutral">{activity.clubField}</Badge>
      </span>
      <span className="font-semibold [overflow-wrap:anywhere]">{activity.name}</span>
      <span className="text-sm font-medium [overflow-wrap:anywhere]">{activity.clubName}</span>
      {activity.type === 'EVENT' ? (
        <>
          <span className="flex items-center gap-1.5 text-sm text-muted-foreground">
            <CalendarClock aria-hidden className="size-4 shrink-0" />
            {formatEventTime(activity)}
          </span>
          <Place format={activity.format} location={activity.location} />
          {activity.registrationDeadline && <span className="text-sm text-muted-foreground">Hạn đăng ký: {formatDateTime(activity.registrationDeadline)}</span>}
        </>
      ) : (
        <>
          <span className="flex items-center gap-1.5 text-sm text-muted-foreground">
            <ClipboardList aria-hidden className="size-4 shrink-0" />
            Nhận đơn đến {formatDateTime(activity.closesAt)}
          </span>
          {activity.departments.length > 0 && <span className="text-sm text-muted-foreground [overflow-wrap:anywhere]">Tuyển: {activity.departments.map((name) => `Ban ${name}`).join(', ')}</span>}
        </>
      )}
    </Link>
  )
}

export function OpenActivitiesPanel({ vm }: { vm: ReturnType<typeof useOpenActivitiesViewModel> }) {
  const active = [
    ...(vm.type ? [{ key: 'type', label: OPEN_ACTIVITY_TYPE_LABEL[vm.type], onRemove: () => vm.setType('') }] : []),
    ...(vm.field ? [{ key: 'field', label: vm.field, onRemove: () => vm.setField('') }] : []),
  ]
  return (
    <div>
      <FilterBar
        className="mb-5"
        search={<SearchInput label="Tìm hoạt động" placeholder="Tìm theo tên hoạt động, tên CLB…" value={vm.keyword} onValueChange={vm.setKeyword} />}
        active={active}
        onClear={() => {
          vm.setType('')
          vm.setField('')
        }}
      >
        <FilterSelect label="Loại" value={vm.type} onValueChange={vm.setType}>
          <option value="">Mọi loại</option>
          <option value="EVENT">{OPEN_ACTIVITY_TYPE_LABEL.EVENT}</option>
          <option value="RECRUITMENT">{OPEN_ACTIVITY_TYPE_LABEL.RECRUITMENT}</option>
        </FilterSelect>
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
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3" role="status" aria-label="Đang tải hoạt động">
          {[0, 1, 2].map((item) => (
            <Skeleton key={item} className="h-40 rounded-2xl" />
          ))}
        </div>
      ) : vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.refetch} />
      ) : vm.activities.length === 0 ? (
        <EmptyState icon={CalendarSearch} title={vm.scope === 'member' ? 'Chưa có hoạt động nào đang mở ở các CLB bạn chưa tham gia' : 'Chưa có hoạt động nào đang mở'} />
      ) : (
        <>
          <motion.ul
            key={`${vm.page}-${vm.type}-${vm.field}`}
            aria-label="Hoạt động đang mở"
            variants={listVariants}
            initial="initial"
            animate="animate"
            className="mb-5 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3"
          >
            {vm.activities.map((activity) => (
              <motion.li key={`${activity.type}-${activity.id}`} variants={itemVariants} className="min-w-0">
                <OpenActivityCard activity={activity} />
              </motion.li>
            ))}
          </motion.ul>
          <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} />
        </>
      )}
    </div>
  )
}
