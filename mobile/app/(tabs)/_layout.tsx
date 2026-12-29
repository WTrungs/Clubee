import { Tabs, useRouter } from 'expo-router'
import { CalendarDays, CheckSquare, Home, QrCode, User } from 'lucide-react-native'
import { Platform, View } from 'react-native'
import { useSafeAreaInsets } from 'react-native-safe-area-context'
import { useAppTheme } from '@/shared/theme/ThemeProvider'

export default function MainTabsLayout() {
  const { colors } = useAppTheme()
  const insets = useSafeAreaInsets()
  const router = useRouter()

  const bottomPad = Math.max(insets.bottom, Platform.OS === 'android' ? 8 : 12)

  return (
    <Tabs
      screenOptions={{
        headerShown: false,
        tabBarHideOnKeyboard: true,
        tabBarActiveTintColor: colors.primary,
        tabBarInactiveTintColor: colors.mutedForeground,
        tabBarLabelStyle: {
          fontFamily: 'BeVietnamPro_600SemiBold',
          fontSize: 11,
          marginTop: 2,
        },
        tabBarStyle: {
          backgroundColor: colors.card,
          borderTopColor: colors.border,
          borderTopWidth: 1,
          height: 60 + bottomPad,
          paddingTop: 6,
          paddingBottom: bottomPad,
        },
      }}
    >
      <Tabs.Screen
        name="index"
        options={{
          title: 'Trang chủ',
          tabBarIcon: ({ color, size }) => <Home size={size - 2} color={color} />,
        }}
      />
      <Tabs.Screen
        name="schedule"
        options={{
          title: 'Lịch',
          tabBarIcon: ({ color, size }) => <CalendarDays size={size - 2} color={color} />,
        }}
      />
      <Tabs.Screen
        name="scan-tab"
        options={{
          title: 'Quét QR',
          tabBarLabelStyle: {
            fontFamily: 'BeVietnamPro_700Bold',
            fontSize: 11,
            marginTop: 2,
            color: colors.primary,
          },
          tabBarIcon: () => (
            <View
              style={{
                width: 44,
                height: 36,
                // Khung biểu tượng của thanh tab chỉ cao 28, kéo nút lên để không đè vào chữ.
                marginTop: -8,
                borderRadius: 12,
                backgroundColor: colors.primary,
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <QrCode size={20} color={colors.primaryForeground} />
            </View>
          ),
        }}
        listeners={{
          tabPress: (e) => {
            e.preventDefault()
            router.push('/scan')
          },
        }}
      />
      <Tabs.Screen
        name="tasks"
        options={{
          title: 'Việc',
          tabBarIcon: ({ color, size }) => <CheckSquare size={size - 2} color={color} />,
        }}
      />
      <Tabs.Screen
        name="profile"
        options={{
          title: 'Cá nhân',
          tabBarIcon: ({ color, size }) => <User size={size - 2} color={color} />,
        }}
      />
    </Tabs>
  )
}
