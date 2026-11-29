import { useQuery } from '@tanstack/react-query'
import { useRouter } from 'expo-router'
import { Bell, ChevronDown, Moon, Sun } from 'lucide-react-native'
import { useState } from 'react'
import { Pressable, Text, View } from 'react-native'
import { ClubSwitcherSheet } from '@/features/club/view/ClubSwitcherSheet'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { notificationRepository } from '@/features/notification/model/notificationRepository'
import { useAppTheme } from '@/shared/theme/ThemeProvider'

/**
 * Thanh đầu trang cố định (IF-01, FR-ACC-06):
 * - Luôn hiển thị tên CLB đang làm việc (bấm để chuyển CLB / sự kiện BTC).
 * - Có chuông thông báo kèm số chưa đọc và nút đổi chế độ Sáng/Tối.
 */
export function ClubBannerHeader({ title }: { title?: string }) {
  const { user, activeWorkspace } = useSession()
  const { colors, isDark, toggleTheme } = useAppTheme()
  const router = useRouter()
  const [switcherOpen, setSwitcherOpen] = useState(false)

  const unread = useQuery({
    queryKey: ['notifications', 'unreadCount'],
    queryFn: notificationRepository.unreadCount,
    enabled: user !== null,
    refetchInterval: 30_000,
  })

  const unreadCount = unread.data?.count ?? 0

  const clubLabel =
    activeWorkspace?.kind === 'CLUB'
      ? activeWorkspace.club.clubName
      : activeWorkspace?.kind === 'STAFF_EVENT'
        ? activeWorkspace.event.eventName
        : 'Chưa chọn CLB'

  const subLabel =
    title ??
    (activeWorkspace?.kind === 'CLUB'
      ? activeWorkspace.club.positionTitles[0] ?? (activeWorkspace.club.departmentName ? `Ban ${activeWorkspace.club.departmentName}` : activeWorkspace.club.field)
      : activeWorkspace?.kind === 'STAFF_EVENT'
        ? activeWorkspace.event.clubName
        : 'Chạm để tìm CLB')

  return (
    <>
      <View
        className="flex-row items-center justify-between gap-2 px-4 py-2.5"
        style={{
          backgroundColor: colors.card,
          borderBottomWidth: 1,
          borderBottomColor: colors.border,
        }}
      >
        <Pressable
          onPress={() => setSwitcherOpen(true)}
          accessibilityRole="button"
          accessibilityLabel={`CLB đang làm việc: ${clubLabel}. Bấm để chuyển CLB.`}
          className="flex-1 min-w-0 flex-row items-center gap-2.5"
          style={{ minHeight: 40 }}
        >
          <View
            style={{
              width: 34,
              height: 34,
              borderRadius: 10,
              backgroundColor: colors.brand,
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Text className="font-extrabold text-xs" style={{ color: colors.brandForeground }} maxFontSizeMultiplier={1.15}>
              {activeWorkspace?.kind === 'CLUB' ? activeWorkspace.club.shortName.slice(0, 3) : 'CLB'}
            </Text>
          </View>
          <View className="flex-1 min-w-0">
            <View className="flex-row items-center gap-1">
              <Text
                className="font-bold text-sm flex-shrink"
                style={{ color: colors.foreground }}
                numberOfLines={1}
                maxFontSizeMultiplier={1.2}
              >
                {clubLabel}
              </Text>
              <ChevronDown size={16} color={colors.mutedForeground} />
            </View>
            <Text
              className="font-sans text-xs"
              style={{ color: colors.mutedForeground }}
              numberOfLines={1}
              maxFontSizeMultiplier={1.2}
            >
              {subLabel}
            </Text>
          </View>
        </Pressable>

        <View className="flex-row items-center gap-1.5">
          <Pressable
            onPress={toggleTheme}
            accessibilityRole="button"
            accessibilityLabel={isDark ? 'Chuyển sang giao diện sáng' : 'Chuyển sang giao diện tối'}
            style={{
              width: 40,
              height: 40,
              borderRadius: 12,
              backgroundColor: colors.muted,
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            {isDark ? <Sun size={18} color={colors.foreground} /> : <Moon size={18} color={colors.foreground} />}
          </Pressable>
          <Pressable
            onPress={() => router.push('/notifications')}
            accessibilityRole="button"
            accessibilityLabel={`Hộp thông báo, ${unreadCount} chưa đọc`}
            style={{
              width: 40,
              height: 40,
              borderRadius: 12,
              backgroundColor: colors.muted,
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Bell size={18} color={colors.foreground} />
            {unreadCount > 0 && (
              <View
                style={{
                  position: 'absolute',
                  top: 4,
                  right: 4,
                  minWidth: 17,
                  height: 17,
                  borderRadius: 9,
                  paddingHorizontal: 4,
                  backgroundColor: colors.destructive,
                  alignItems: 'center',
                  justifyContent: 'center',
                }}
              >
                <Text className="font-bold text-[10px]" style={{ color: '#ffffff' }} maxFontSizeMultiplier={1.1}>
                  {unreadCount > 9 ? '9+' : unreadCount}
                </Text>
              </View>
            )}
          </Pressable>
        </View>
      </View>
      <ClubSwitcherSheet open={switcherOpen} onClose={() => setSwitcherOpen(false)} />
    </>
  )
}
