import { X } from 'lucide-react-native'
import type { ReactNode } from 'react'
import { Modal, Platform, Pressable, ScrollView, Text, useWindowDimensions, View } from 'react-native'
import { useSafeAreaInsets } from 'react-native-safe-area-context'
import { useKeyboardHeight } from '@/shared/hooks/useKeyboardHeight'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { ToastViewport } from './ToastProvider'

interface BottomSheetProps {
  open: boolean
  onClose: () => void
  title: string
  description?: string
  children: ReactNode
  footer?: ReactNode
}

/**
 * Trang trượt từ đáy màn hình (tương đương Sheet của web).
 * Cộng thêm `insets.bottom` khi bàn phím mở trên Android (vì Modal statusBarTranslucent tính từ mép đáy vật lý gồm cả thanh 3 nút).
 */
export function BottomSheet({ open, onClose, title, description, children, footer }: BottomSheetProps) {
  const { colors } = useAppTheme()
  const insets = useSafeAreaInsets()
  const { height: windowHeight } = useWindowDimensions()
  const keyboardHeight = useKeyboardHeight()

  const bottomOffset = keyboardHeight > 0 ? keyboardHeight + (Platform.OS === 'android' ? insets.bottom : 0) : 0
  const availableHeight = Math.max(220, windowHeight - bottomOffset - insets.top - 16)
  const sheetMaxHeight = Math.min(windowHeight * 0.88, availableHeight)

  return (
    <Modal visible={open} transparent animationType="slide" onRequestClose={onClose} statusBarTranslucent>
      <View
        className="flex-1 justify-end"
        style={{ paddingBottom: bottomOffset }}
      >
        <Pressable
          onPress={onClose}
          style={{ position: 'absolute', top: 0, bottom: 0, left: 0, right: 0, backgroundColor: colors.overlay }}
          accessibilityLabel="Đóng hộp thoại"
        />
        <View
          style={{
            backgroundColor: colors.card,
            borderTopLeftRadius: 24,
            borderTopRightRadius: 24,
            borderTopWidth: 1,
            borderColor: colors.border,
            maxHeight: sheetMaxHeight,
            paddingBottom: keyboardHeight > 0 ? 20 : Math.max(insets.bottom, 16),
          }}
        >
          <View className="items-center pt-2.5 pb-1">
            <View style={{ width: 40, height: 4, borderRadius: 2, backgroundColor: colors.border }} />
          </View>
          <View
            className="flex-row items-start justify-between gap-3 px-5 pt-2 pb-3"
            style={{ borderBottomWidth: 1, borderBottomColor: colors.border }}
          >
            <View className="flex-1 min-w-0">
              <Text className="font-bold text-lg" style={{ color: colors.foreground }} maxFontSizeMultiplier={1.25}>
                {title}
              </Text>
              {Boolean(description) && (
                <Text className="mt-0.5 font-sans text-xs" style={{ color: colors.mutedForeground }}>
                  {description}
                </Text>
              )}
            </View>
            <Pressable
              onPress={onClose}
              hitSlop={10}
              accessibilityRole="button"
              accessibilityLabel="Đóng"
              style={{
                width: 34,
                height: 34,
                borderRadius: 17,
                backgroundColor: colors.muted,
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <X size={18} color={colors.mutedForeground} />
            </Pressable>
          </View>
          <ScrollView
            contentContainerStyle={{ paddingHorizontal: 20, paddingVertical: 16 }}
            keyboardShouldPersistTaps="handled"
            showsVerticalScrollIndicator={false}
          >
            {children}
          </ScrollView>
          {Boolean(footer) && (
            <View
              className="px-5 pt-3"
              style={{ borderTopWidth: 1, borderTopColor: colors.border }}
            >
              {footer}
            </View>
          )}
        </View>
        <ToastViewport active={open} />
      </View>
    </Modal>
  )
}
