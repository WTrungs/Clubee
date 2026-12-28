import { CheckCircle2, Info, XCircle } from 'lucide-react-native'
import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react'
import { Pressable, Text, View } from 'react-native'
import { useSafeAreaInsets } from 'react-native-safe-area-context'
import { useAppTheme } from '@/shared/theme/ThemeProvider'

type ToastTone = 'success' | 'error' | 'info'

interface ToastItem {
  id: number
  tone: ToastTone
  message: string
}

interface ToastApi {
  success: (message: string) => void
  error: (message: string) => void
  info: (message: string) => void
}

const ToastContext = createContext<ToastApi | null>(null)

export function ToastProvider({ children }: { children: ReactNode }) {
  const insets = useSafeAreaInsets()
  const { colors } = useAppTheme()
  const [toast, setToast] = useState<ToastItem | null>(null)
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const idRef = useRef(0)

  const show = useCallback((tone: ToastTone, message: string) => {
    if (timerRef.current) clearTimeout(timerRef.current)
    idRef.current += 1
    const nextId = idRef.current
    setToast({ id: nextId, tone, message })
    timerRef.current = setTimeout(() => {
      setToast((current) => (current?.id === nextId ? null : current))
    }, 3400)
  }, [])

  // Giữ nguyên một đối tượng để effect phụ thuộc vào toast không chạy lại mỗi lần toast hiện hoặc tắt.
  const api = useMemo<ToastApi>(
    () => ({
      success: (m) => show('success', m),
      error: (m) => show('error', m),
      info: (m) => show('info', m),
    }),
    [show],
  )

  const palette =
    toast?.tone === 'success'
      ? colors.status.success
      : toast?.tone === 'error'
        ? colors.status.danger
        : colors.status.info

  const Icon = toast?.tone === 'success' ? CheckCircle2 : toast?.tone === 'error' ? XCircle : Info

  return (
    <ToastContext.Provider value={api}>
      {children}
      {toast && (
        <View
          pointerEvents="box-none"
          style={{ position: 'absolute', left: 16, right: 16, top: insets.top + 10, zIndex: 100 }}
        >
          <Pressable
            onPress={() => setToast(null)}
            style={{
              backgroundColor: colors.card,
              borderColor: palette.fg,
              borderWidth: 1,
              borderRadius: 14,
              paddingHorizontal: 14,
              paddingVertical: 12,
              flexDirection: 'row',
              alignItems: 'center',
              gap: 10,
              elevation: 6,
            }}
            accessibilityRole="alert"
          >
            <Icon size={18} color={palette.fg} />
            <Text
              className="flex-1 font-medium text-sm"
              style={{ color: colors.foreground }}
              maxFontSizeMultiplier={1.3}
            >
              {toast.message}
            </Text>
          </Pressable>
        </View>
      )}
    </ToastContext.Provider>
  )
}

export function useToast(): ToastApi {
  const ctx = useContext(ToastContext)
  if (!ctx) throw new Error('useToast must be used inside ToastProvider')
  return ctx
}
