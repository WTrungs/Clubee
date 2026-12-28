import { useEffect, useState } from 'react'
import { Modal, Platform, Pressable, ScrollView, Text, useWindowDimensions, View } from 'react-native'
import { useSafeAreaInsets } from 'react-native-safe-area-context'
import { useKeyboardHeight } from '@/shared/hooks/useKeyboardHeight'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Button, type ButtonVariant } from './Button'
import { FormField, Input } from './Input'
import { ToastViewport } from './ToastProvider'

interface ConfirmDialogProps {
  open: boolean
  onClose: () => void
  title: string
  description: string
  confirmLabel: string
  confirmVariant?: ButtonVariant
  pending?: boolean
  onConfirm: () => void
}

export function ConfirmDialog({
  open,
  onClose,
  title,
  description,
  confirmLabel,
  confirmVariant = 'primary',
  pending = false,
  onConfirm,
}: ConfirmDialogProps) {
  const { colors } = useAppTheme()
  return (
    <Modal visible={open} transparent animationType="fade" onRequestClose={() => { if (!pending) onClose() }} statusBarTranslucent>
      <View className="flex-1 items-center justify-center px-5" style={{ backgroundColor: colors.overlay }}>
        <Pressable style={{ position: 'absolute', top: 0, right: 0, bottom: 0, left: 0 }} onPress={() => !pending && onClose()} />
        <View
          className="w-full max-w-md rounded-2xl p-5 gap-4"
          style={{ backgroundColor: colors.card, borderWidth: 1, borderColor: colors.border }}
        >
          <View className="gap-1.5">
            <Text className="font-bold text-lg" style={{ color: colors.foreground }}>
              {title}
            </Text>
            <Text className="font-sans text-sm leading-5" style={{ color: colors.mutedForeground }}>
              {description}
            </Text>
          </View>
          <View className="flex-row justify-end gap-2.5">
            <Button variant="ghost" onPress={onClose} disabled={pending}>
              Hủy bỏ
            </Button>
            <Button variant={confirmVariant} onPress={onConfirm} loading={pending}>
              {confirmLabel}
            </Button>
          </View>
        </View>
        <ToastViewport active={open} />
      </View>
    </Modal>
  )
}

interface ReasonDialogProps {
  open: boolean
  onClose: () => void
  title: string
  description?: string
  label?: string
  placeholder?: string
  confirmLabel: string
  confirmVariant?: ButtonVariant
  pending?: boolean
  onConfirm: (reason: string) => void
}

export function ReasonDialog({
  open,
  onClose,
  title,
  description,
  label = 'Lý do',
  placeholder = 'Nhập lý do cụ thể…',
  confirmLabel,
  confirmVariant = 'primary',
  pending = false,
  onConfirm,
}: ReasonDialogProps) {
  const { colors } = useAppTheme()
  const insets = useSafeAreaInsets()
  const { height: windowHeight } = useWindowDimensions()
  const keyboardHeight = useKeyboardHeight()
  const bottomOffset = keyboardHeight > 0 ? keyboardHeight + (Platform.OS === 'android' ? insets.bottom + 10 : 0) : 0
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | undefined>()

  useEffect(() => {
    if (open) {
      setReason('')
      setError(undefined)
    }
  }, [open])

  const submit = () => {
    const trimmed = reason.trim()
    if (trimmed.length < REASON_MIN || trimmed.length > REASON_MAX) {
      setError(`Cần nhập từ ${REASON_MIN} đến ${REASON_MAX} ký tự.`)
      return
    }
    setError(undefined)
    onConfirm(trimmed)
  }

  return (
    <Modal visible={open} transparent animationType="fade" onRequestClose={() => { if (!pending) onClose() }} statusBarTranslucent>
      <View
        className="flex-1 items-center justify-center px-5"
        style={{ backgroundColor: colors.overlay, paddingBottom: bottomOffset }}
      >
        <Pressable style={{ position: 'absolute', top: 0, right: 0, bottom: 0, left: 0 }} onPress={() => !pending && onClose()} />
        <View
          className="w-full max-w-md rounded-2xl p-5"
          style={{
            backgroundColor: colors.card,
            borderWidth: 1,
            borderColor: colors.border,
            maxHeight: Math.max(240, windowHeight - bottomOffset - insets.top - 32),
          }}
        >
          <ScrollView keyboardShouldPersistTaps="handled" showsVerticalScrollIndicator={false}>
            <View className="gap-4">
              <View className="gap-1">
                <Text className="font-bold text-lg" style={{ color: colors.foreground }}>
                  {title}
                </Text>
                {Boolean(description) && (
                  <Text className="font-sans text-sm leading-5" style={{ color: colors.mutedForeground }}>
                    {description}
                  </Text>
                )}
              </View>
              <FormField
                label={label}
                required
                error={error}
                hint={`${reason.trim().length}/${REASON_MAX} ký tự (tối thiểu ${REASON_MIN})`}
              >
                <Input
                  multiline
                  numberOfLines={3}
                  maxLength={REASON_MAX}
                  placeholder={placeholder}
                  value={reason}
                  onChangeText={(text) => {
                    setReason(text)
                    if (error) setError(undefined)
                  }}
                  hasError={!!error}
                />
              </FormField>
              <View className="flex-row justify-end gap-2.5">
                <Button variant="ghost" onPress={onClose} disabled={pending}>
                  Hủy bỏ
                </Button>
                <Button variant={confirmVariant} onPress={submit} loading={pending}>
                  {confirmLabel}
                </Button>
              </View>
            </View>
          </ScrollView>
        </View>
        <ToastViewport active={open} />
      </View>
    </Modal>
  )
}
