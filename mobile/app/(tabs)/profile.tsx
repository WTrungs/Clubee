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
  SlidersHorizontal,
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
import { SectionHeader } from '@/shared/ui/StateViews'

function MenuRow({
  icon,
  title,
  onPress,
  danger = false,
  topBorder = false,
}: {
  icon: ReactNode
  title: string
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
      </View>
      <ChevronRight size={17} color={colors.mutedForeground} />
    </TouchableOpacity>
  )
}

function MenuGroup({ title, children }: { title?: string; children: ReactNode }) {
  return (
    <View>
      {title && <SectionHeader title={title} />}
      <Card padded={false}>{children}</Card>
    </View>
  )
}

export default function ProfileTabScreen() {
  const { user, logout } = useSession()
  const { colors } = useAppTheme()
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
      <View className="gap-5 pb-6">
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

        <MenuGroup title="Tài khoản">
          <MenuRow
            icon={<UserCog size={17} color={colors.foreground} />}
            title="Hồ sơ cá nhân"
            onPress={() => router.push('/profile-edit')}
          />
          <MenuRow
            topBorder
            icon={<KeyRound size={17} color={colors.foreground} />}
            title="Đổi mật khẩu"
            onPress={() => router.push('/change-password')}
          />
        </MenuGroup>

        <MenuGroup title="Thông báo">
          <MenuRow
            icon={<Bell size={17} color={colors.foreground} />}
            title="Hộp thông báo"
            onPress={() => router.push('/notifications')}
          />
          <MenuRow
            topBorder
            icon={<SlidersHorizontal size={17} color={colors.foreground} />}
            title="Tùy chọn thông báo"
            onPress={() => router.push('/notification-settings')}
          />
        </MenuGroup>

        <MenuGroup title="Câu lạc bộ">
          <MenuRow
            icon={<UsersRound size={17} color={colors.foreground} />}
            title="Tư cách thành viên"
            onPress={() => router.push('/membership')}
          />
          <MenuRow
            topBorder
            icon={<UserPlus size={17} color={colors.foreground} />}
            title="Tìm và xin gia nhập CLB"
            onPress={() => router.push('/join-club')}
          />
          <MenuRow
            topBorder
            icon={<ClipboardCheck size={17} color={colors.foreground} />}
            title="Đơn ứng tuyển của tôi"
            onPress={() => router.push('/applications')}
          />
        </MenuGroup>

        <MenuGroup title="Quỹ và đóng góp">
          <MenuRow
            icon={<HandCoins size={17} color={colors.foreground} />}
            title="Khoản đóng quỹ của tôi"
            onPress={() => router.push('/personal-hub?section=dues')}
          />
          <MenuRow
            topBorder
            icon={<Award size={17} color={colors.foreground} />}
            title="Điểm đóng góp của tôi"
            onPress={() => router.push('/personal-hub?section=contribution')}
          />
          <MenuRow
            topBorder
            icon={<FileBarChart2 size={17} color={colors.foreground} />}
            title="Báo cáo cá nhân"
            onPress={() => router.push('/personal-hub?section=report')}
          />
        </MenuGroup>

        <MenuGroup>
          <MenuRow
            danger
            icon={<LogOut size={17} color={colors.destructive} />}
            title="Đăng xuất"
            onPress={() => setConfirmLogout(true)}
          />
        </MenuGroup>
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
