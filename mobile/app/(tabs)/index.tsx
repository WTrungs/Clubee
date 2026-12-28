import { useQuery } from '@tanstack/react-query'
import { useRouter } from 'expo-router'
import { Award, Bell, Building2, CalendarDays, CheckSquare, ChevronRight, ClipboardCheck, HandCoins, IdCard, QrCode, UserPlus, UsersRound } from 'lucide-react-native'
import { Pressable, Text, TouchableOpacity, View } from 'react-native'
import { blockingError } from '@/api/apiError'
import { memberStatusDisplay } from '@/features/account/viewModel/memberStatus'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { notificationRepository } from '@/features/notification/model/notificationRepository'
import { recruitmentRepository } from '@/features/recruitment/model/recruitmentRepository'
import { formatDateTime } from '@/shared/format/formatDate'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ErrorState, SectionHeader } from '@/shared/ui/StateViews'

export default function HomeTabScreen() {
  const { user, activeWorkspace, refreshSession } = useSession()
  const { colors } = useAppTheme()
  const router = useRouter()

  const notifications = useQuery({
    queryKey: ['notifications', 'recent'],
    queryFn: () => notificationRepository.list({ page: 0, size: 3 }),
    enabled: user !== null,
    // Cùng nhịp với số chưa đọc trên chuông, nếu không chuông báo có tin mới mà danh sách vẫn cũ.
    refetchInterval: 30_000,
  })

  const applications = useQuery({
    queryKey: ['recruitment', 'myApplications'],
    queryFn: recruitmentRepository.myApplications,
    enabled: user !== null,
  })

  const pendingAdmissions = (applications.data ?? []).filter((app) => app.allowedActions.includes('RESPOND'))
  const recentNotifs = notifications.data?.content ?? []

  return (
    <ScreenContainer
      header={<ClubBannerHeader />}
      refreshing={notifications.isRefetching}
      onRefresh={() => {
        void refreshSession()
        void notifications.refetch()
        void applications.refetch()
      }}
    >
      <View className="gap-5 pb-4">
        {/* Hero QR Check-in card: nhấn 1 chạm mở ngay Camera QR (NFR-USA-02) */}
        <View
          className="rounded-2xl p-4 gap-3"
          style={{ backgroundColor: colors.brand }}
        >
          <View className="flex-row items-start justify-between gap-3">
            <View className="flex-1 min-w-0 gap-1">
              <Text className="font-semibold text-xs uppercase tracking-wider" style={{ color: 'rgba(255,255,255,0.75)' }}>
                Điểm danh nhanh
              </Text>
              <Text className="font-extrabold text-lg" style={{ color: colors.brandForeground }}>
                Xin chào, {user?.fullName.split(' ').slice(-2).join(' ')}
              </Text>
              <Text className="font-sans text-xs leading-5" style={{ color: 'rgba(255,255,255,0.82)' }}>
                {activeWorkspace?.kind === 'CLUB' && activeWorkspace.club.memberStatus === 'PENDING'
                  ? `Yêu cầu gia nhập ${activeWorkspace.club.clubName} đang chờ Ban chủ nhiệm duyệt.`
                  : activeWorkspace?.kind === 'CLUB'
                    ? `Đang làm việc ở ${activeWorkspace.club.clubName}. Quét mã QR buổi sinh hoạt hoặc sự kiện chỉ trong 1 chạm.`
                    : activeWorkspace?.kind === 'STAFF_EVENT'
                      ? `Đang làm BTC sự kiện ${activeWorkspace.event.eventName}.`
                      : 'Bạn chưa vào CLB nào. Hãy tìm CLB trong danh bạ để gửi yêu cầu gia nhập.'}
              </Text>
            </View>
            <View
              style={{
                width: 44,
                height: 44,
                borderRadius: 14,
                backgroundColor: 'rgba(255,255,255,0.14)',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <QrCode size={22} color="#ffffff" />
            </View>
          </View>

          <View className="flex-row flex-wrap gap-2">
            <Button
              size="sm"
              onPress={() => router.push('/scan')}
              leftIcon={<QrCode size={16} color={colors.primaryForeground} />}
            >
              Quét QR điểm danh
            </Button>
          </View>
        </View>

        {/* Cảnh báo đơn trúng tuyển đang chờ xác nhận (FR-REC-08) */}
        {pendingAdmissions.length > 0 && (
          <Card
            onPress={() => router.push('/applications')}
            style={{ borderColor: colors.status.success.fg, backgroundColor: colors.status.success.bg }}
          >
            <View className="flex-row items-center gap-3">
              <ClipboardCheck size={22} color={colors.status.success.fg} />
              <View className="flex-1 min-w-0 gap-0.5">
                <Text className="font-bold text-sm" style={{ color: colors.status.success.fg }}>
                  Bạn có {pendingAdmissions.length} kết quả trúng tuyển chờ xác nhận!
                </Text>
                <Text className="font-sans text-xs" style={{ color: colors.status.success.fg }} numberOfLines={2}>
                  {pendingAdmissions[0]?.recruitment.clubName}. Bấm để nhận hoặc từ chối kết quả.
                </Text>
              </View>
              <ChevronRight size={18} color={colors.status.success.fg} />
            </View>
          </Card>
        )}

        {/* Thông tin CLB đang chọn */}
        {activeWorkspace?.kind === 'CLUB' && (
          <View>
            <SectionHeader title="CLB hiện hành" />
            <Card className="gap-2.5">
              <View className="flex-row items-center justify-between gap-2">
                <View className="flex-row items-center gap-2 flex-1 min-w-0">
                  <Building2 size={18} color={colors.primary} />
                  <Text className="font-bold text-base flex-1" style={{ color: colors.foreground }} numberOfLines={1}>
                    {activeWorkspace.club.clubName}
                  </Text>
                </View>
                <Badge
                  label={memberStatusDisplay[activeWorkspace.club.memberStatus].label}
                  tone={memberStatusDisplay[activeWorkspace.club.memberStatus].tone}
                />
              </View>
              <View className="flex-row flex-wrap items-center gap-3">
                <View className="flex-row items-center gap-1">
                  <UsersRound size={14} color={colors.mutedForeground} />
                  <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
                    {activeWorkspace.club.memberCount} thành viên
                  </Text>
                </View>
                {activeWorkspace.club.departmentName && (
                  <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
                    Ban {activeWorkspace.club.departmentName}
                  </Text>
                )}
              </View>
              {activeWorkspace.club.positionTitles.length > 0 && (
                <Text className="font-semibold text-xs" style={{ color: colors.primary }}>
                  Chức vụ: {activeWorkspace.club.positionTitles.join(', ')}
                </Text>
              )}
            </Card>
          </View>
        )}

        {/* Lối tắt chức năng mobile */}
        <View>
          <SectionHeader title="Tiện ích nhanh" />
          <View className="flex-row flex-wrap gap-2.5">
            {[
              { label: 'Lịch & Đăng ký', icon: CalendarDays, onPress: () => router.push('/(tabs)/schedule') },
              { label: 'Việc của tôi', icon: CheckSquare, onPress: () => router.push('/(tabs)/tasks') },
              { label: 'Tìm & vào CLB', icon: UserPlus, onPress: () => router.push('/join-club') },
              { label: 'Đơn tuyển', icon: ClipboardCheck, onPress: () => router.push('/applications') },
              { label: 'Đóng quỹ', icon: HandCoins, onPress: () => router.push('/personal-hub?section=dues') },
              { label: 'Điểm & Báo cáo', icon: Award, onPress: () => router.push('/personal-hub?section=contribution') },
              ...(activeWorkspace?.kind === 'CLUB' ? [{ label: 'Tư cách CLB', icon: IdCard, onPress: () => router.push('/membership') }] : []),
            ].map((item) => {
              const Icon = item.icon
              return (
                <TouchableOpacity
                  key={item.label}
                  activeOpacity={0.84}
                  onPress={item.onPress}
                  accessibilityRole="button"
                  style={{
                    width: '48%',
                    flexGrow: 1,
                    minWidth: 145,
                    backgroundColor: colors.card,
                    borderWidth: 1,
                    borderColor: colors.border,
                    borderRadius: 14,
                    padding: 13,
                    flexDirection: 'row',
                    alignItems: 'center',
                    gap: 10,
                  }}
                >
                  <View
                    style={{
                      width: 34,
                      height: 34,
                      borderRadius: 10,
                      backgroundColor: colors.primarySoft,
                      alignItems: 'center',
                      justifyContent: 'center',
                    }}
                  >
                    <Icon size={17} color={colors.onPrimarySoft} />
                  </View>
                  <Text className="flex-1 font-semibold text-xs" style={{ color: colors.foreground }} numberOfLines={2}>
                    {item.label}
                  </Text>
                </TouchableOpacity>
              )
            })}
          </View>
        </View>

        {/* Thông báo gần đây */}
        <View>
          <SectionHeader
            title="Thông báo mới nhất"
            action={
              <Pressable onPress={() => router.push('/notifications')} hitSlop={8}>
                <Text className="font-semibold text-xs" style={{ color: colors.primary }}>
                  Xem tất cả
                </Text>
              </Pressable>
            }
          />
          {blockingError(notifications) ? (
            <ErrorState error={notifications.error} onRetry={() => void notifications.refetch()} />
          ) : recentNotifs.length === 0 ? (
            <Card>
              <Text className="font-sans text-sm text-center" style={{ color: colors.mutedForeground }}>
                {notifications.isPending ? 'Đang tải thông báo…' : 'Chưa có thông báo mới.'}
              </Text>
            </Card>
          ) : (
            <Card padded={false}>
              {recentNotifs.map((item, idx) => (
                <Pressable
                  key={item.id}
                  onPress={() => router.push(`/notifications?open=${encodeURIComponent(item.id)}`)}
                  style={{
                    padding: 14,
                    borderTopWidth: idx === 0 ? 0 : 1,
                    borderTopColor: colors.border,
                    flexDirection: 'row',
                    alignItems: 'flex-start',
                    gap: 10,
                  }}
                >
                  <View
                    style={{
                      width: 8,
                      height: 8,
                      borderRadius: 4,
                      marginTop: 6,
                      backgroundColor: item.readAt ? 'transparent' : colors.primary,
                    }}
                  />
                  <View className="flex-1 min-w-0 gap-0.5">
                    <Text
                      className={item.readAt ? 'font-medium text-sm' : 'font-bold text-sm'}
                      style={{ color: colors.foreground }}
                      numberOfLines={2}
                    >
                      {item.title}
                    </Text>
                    <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }} numberOfLines={1}>
                      {item.clubName ? `${item.clubName}, ` : ''}
                      {formatDateTime(item.createdAt)}
                    </Text>
                  </View>
                  <Bell size={15} color={colors.mutedForeground} style={{ marginTop: 2 }} />
                </Pressable>
              ))}
            </Card>
          )}
        </View>
      </View>
    </ScreenContainer>
  )
}
