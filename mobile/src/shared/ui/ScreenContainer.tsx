import { useRef, useState, type ComponentRef, type ReactNode } from 'react'
import { KeyboardAvoidingView, Platform, RefreshControl, ScrollView, useWindowDimensions, View } from 'react-native'
import { SafeAreaView, type Edge } from 'react-native-safe-area-context'
import { useAppTheme } from '@/shared/theme/ThemeProvider'

interface ScreenContainerProps {
  children: ReactNode
  scroll?: boolean
  keyboard?: boolean
  edges?: Edge[]
  padded?: boolean
  refreshing?: boolean
  onRefresh?: () => void
  header?: ReactNode
  footer?: ReactNode
}

/**
 * Khung màn hình chuẩn tương thích mọi cỡ màn hình Android (360dp → tablet):
 * - Tự tránh tai thỏ/thanh trạng thái/cử chỉ đáy bằng SafeAreaView
 * - Tự tránh bàn phím ảo che nút/ô nhập bằng KeyboardAvoidingView
 * - Giới hạn maxWidth 640dp trên màn hình rộng (tablet / xoay ngang)
 */
export function ScreenContainer({
  children,
  scroll = true,
  keyboard = false,
  edges = ['top', 'left', 'right'],
  padded = true,
  refreshing = false,
  onRefresh,
  header,
  footer,
}: ScreenContainerProps) {
  const { colors } = useAppTheme()
  const { width } = useWindowDimensions()
  const frameRef = useRef<ComponentRef<typeof View>>(null)
  const [topOffset, setTopOffset] = useState(0)
  const horizontalPad = padded ? (width < 375 ? 14 : 18) : 0

  const body = scroll ? (
    <ScrollView
      className="flex-1"
      contentContainerStyle={{
        paddingHorizontal: horizontalPad,
        paddingTop: padded ? 14 : 0,
        paddingBottom: padded ? 28 : 0,
        flexGrow: 1,
        width: '100%',
        maxWidth: 640,
        alignSelf: 'center',
      }}
      keyboardShouldPersistTaps="handled"
      showsVerticalScrollIndicator={false}
      refreshControl={
        onRefresh ? (
          <RefreshControl refreshing={refreshing} onRefresh={onRefresh} tintColor={colors.primary} colors={[colors.primary]} />
        ) : undefined
      }
    >
      {children}
    </ScrollView>
  ) : (
    <View
      className="flex-1 w-full self-center"
      style={{
        paddingHorizontal: horizontalPad,
        paddingTop: padded ? 14 : 0,
        maxWidth: 640,
      }}
    >
      {children}
    </View>
  )

  const content = (
    <View className="flex-1">
      {header}
      {body}
      {footer}
    </View>
  )

  return (
    <SafeAreaView edges={edges} className="flex-1" style={{ backgroundColor: colors.background }}>
      {keyboard ? (
        // Bàn phím báo tọa độ theo cả cửa sổ, nên phải cộng phần thanh tiêu đề nằm trên khung này.
        <View ref={frameRef} className="flex-1" onLayout={() => frameRef.current?.measureInWindow((_x, y) => setTopOffset(y))}>
          <KeyboardAvoidingView className="flex-1" behavior={Platform.OS === 'ios' ? 'padding' : 'height'} keyboardVerticalOffset={topOffset}>
            {content}
          </KeyboardAvoidingView>
        </View>
      ) : (
        content
      )}
    </SafeAreaView>
  )
}
