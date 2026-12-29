import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocalSearchParams, useRouter } from 'expo-router'
import { Bell, ExternalLink, Pin } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { Text, View } from 'react-native'
import { blockingError, getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { notificationRepository } from '@/features/notification/model/notificationRepository'
import type { NotificationCategory, NotificationSummary } from '@/features/notification/model/notificationTypes'
import { NOTIFICATION_CATEGORIES, notificationCategoryDisplay } from '@/features/notification/viewModel/notificationDisplay'
import {
  checkFreshNotificationAccess,
  resolveNotificationRoute,
  triggerDemoPushNotification,
} from '@/features/notification/viewModel/pushService'
import { formatDateTime } from '@/shared/format/formatDate'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { BottomSheet } from '@/shared/ui/BottomSheet'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { FilterBar, FilterGroup, FilterSheet } from '@/shared/ui/FilterSheet'
import { LoadMoreFooter, SearchInput } from '@/shared/ui/ListControls'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState, ErrorState, LoadingBlock, RefreshNotice } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'

const readOptions = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'UNREAD', label: 'Chưa đọc' },
] as const

const categoryOptions: Array<{ value: NotificationCategory | 'ALL'; label: string }> = [
  { value: 'ALL', label: 'Tất cả loại' },
  ...NOTIFICATION_CATEGORIES.map((value) => ({ value, label: notificationCategoryDisplay[value].label })),
]

/** FR-NOT-03 & FR-NOT-04: Hộp thông báo (lọc 10 loại, chưa đọc, tìm kiếm, phân trang, mở chi tiết kiểm quyền BR-SEC-02). */
export default function NotificationsScreen() {
  const { open: openParam } = useLocalSearchParams<{ open?: string }>()
  const { colors } = useAppTheme()
  const { user, selectClub, selectStaffEvent, refreshSession } = useSession()
  const router = useRouter()
  const toast = useToast()
  const queryClient = useQueryClient()

  const [keyword, setKeyword] = useState('')
  const [category, setCategory] = useState<NotificationCategory | undefined>(undefined)
  const [unreadOnly, setUnreadOnly] = useState(false)
  const [filterOpen, setFilterOpen] = useState(false)
  const [page, setPage] = useState(0)
  const [openedId, setOpenedId] = useState<string | null>(openParam ?? null)

  useEffect(() => {
    if (openParam) setOpenedId(openParam)
  }, [openParam])

  const search = useDebouncedValue(keyword.trim())
  const listQuery = useQuery({
    queryKey: ['notifications', 'list', { category, unreadOnly, search, page }],
    queryFn: () =>
      notificationRepository.list({
        category,
        unread: unreadOnly,
        q: search || undefined,
        page,
        size: 20,
      }),
  })

  const detailQuery = useQuery({
    queryKey: ['notifications', 'detail', openedId],
    queryFn: () => notificationRepository.get(openedId ?? ''),
    enabled: openedId !== null,
    // Quyền xem có thể đã đổi, nên lần nào mở cũng hỏi lại máy chủ (BR-SEC-02).
    staleTime: 0,
    gcTime: 0,
  })

  const { mutate: markRead } = useMutation({
    mutationFn: notificationRepository.markRead,
    onSuccess: () => {
      for (const part of ['list', 'unreadCount', 'recent']) {
        void queryClient.invalidateQueries({ queryKey: ['notifications', part] })
      }
    },
  })

  const unreadDetailId = detailQuery.data?.readAt === null ? detailQuery.data.id : null
  useEffect(() => {
    if (unreadDetailId) markRead(unreadDetailId)
  }, [unreadDetailId, markRead])

  const markAll = useMutation({
    mutationFn: notificationRepository.markAllRead,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['notifications'] })
      toast.success('Đã đánh dấu đã đọc tất cả thông báo.')
    },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  const sendTestPush = async () => {
    const res = await triggerDemoPushNotification({
      title: 'Clubee: Kết quả tuyển thành viên',
      body: 'Bấm vào thông báo đẩy này để mở thẳng màn hình Đơn ứng tuyển của bạn.',
      category: 'RECRUITMENT',
      target: { type: 'APPLICATION', clubId: null, id: 'rec-photo-2026' },
    })
    if (res.ok) {
      toast.info('Đã đẩy thông báo! Kéo thanh trạng thái Android từ trên xuống và bấm vào để thử deep link.')
    } else {
      toast.error(res.message)
    }
  }

  const openTarget = useMutation({
    mutationFn: () => checkFreshNotificationAccess(detailQuery.data?.target ?? null, user, refreshSession),
    onSuccess: (access) => {
      if (!access.allowed) {
        toast.error(access.reason)
        return
      }
      if (access.switchClubId) selectClub(access.switchClubId)
      else if (access.switchStaffEventId) selectStaffEvent(access.switchStaffEventId)
      setOpenedId(null)
      router.push(access.route)
    },
  })

  const rows = listQuery.data?.content ?? []
  const detail = detailQuery.data ?? null
  const activeCount = (unreadOnly ? 1 : 0) + (category ? 1 : 0)
  const targetRoute = detail ? resolveNotificationRoute(detail.target) : null

  return (
    <ScreenContainer
      edges={['bottom', 'left', 'right']}
      refreshing={listQuery.isRefetching}
      onRefresh={() => void listQuery.refetch()}
    >
      <View className="gap-3.5 pb-6">
        <FilterBar activeCount={activeCount} onOpen={() => setFilterOpen(true)}>
          <SearchInput
            value={keyword}
            onChangeText={(t) => {
              setKeyword(t)
              setPage(0)
            }}
            placeholder="Tìm thông báo…"
          />
        </FilterBar>

        <View className="flex-row gap-2">
          <View className="flex-1">
            <Button size="sm" variant="outline" fullWidth loading={markAll.isPending} onPress={() => markAll.mutate()}>
              Đọc tất cả
            </Button>
          </View>
          {USE_MOCK && (
            <View className="flex-1">
              <Button size="sm" variant="outline" fullWidth onPress={() => void sendTestPush()}>
                Thử Push
              </Button>
            </View>
          )}
          <View className="flex-1">
            <Button size="sm" variant="outline" fullWidth onPress={() => router.push('/notification-settings')}>
              Tùy chọn
            </Button>
          </View>
        </View>

        <RefreshNotice query={listQuery} />
        {listQuery.isPending ? (
          <LoadingBlock label="Đang tải thông báo…" />
        ) : blockingError(listQuery) ? (
          <ErrorState error={listQuery.error} onRetry={() => void listQuery.refetch()} />
        ) : rows.length === 0 ? (
          <EmptyState
            icon={Bell}
            title="Không có thông báo nào"
            description={unreadOnly || category || keyword ? 'Thử bỏ bộ lọc để xem toàn bộ thông báo.' : 'Thông báo từ các CLB của bạn sẽ hiện ở đây.'}
          />
        ) : (
          <View className="gap-2.5">
            {rows.map((item: NotificationSummary) => {
              const catInfo = notificationCategoryDisplay[item.category]
              return (
                <Card
                  key={item.id}
                  onPress={() => setOpenedId(item.id)}
                  style={{
                    borderColor: item.readAt ? colors.border : colors.primary,
                    backgroundColor: item.readAt ? colors.card : colors.primarySoft,
                  }}
                >
                  <View className="gap-1.5">
                    <View className="flex-row items-center justify-between gap-2">
                      <Badge label={catInfo.label} tone={catInfo.tone} />
                      <View className="flex-row items-center gap-1.5">
                        {item.pinned && <Pin size={13} color={colors.primary} />}
                        {!item.readAt && (
                          <View style={{ width: 8, height: 8, borderRadius: 4, backgroundColor: colors.primary }} />
                        )}
                      </View>
                    </View>
                    <Text
                      className={item.readAt ? 'font-semibold text-sm' : 'font-bold text-sm'}
                      style={{ color: colors.foreground }}
                    >
                      {item.title}
                    </Text>
                    <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
                      {item.clubName ? `${item.clubName}, ` : ''}
                      {formatDateTime(item.createdAt)}
                    </Text>
                  </View>
                </Card>
              )
            })}
          </View>
        )}
        {listQuery.data && (
          <LoadMoreFooter
            page={listQuery.data.page}
            totalPages={listQuery.data.totalPages}
            totalElements={listQuery.data.totalElements}
            loading={listQuery.isFetching}
            onPrevPage={() => setPage((p) => Math.max(0, p - 1))}
            onLoadMore={() => setPage((p) => p + 1)}
          />
        )}
      </View>

      <FilterSheet
        open={filterOpen}
        onClose={() => setFilterOpen(false)}
        activeCount={activeCount}
        onClear={() => {
          setUnreadOnly(false)
          setCategory(undefined)
          setPage(0)
        }}
      >
        <FilterGroup
          title="Trạng thái"
          options={readOptions}
          selected={[unreadOnly ? 'UNREAD' : 'ALL']}
          onSelect={(value) => {
            setUnreadOnly(value === 'UNREAD')
            setPage(0)
          }}
        />
        <FilterGroup
          title="Loại thông báo"
          options={categoryOptions}
          selected={[category ?? 'ALL']}
          onSelect={(value) => {
            setCategory(value === 'ALL' ? undefined : value)
            setPage(0)
          }}
        />
      </FilterSheet>

      <BottomSheet
        open={openedId !== null}
        onClose={() => setOpenedId(null)}
        title={detail?.title ?? 'Chi tiết thông báo'}
        description={detail ? `${detail.clubName ? `${detail.clubName}, ` : ''}${formatDateTime(detail.createdAt)}` : undefined}
        footer={
          targetRoute ? (
            <Button
              fullWidth
              rightIcon={<ExternalLink size={16} color={colors.primaryForeground} />}
              loading={openTarget.isPending}
              onPress={() => openTarget.mutate()}
            >
              Mở màn hình liên quan
            </Button>
          ) : undefined
        }
      >
        {detailQuery.isPending ? (
          <LoadingBlock label="Đang kiểm tra quyền và tải nội dung…" />
        ) : detailQuery.error ? (
          <ErrorState error={detailQuery.error} onRetry={() => void detailQuery.refetch()} />
        ) : detail ? (
          <View className="gap-3">
            <View className="flex-row flex-wrap items-center gap-2">
              <Badge label={notificationCategoryDisplay[detail.category].label} tone={notificationCategoryDisplay[detail.category].tone} />
              {detail.sender && (
                <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
                  Người gửi: {detail.sender.fullName}
                </Text>
              )}
            </View>
            <Text className="font-sans text-sm leading-6" style={{ color: colors.foreground }}>
              {detail.body}
            </Text>
          </View>
        ) : null}
      </BottomSheet>
    </ScreenContainer>
  )
}
