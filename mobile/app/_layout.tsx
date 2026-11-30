import '../global.css'
import {
  BeVietnamPro_400Regular,
  BeVietnamPro_500Medium,
  BeVietnamPro_600SemiBold,
  BeVietnamPro_700Bold,
  BeVietnamPro_800ExtraBold,
  useFonts,
} from '@expo-google-fonts/be-vietnam-pro'
import { QueryClientProvider } from '@tanstack/react-query'
import * as Notifications from 'expo-notifications'
import { Stack, useRouter, useSegments } from 'expo-router'
import * as SplashScreen from 'expo-splash-screen'
import { StatusBar } from 'expo-status-bar'
import { useEffect, useState } from 'react'
import { ActivityIndicator, Platform, View } from 'react-native'
import { SafeAreaProvider } from 'react-native-safe-area-context'
import { createAppQueryClient } from '@/api/queryClient'
import { SessionProvider, useSession } from '@/features/club/viewModel/ClubContext'
import type { NotificationTarget } from '@/features/notification/model/notificationTypes'
import {
  checkNotificationAccess,
  configureForegroundNotifications,
  registerAndroidPushToken,
} from '@/features/notification/viewModel/pushService'
import { ThemeProvider, useAppTheme } from '@/shared/theme/ThemeProvider'
import { ToastProvider, useToast } from '@/shared/ui/ToastProvider'

void SplashScreen.preventAutoHideAsync()
configureForegroundNotifications()

function AppNavigator() {
  const { user, loading, selectClub, selectStaffEvent } = useSession()
  const { colors, isDark } = useAppTheme()
  const toast = useToast()
  const segments = useSegments()
  const router = useRouter()

  useEffect(() => {
    if (loading) return
    const inAuthGroup = segments[0] === '(auth)'
    if (!user && !inAuthGroup) {
      router.replace('/(auth)/login')
    } else if (user && inAuthGroup) {
      router.replace('/(tabs)')
    }
  }, [user, loading, segments, router])

  // FR-NOT-04 & BR-SEC-02: đăng ký token FCM sau khi đăng nhập, kiểm tra quyền và mở màn hình đích khi bấm thông báo đẩy.
  useEffect(() => {
    if (!user || Platform.OS === 'web') return
    void registerAndroidPushToken()

    const navigateFromNotification = (response: Notifications.NotificationResponse | null) => {
      if (!response) return
      const data = response.notification.request.content.data as { target?: NotificationTarget } | undefined
      const access = checkNotificationAccess(data?.target ?? null, user)
      if (!access.allowed) {
        toast.error(access.reason)
        return
      }
      if (access.switchClubId) selectClub(access.switchClubId)
      else if (access.switchStaffEventId) selectStaffEvent(access.switchStaffEventId)
      router.push(access.route)
    }

    void Notifications.getLastNotificationResponseAsync().then(navigateFromNotification).catch(() => {})
    const sub = Notifications.addNotificationResponseReceivedListener(navigateFromNotification)
    return () => sub.remove()
  }, [user, router, selectClub, selectStaffEvent, toast])

  if (loading) {
    return (
      <View className="flex-1 items-center justify-center" style={{ backgroundColor: colors.background }}>
        <ActivityIndicator size="large" color={colors.primary} />
      </View>
    )
  }

  return (
    <>
      <StatusBar style={isDark ? 'light' : 'dark'} />
      <Stack
        screenOptions={{
          headerStyle: { backgroundColor: colors.card },
          headerTintColor: colors.foreground,
          headerTitleStyle: { fontFamily: 'BeVietnamPro_700Bold', fontSize: 16 },
          headerShadowVisible: false,
          contentStyle: { backgroundColor: colors.background },
        }}
      >
        <Stack.Screen name="(auth)" options={{ headerShown: false }} />
        <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
        <Stack.Screen name="scan" options={{ title: 'Quét QR điểm danh', presentation: 'modal' }} />
        <Stack.Screen name="notifications" options={{ title: 'Hộp thông báo' }} />
        <Stack.Screen name="notification-settings" options={{ title: 'Tùy chọn thông báo' }} />
        <Stack.Screen name="profile-edit" options={{ title: 'Hồ sơ cá nhân' }} />
        <Stack.Screen name="change-password" options={{ title: 'Đổi mật khẩu' }} />
        <Stack.Screen name="join-club" options={{ title: 'Tìm & gia nhập CLB' }} />
        <Stack.Screen name="membership" options={{ title: 'Tư cách thành viên' }} />
        <Stack.Screen name="applications" options={{ title: 'Đơn ứng tuyển của tôi' }} />
        <Stack.Screen name="personal-hub" options={{ title: 'Đóng quỹ · Điểm · Báo cáo' }} />
        <Stack.Screen name="events/[id]" options={{ title: 'Sự kiện' }} />
        <Stack.Screen name="sessions/[id]" options={{ title: 'Buổi sinh hoạt' }} />
        <Stack.Screen name="tasks/[id]" options={{ title: 'Chi tiết công việc' }} />
      </Stack>
    </>
  )
}

export default function RootLayout() {
  const [queryClient] = useState(createAppQueryClient)
  const [fontsLoaded, fontError] = useFonts({
    BeVietnamPro_400Regular,
    BeVietnamPro_500Medium,
    BeVietnamPro_600SemiBold,
    BeVietnamPro_700Bold,
    BeVietnamPro_800ExtraBold,
  })

  useEffect(() => {
    if (fontsLoaded || fontError) {
      void SplashScreen.hideAsync()
    }
  }, [fontsLoaded, fontError])

  if (!fontsLoaded && !fontError) return null

  return (
    <SafeAreaProvider>
      <QueryClientProvider client={queryClient}>
        <ThemeProvider>
          <ToastProvider>
            <SessionProvider>
              <AppNavigator />
            </SessionProvider>
          </ToastProvider>
        </ThemeProvider>
      </QueryClientProvider>
    </SafeAreaProvider>
  )
}
