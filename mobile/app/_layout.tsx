import '../global.css'
// Nhập từng kiểu chữ: nhập từ gốc thư viện sẽ kéo cả 18 tệp phông vào gói cài đặt.
import { BeVietnamPro_400Regular } from '@expo-google-fonts/be-vietnam-pro/400Regular'
import { BeVietnamPro_500Medium } from '@expo-google-fonts/be-vietnam-pro/500Medium'
import { BeVietnamPro_600SemiBold } from '@expo-google-fonts/be-vietnam-pro/600SemiBold'
import { BeVietnamPro_700Bold } from '@expo-google-fonts/be-vietnam-pro/700Bold'
import { BeVietnamPro_800ExtraBold } from '@expo-google-fonts/be-vietnam-pro/800ExtraBold'
import { QueryClientProvider } from '@tanstack/react-query'
import { useFonts } from 'expo-font'
import { Stack, useRouter, useSegments } from 'expo-router'
import * as SplashScreen from 'expo-splash-screen'
import { StatusBar } from 'expo-status-bar'
import { useEffect, useState } from 'react'
import { Platform, View } from 'react-native'
import { SafeAreaProvider } from 'react-native-safe-area-context'
import { refetchOnAppForeground } from '@/api/appFocus'
import { createAppQueryClient } from '@/api/queryClient'
import { SessionProvider, useSession } from '@/features/club/viewModel/ClubContext'
import { configureForegroundNotifications, registerAndroidPushToken } from '@/features/notification/viewModel/pushService'
import { usePushNavigation } from '@/features/notification/viewModel/usePushNavigation'
import { ThemeProvider, useAppTheme } from '@/shared/theme/ThemeProvider'
import { LoadingScreen } from '@/shared/ui/LoadingScreen'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ErrorState } from '@/shared/ui/StateViews'
import { ToastProvider } from '@/shared/ui/ToastProvider'

void SplashScreen.preventAutoHideAsync()
configureForegroundNotifications()
refetchOnAppForeground()

const MIN_LOADING_MS = 900

function AppNavigator() {
  const { user, loading, connectionError, refreshSession } = useSession()
  const { colors, isDark } = useAppTheme()
  const segments = useSegments()
  const router = useRouter()
  const [minTimePassed, setMinTimePassed] = useState(false)
  const [ready, setReady] = useState(false)
  const inAuthGroup = segments[0] === '(auth)'

  useEffect(() => {
    const timer = setTimeout(() => setMinTimePassed(true), MIN_LOADING_MS)
    return () => clearTimeout(timer)
  }, [])

  useEffect(() => {
    if (!loading && minTimePassed && Boolean(user) !== inAuthGroup) setReady(true)
  }, [loading, minTimePassed, user, inAuthGroup])

  useEffect(() => {
    if (loading || connectionError) return
    if (!user && !inAuthGroup) {
      router.replace('/(auth)/login')
    } else if (user && inAuthGroup) {
      router.replace('/(tabs)')
    }
  }, [user, loading, connectionError, inAuthGroup, router])

  // FR-NOT-04: đăng ký token FCM một lần cho mỗi tài khoản, không lặp lại khi hồ sơ hay tư cách CLB đổi.
  const userId = user?.id
  useEffect(() => {
    if (!userId || Platform.OS === 'web') return
    void registerAndroidPushToken()
  }, [userId])
  usePushNavigation()

  if (connectionError) {
    return (
      <ScreenContainer edges={['top', 'left', 'right', 'bottom']}>
        <StatusBar style={isDark ? 'light' : 'dark'} />
        <View className="flex-1 justify-center">
          <ErrorState error={connectionError} onRetry={() => void refreshSession()} />
        </View>
      </ScreenContainer>
    )
  }

  const showLoading = loading || !ready

  return (
    <View className="flex-1" style={{ backgroundColor: colors.background }}>
      <StatusBar style={showLoading || isDark ? 'light' : 'dark'} />
      {!loading && (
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
          <Stack.Screen name="personal-hub" options={{ title: 'Quỹ, điểm và báo cáo' }} />
          <Stack.Screen name="events/[id]" options={{ title: 'Sự kiện' }} />
          <Stack.Screen name="sessions/[id]" options={{ title: 'Buổi sinh hoạt' }} />
          <Stack.Screen name="tasks/[id]" options={{ title: 'Chi tiết công việc' }} />
        </Stack>
      )}
      {showLoading && <LoadingScreen />}
    </View>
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
