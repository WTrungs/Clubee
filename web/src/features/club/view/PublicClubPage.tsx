import { motion } from 'motion/react'
import { ArrowLeft, Building2, CalendarClock, CalendarHeart, History, LogIn, MapPin, Send, UserPlus, Users } from 'lucide-react'
import { Link, useParams } from 'react-router'
import { ApiError } from '@/api/apiError'
import { formatEventTime, publicSeatsText } from '@/features/event/viewModel/eventDisplay'
import { NewsCover } from '@/features/news/view/NewsCover'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { cn } from '@/shared/lib/cn'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { usePublicClubViewModel } from '../viewModel/usePublicClubViewModels'
import { PublicActivityCard } from './ActivityViews'
import { ClubContactList } from './ClubContactList'
import { ClubCover } from './ClubCover'

/** FR-CLB-05, 07: thông tin công khai, sự kiện mở cho khách, đợt tuyển đang mở, tin đã xuất bản; không có cơ cấu, người giữ chức vụ. */
export function PublicClubPage() {
  const { clubId = '' } = useParams()
  const vm = usePublicClubViewModel(clubId)
  const club = vm.club

  return (
    <div className="space-y-6">
      <Link to="/explore" className="inline-flex items-center gap-1.5 text-sm font-semibold text-muted-foreground hover:text-foreground">
        <ArrowLeft aria-hidden className="size-4" />
        Danh sách CLB
      </Link>

      {vm.loading && (
        <div role="status" aria-label="Đang tải thông tin CLB" className="space-y-4">
          <Skeleton className="h-40 rounded-2xl" />
          <Skeleton className="h-32 rounded-2xl" />
        </div>
      )}
      {vm.error instanceof ApiError && vm.error.status === 404 ? (
        <EmptyState
          icon={Building2}
          title="Không tìm thấy CLB, hoặc CLB không còn hoạt động"
          action={
            <Button asChild variant="outline" size="sm">
              <Link to="/explore">Về danh sách CLB</Link>
            </Button>
          }
        />
      ) : vm.error ? (
        <ErrorState
          error={vm.error}
          onRetry={vm.refetch}
          action={
            <Button asChild variant="outline" size="sm">
              <Link to="/explore">Về danh sách CLB</Link>
            </Button>
          }
        />
      ) : null}

      {club && (
        <>
          <section
            className={cn(
              'relative isolate overflow-hidden rounded-3xl bg-brand p-6 text-brand-foreground sm:p-8',
              club.coverUrl && 'flex min-h-80 flex-col justify-end sm:min-h-96',
            )}
          >
            {club.coverUrl && (
              <>
                <ClubCover coverUrl={club.coverUrl} className="absolute inset-0 -z-10 size-full" />
                <span aria-hidden className="absolute inset-0 -z-10 bg-linear-to-t from-brand via-brand/80 to-brand/20" />
              </>
            )}
            <div className="w-full space-y-3">
              <h1 className="text-2xl font-extrabold tracking-tight text-balance [overflow-wrap:anywhere] sm:text-4xl">{club.name}</h1>
              <p className="max-w-2xl text-sm whitespace-pre-line opacity-90 [overflow-wrap:anywhere] sm:text-base">{club.description}</p>
              <div className="flex flex-wrap items-center gap-2 pt-1 text-xs font-bold">
                <span className="rounded-full bg-brand-foreground/15 px-3 py-1">{club.field}</span>
              </div>
            </div>
          </section>

          <section aria-labelledby="public-club-contacts" className="rounded-2xl border bg-card p-5 shadow-sm">
            <h2 id="public-club-contacts" className="mb-2 text-sm font-bold">
              Liên hệ
            </h2>
            <ClubContactList contacts={club} emptyText="CLB chưa công bố liên hệ." />
          </section>

          {club.ongoingActivities.length > 0 && (
            <section aria-labelledby="public-ongoing" className="space-y-3">
              <h2 id="public-ongoing" className="text-lg font-bold">
                Đang diễn ra
              </h2>
              <ul className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                {club.ongoingActivities.map((activity) => (
                  <li key={activity.id}>
                    <PublicActivityCard activity={activity} />
                  </li>
                ))}
              </ul>
            </section>
          )}

          <section aria-labelledby="public-guest-events" className="space-y-3">
            <h2 id="public-guest-events" className="text-lg font-bold">
              Sự kiện mở cho khách
            </h2>
            {club.guestEvents.length === 0 ? (
              <EmptyState icon={CalendarHeart} title="Chưa có sự kiện nào mở cho khách" />
            ) : (
              <ul className="grid grid-cols-1 gap-3">
                {club.guestEvents.map((event) => (
                  <li key={event.id}>
                    <Link
                      to={`/explore/events/${encodeURIComponent(event.id)}`}
                      className="flex h-full min-w-0 flex-col gap-2 rounded-2xl border bg-card p-4 shadow-sm transition-colors hover:border-primary/40"
                    >
                      <span className="font-semibold [overflow-wrap:anywhere]">{event.name}</span>
                      <span className="flex items-center gap-1.5 text-sm text-muted-foreground">
                        <CalendarClock aria-hidden className="size-4 shrink-0" />
                        {formatEventTime(event)}
                      </span>
                      {event.location && (
                        <span className="flex items-center gap-1.5 text-sm text-muted-foreground">
                          <MapPin aria-hidden className="size-4 shrink-0" />
                          <span className="[overflow-wrap:anywhere]">{event.location}</span>
                        </span>
                      )}
                      <Badge tone={event.seatsLeft === 0 ? 'warning' : 'success'} className="self-start">
                        {publicSeatsText(event)}
                      </Badge>
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section aria-labelledby="public-recruitments" className="space-y-3">
            <h2 id="public-recruitments" className="text-lg font-bold">
              Đợt tuyển đang nhận đơn
            </h2>
            {club.openRecruitments.length === 0 ? (
              <EmptyState icon={Users} title="Chưa có đợt tuyển nào đang mở" />
            ) : (
              <motion.ul variants={listVariants} initial="initial" animate="animate" className="grid grid-cols-1 gap-3">
                {club.openRecruitments.map((recruitment) => (
                  <motion.li key={recruitment.id} variants={itemVariants} className="flex min-w-0 flex-col gap-3 rounded-2xl border bg-card p-4 shadow-sm sm:flex-row sm:items-center sm:justify-between">
                    <div className="min-w-0 space-y-3">
                      <div className="min-w-0 space-y-1">
                        <h3 className="font-semibold [overflow-wrap:anywhere]">{recruitment.name}</h3>
                        <p className="flex items-center gap-1.5 text-sm text-muted-foreground">
                          <CalendarClock aria-hidden className="size-4 shrink-0" />
                          Nhận đơn đến {formatDateTime(recruitment.closesAt)}
                        </p>
                      </div>
                      <p className="flex flex-wrap gap-1.5">
                        {recruitment.departments.map((department) => (
                          <Badge key={department.id} tone="info">
                            Ban {department.name}: {department.quota} chỉ tiêu
                          </Badge>
                        ))}
                      </p>
                    </div>
                    <Button asChild className="self-start sm:self-center">
                      <Link to={`/recruitments/${encodeURIComponent(recruitment.id)}`} aria-label={`Nộp đơn: ${recruitment.name}`}>
                        <Send aria-hidden />
                        Nộp đơn
                      </Link>
                    </Button>
                  </motion.li>
                ))}
              </motion.ul>
            )}
          </section>

          <section aria-labelledby="public-past" className="space-y-3">
            <h2 id="public-past" className="text-lg font-bold">
              Đã tổ chức
              {vm.pastTotal > 0 && <span className="ml-2 text-sm font-semibold text-muted-foreground">{vm.pastTotal} hoạt động</span>}
            </h2>
            {vm.pastLoading ? (
              <div role="status" aria-label="Đang tải hoạt động đã tổ chức">
                <Skeleton className="h-32 rounded-2xl" />
              </div>
            ) : vm.pastError ? (
              <ErrorState error={vm.pastError} onRetry={vm.retryPast} />
            ) : vm.past.length === 0 ? (
              <EmptyState icon={History} title="CLB chưa công bố hoạt động nào đã tổ chức" />
            ) : (
              <>
                <ul aria-label="Hoạt động đã tổ chức" className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
                  {vm.past.map((activity) => (
                    <li key={activity.id}>
                      <PublicActivityCard activity={activity} />
                    </li>
                  ))}
                </ul>
                {vm.hasMorePast && (
                  <Button variant="outline" className="w-full sm:w-auto" disabled={vm.loadingMorePast} onClick={vm.loadMorePast}>
                    {vm.loadingMorePast ? 'Đang tải…' : 'Xem thêm'}
                  </Button>
                )}
              </>
            )}
          </section>

          {club.news.length > 0 && (
            <section aria-labelledby="public-news" className="space-y-3">
              <h2 id="public-news" className="text-lg font-bold">
                Tin tức
              </h2>
              <ul className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {club.news.map((news) => (
                  <li key={news.id}>
                    <Link
                      to={`/explore/${encodeURIComponent(club.id)}/news/${encodeURIComponent(news.id)}`}
                      className="flex h-full flex-col overflow-hidden rounded-2xl border bg-card shadow-sm transition-colors hover:border-primary/40"
                    >
                      {news.imageUrl && <NewsCover imageUrl={news.imageUrl} />}
                      <span className="flex flex-1 flex-col gap-1.5 p-4">
                        <span className="line-clamp-2 font-semibold">{news.title}</span>
                        <span className="line-clamp-3 text-sm text-muted-foreground">{news.excerpt}</span>
                        <span className="mt-auto pt-1 text-xs text-muted-foreground">{formatDate(news.publishedAt)}</span>
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {!vm.isAdmin && (
            <section className="flex flex-col gap-3 rounded-2xl border border-dashed bg-card/60 p-4 sm:flex-row sm:items-center sm:justify-between">
              <p className="text-sm text-muted-foreground">
                {vm.signedIn ? 'Muốn gia nhập mà không qua đợt tuyển? Gửi yêu cầu ở trang Tìm CLB.' : 'Đăng nhập để gửi yêu cầu gia nhập hoặc nộp đơn tuyển thành viên.'}
              </p>
              <Button asChild variant="outline" className="shrink-0">
                {vm.signedIn ? (
                  <Link to="/directory">
                    <UserPlus aria-hidden />
                    Xin gia nhập
                  </Link>
                ) : (
                  <Link to="/login" state={{ from: '/directory' }}>
                    <LogIn aria-hidden />
                    Đăng nhập để tham gia
                  </Link>
                )}
              </Button>
            </section>
          )}
        </>
      )}
    </div>
  )
}
