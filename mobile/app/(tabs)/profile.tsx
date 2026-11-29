import { useRouter } from 'expo-router'
import {
  Award,
  Bell,
  ChevronRight,
  ClipboardCheck,
  FileBarChart2,
  HandCoins,
  KeyRound,
  LogOut,
  Moon,
  SlidersHorizontal,
  Sun,
  UserCog,
  UserPlus,
  UsersRound,
} from 'lucide-react-native'
import { useState, type ReactNode } from 'react'
import { Text, TouchableOpacity, View } from 'react-native'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Avatar } from '@/shared/ui/Avatar'
import { Card } from '@/shared/ui/Card'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { ConfirmDialog } from '@/shared/ui/Dialogs'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'

function MenuRow({
  icon,
  title,
  subtitle,
  onPress,
  danger = false,
  topBorder = false,
}: {
  icon: ReactNode
  title: string
  subtitle?: string
  onPress: () => void
  danger?: boolean
  topBorder?: boolean
}) {
  const { colors } = useAppTheme()
  return (
    <TouchableOpacity
      activeOpacity={0.8}
      onPress={onPress}
      accessibilityRole="button"
      style={{
        flexDirection: 'row',
        alignItems: 'center',
        gap: 12,
        paddingHorizontal: 14,
        paddingVertical: 13,
        minHeight: 54,
        borderTopWidth: topBorder ? 1 : 0,
        borderTopColor: colors.border,
      }}
    >
      <View
        style={{
          width: 34,
          height: 34,
          borderRadius: 10,
          backgroundColor: danger ? colors.status.danger.bg : colors.muted,
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        {icon}
      </View>
      <View style={{ flex: 1, minWidth: 0 }}>
        <Text className="font-semibold text-sm" style={{ color: danger ? colors.destructive : colors.foreground }} numberOfLines={1}>
          {title}
        </Text>
        {Boolean(subtitle) && (
          <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }} numberOfLines={1}>
            {subtitle}
          </Text>
        )}
      </View>
      <ChevronRight size={17} color={colors.mutedForeground} />
    </TouchableOpacity>
  )
}

export default function ProfileTabScreen() {
  const { user, activeClub, logout } = useSession()
  const { colors, isDark, toggleTheme } = useAppTheme()
  const router = useRouter()
  const [confirmLogout, setConfirmLogout] = useState(false)
  const [loggingOut, setLoggingOut] = useState(false)

  const handleLogout = async () => {
    setLoggingOut(true)
    await logout()
    setLoggingOut(false)
    setConfirmLogout(false)
    router.replace('/(auth)/login')
  }

  return (
    <ScreenContainer header={<ClubBannerHeader title="Cá nhân & cài đặt" />}>
      <View className="gap-4 pb-6">
        {/* Thông tin tài khoản */}
        <Card className="flex-row items-center gap-3.5">
          <Avatar name={user?.fullName ?? 'Clubee'} uri={user?.avatarUrl} size="lg" />
          <View className="flex-1 min-w-0 gap-0.5">
            <Text className="font-bold text-base" style={{ color: colors.foreground }} numberOfLines={1}>
              {user?.fullName}
            </Text>
            <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }} numberOfLines={1}>
              {user?.email}
            </Text>
            <Text className="font-medium text-xs mt-1" style={{ color: colors.primary }}>
              {user?.memberships.length ?? 0} CLB tham gia
            </Text>
          </View>
        </Card>

        {/* Nhóm Tài khoản (FR-ACC-04, 05, 07) */}
        <Card padded={false}>
          <MenuRow
            icon={<UserCog size={17} color={colors.foreground} />}
            title="Hồ sơ cá nhân"
            subtitle="Họ tên, SĐT, ngày sinh, ảnh đại diện, đổi email"
            onPress={() => router.push('/profile-edit')}
          />
          <MenuRow
            topBorder
            icon={<KeyRound size={17} color={colors.foreground} />}
            title="Đổi mật khẩu"
            subtitle="Đổi mật khẩu và thu hồi phiên thiết bị khác"
            onPress={() => router.push('/change-password')}
          />
          <MenuRow
            topBorder
            icon={<Bell size={17} color={colors.foreground} />}
            title="Hộp thông báo"
            subtitle="Xem, lọc theo loại và đánh dấu đã đọc"
            onPress={() => router.push('/notifications')}
          />
          <MenuRow
            topBorder
            icon={<SlidersHorizontal size={17} color={colors.foreground} />}
            title="Tùy chọn thông báo & Push FCM"
            subtitle="Bật/tắt email, thông báo đẩy Android theo 10 loại"
            onPress={() => router.push('/notification-settings')}
          />
        </Card>

        {/* Nhóm CLB & Tuyển thành viên (FR-MEM-02, 07, FR-REC-08) */}
        <Card padded={false}>
          <MenuRow
            icon={<UsersRound size={17} color={colors.foreground} />}
            title="Tư cách thành viên CLB"
            subtitle={activeClub ? `${activeClub.clubName} · Xin tạm nghỉ, xin rời` : 'Chọn CLB để xem tư cách'}
            onPress={() => router.push('/membership')}
          />
          <MenuRow
            topBorder
            icon={<UserPlus size={17} color={colors.foreground} />}
            title="Tìm & xin gia nhập CLB"
            subtitle="Danh bạ CLB công khai hoặc nhập mã mời"
            onPress={() => router.push('/join-club')}
          />
          <MenuRow
            topBorder
            icon={<ClipboardCheck size={17} color={colors.foreground} />}
            title="Đơn ứng tuyển của tôi"
            subtitle="Xem kết quả và xác nhận trúng tuyển"
            onPress={() => router.push('/applications')}
          />
        </Card>

        {/* Nhóm Cá nhân do Người 2 triển khai (FR-FIN-13, FR-KPI-04, FR-RPT-02) */}
        <Card padded={false}>
          <MenuRow
            icon={<HandCoins size={17} color={colors.foreground} />}
            title="Khoản đóng quỹ của tôi"
            subtitle="Các đợt đóng quỹ, số đã nộp và còn thiếu"
            onPress={() => router.push('/personal-hub?section=dues')}
          />
          <MenuRow
            topBorder
            icon={<Award size={17} color={colors.foreground} />}
            title="Điểm đóng góp của tôi"
            subtitle="Tổng điểm theo kỳ và nguồn từng điểm"
            onPress={() => router.push('/personal-hub?section=contribution')}
          />
          <MenuRow
            topBorder
            icon={<FileBarChart2 size={17} color={colors.foreground} />}
            title="Báo cáo cá nhân"
            subtitle="Chuyên cần, công việc, quỹ và điểm theo kỳ"
            onPress={() => router.push('/personal-hub?section=report')}
          />
        </Card>

        {/* Giao diện & Đăng xuất */}
        <Card padded={false}>
          <MenuRow
            icon={isDark ? <Sun size={17} color={colors.foreground} /> : <Moon size={17} color={colors.foreground} />}
            title={isDark ? 'Chuyển sang giao diện Sáng' : 'Chuyển sang giao diện Tối'}
            subtitle="Đồng bộ bảng màu Light / Dark như bản web"
            onPress={toggleTheme}
          />
          <MenuRow
            topBorder
            danger
            icon={<LogOut size={17} color={colors.destructive} />}
            title="Đăng xuất"
            subtitle="Thu hồi phiên đăng nhập trên thiết bị này"
            onPress={() => setConfirmLogout(true)}
          />
        </Card>
      </View>

      <ConfirmDialog
        open={confirmLogout}
        onClose={() => setConfirmLogout(false)}
        title="Đăng xuất khỏi Clubee?"
        description="Phiên đăng nhập trên điện thoại này sẽ bị thu hồi."
        confirmLabel="Đăng xuất"
        confirmVariant="destructive"
        pending={loggingOut}
        onConfirm={() => void handleLogout()}
      />
    </ScreenContainer>
  )
}
