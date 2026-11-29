import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocalSearchParams, useRouter } from 'expo-router'
import { Bell, BellRing, CheckCheck, ExternalLink, Pin, SlidersHorizontal } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { Pressable, ScrollView, Text, View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { notificationRepository } from '@/features/notification/model/notificationRepository'
import type { NotificationCategory, NotificationSummary } from '@/features/notification/model/notificationTypes'
import { NOTIFICATION_CATEGORIES, notificationCategoryDisplay } from '@/features/notification/viewModel/notificationDisplay'
import {
  checkNotificationAccess,
  resolveNotificationRoute,
  triggerDemoPushNotification,
} from '@/features/notification/viewModel/pushService'
import { formatDateTime } from '@/shared/format/formatDate'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { BottomSheet } from '@/shared/ui/BottomSheet'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { FilterChip, LoadMoreFooter, SearchInput } from '@/shared/ui/ListControls'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState, ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'

/** FR-NOT-03 & FR-NOT-04: Hộp thông báo (lọc 10 loại, chưa đọc, tìm kiếm, phân trang, mở chi tiết kiểm quyền BR-SEC-02). */
export default function NotificationsScreen() {
  const { open: openParam } = useLocalSearchParams<{ open?: string }>()
  const { colors } = useAppTheme()
  const { user, selectClub, selectStaffEvent } = useSession()
  const router = useRouter()
  const toast = useToast()
  const queryClient = useQueryClient()

  const [keyword, setKeyword] = useState('')
  const [category, setCategory] = useState<NotificationCategory | undefined>(undefined)
  const [unreadOnly, setUnreadOnly] = useState(false)
  const [page, setPage] = useState(0)
  const [openedId, setOpenedId] = useState<string | null>(openParam ?? null)

  useEffect(() => {
    if (openParam) setOpenedId(openParam)
  }, [openParam])

  const listQuery = useQuery({
    queryKey: ['notifications', 'list', { category, unreadOnly, keyword: keyword.trim(), page }],
    queryFn: () =>
      notificationRepository.list({
        category,
        unread: unreadOnly,
        q: keyword.trim() || undefined,
        page,
        size: 20,
      }),
  })

  const detailQuery = useQuery({
    queryKey: ['notifications', 'detail', openedId],
    queryFn: () => notificationRepository.get(openedId ?? ''),
    enabled: openedId !== null,
  })

  useEffect(() => {
    if (detailQuery.data) {
      void queryClient.invalidateQueries({ queryKey: ['notifications', 'list'] })
      void queryClient.invalidateQueries({ queryKey: ['notifications', 'unreadCount'] })
      void queryClient.invalidateQueries({ queryKey: ['notifications', 'recent'] })
    }
  }, [detailQuery.data, queryClient])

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
      title: 'Clubee · Kết quả tuyển thành viên',
      body: 'Bấm vào thông báo đẩy này để mở thẳng màn hình Đơn ứng tuyển của bạn (FR-NOT-04).',
      category: 'RECRUITMENT',
      target: { type: 'APPLICATION', clubId: null, id: 'rec-photo-2026' },
    })
    if (res.ok) {
      toast.info('Đã đẩy thông báo! Kéo thanh trạng thái Android từ trên xuống và bấm vào để thử deep link.')
    } else {
      toast.error(res.message)
    }
  }

  const rows = listQuery.data?.content ?? []
  const detail = detailQuery.data ?? null
  const targetRoute = detail ? resolveNotificationRoute(detail.target) : null

  return (
    <ScreenContainer
      edges={['bottom', 'left', 'right']}
      refreshing={listQuery.isRefetching}
      onRefresh={() => void listQuery.refetch()}
    >
      <View className="gap-3.5 pb-6">
        <SearchInput
          value={keyword}
          onChangeText={(t) => {
            setKeyword(t)
            setPage(0)
          }}
          placeholder="Tìm theo tiêu đề, nội dung, CLB…"
        />

        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>
          <FilterChip
            label="Chưa đọc"
            selected={unreadOnly}
            onPress={() => {
              setUnreadOnly((v) => !v)
              setPage(0)
            }}
          />
          <FilterChip
            label="Tất cả loại"
            selected={category === undefined}
            onPress={() => {
              setCategory(undefined)
              setPage(0)
            }}
          />
          {NOTIFICATION_CATEGORIES.map((cat) => (
            <FilterChip
              key={cat}
              label={notificationCategoryDisplay[cat].label}
              selected={category === cat}
              onPress={() => {
                setCategory(category === cat ? undefined : cat)
                setPage(0)
              }}
            />
          ))}
        </ScrollView>

        <View className="flex-row flex-wrap items-center justify-between gap-2">
          <View className="flex-row flex-wrap gap-2">
            <Button
              size="sm"
              variant="outline"
              loading={markAll.isPending}
              leftIcon={<CheckCheck size={15} color={colors.foreground} />}
              onPress={() => markAll.mutate()}
            >
              Đọc tất cả
            </Button>
            <Button
              size="sm"
              variant="secondary"
              leftIcon={<BellRing size={15} color={colors.foreground} />}
              onPress={() => void sendTestPush()}
            >
              Thử Push
            </Button>
          </View>
          <Button
            size="sm"
            variant="ghost"
            leftIcon={<SlidersHorizontal size={15} color={colors.primary} />}
            onPress={() => router.push('/notification-settings')}
          >
            Tùy chọn
          </Button>
        </View>

        {listQuery.isPending ? (
          <LoadingBlock label="Đang tải thông báo…" />
        ) : listQuery.error ? (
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
                      <Badge label={catInfo.label} tone={catInfo.tone} dot />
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
                      {item.clubName ? `${item.clubName} · ` : ''}
                      {formatDateTime(item.createdAt)}
                    </Text>
                  </View>
                </Card>
              )
            })}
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
        )}
      </View>

      <BottomSheet
        open={openedId !== null}
        onClose={() => setOpenedId(null)}
        title={detail?.title ?? 'Chi tiết thông báo'}
        description={detail ? `${detail.clubName ? `${detail.clubName} · ` : ''}${formatDateTime(detail.createdAt)}` : undefined}
        footer={
          targetRoute ? (
            <Button
              fullWidth
              rightIcon={<ExternalLink size={16} color={colors.primaryForeground} />}
              onPress={() => {
                const access = checkNotificationAccess(detail?.target ?? null, user)
                if (!access.allowed) {
                  toast.error(access.reason)
                  return
                }
                if (access.switchClubId) selectClub(access.switchClubId)
                else if (access.switchStaffEventId) selectStaffEvent(access.switchStaffEventId)
                setOpenedId(null)
                router.push(access.route)
              }}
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
              <Badge label={notificationCategoryDisplay[detail.category].label} tone={notificationCategoryDisplay[detail.category].tone} dot />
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
