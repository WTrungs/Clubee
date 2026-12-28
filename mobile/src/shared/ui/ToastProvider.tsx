import { CheckCircle2, Info, XCircle } from 'lucide-react-native'
import { createContext, useCallback, useContext, useEffect, useId, useMemo, useRef, useState, type ReactNode } from 'react'
import { Pressable, Text, View } from 'react-native'
import { useSafeAreaInsets } from 'react-native-safe-area-context'
import { addToastHost, removeToastHost, topToastHost, type ToastHosts } from '@/shared/lib/toastHosts'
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

interface ToastState {
  toast: ToastItem | null
  dismiss: () => void
  topHost: string | null
  registerHost: (id: string) => () => void
}

const ToastContext = createContext<ToastApi | null>(null)
/** Tách khỏi ToastContext để màn hình chỉ gọi toast không phải vẽ lại khi toast hiện hoặc tắt. */
const ToastStateContext = createContext<ToastState | null>(null)

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toast, setToast] = useState<ToastItem | null>(null)
  const [hosts, setHosts] = useState<ToastHosts>([])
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

  const dismiss = useCallback(() => setToast(null), [])
  const registerHost = useCallback((id: string) => {
    setHosts((current) => addToastHost(current, id))
    return () => setHosts((current) => removeToastHost(current, id))
  }, [])
  const topHost = topToastHost(hosts)
  const state = useMemo<ToastState>(() => ({ toast, dismiss, topHost, registerHost }), [toast, dismiss, topHost, registerHost])

  return (
    <ToastContext.Provider value={api}>
      <ToastStateContext.Provider value={state}>
        {children}
        {topHost === null && <ToastCard />}
      </ToastStateContext.Provider>
    </ToastContext.Provider>
  )
}

/**
 * Đặt bên trong mỗi Modal để toast hiện trên hộp thoại thay vì bị hộp thoại che.
 * `active` là trạng thái mở của hộp: đóng thì trả toast về gốc app ngay, không đợi hết hiệu ứng.
 */
export function ToastViewport({ active }: { active: boolean }) {
  const id = useId()
  const { topHost, registerHost } = useToastState()
  useEffect(() => (active ? registerHost(id) : undefined), [active, id, registerHost])
  return topHost === id ? <ToastCard /> : null
}

/** Thẻ toast đang hiện, nằm sát mép trên của khung chứa nó. */
function ToastCard() {
  const insets = useSafeAreaInsets()
  const { colors } = useAppTheme()
  const { toast, dismiss } = useToastState()
  if (!toast) return null

  const palette =
    toast.tone === 'success' ? colors.status.success : toast.tone === 'error' ? colors.status.danger : colors.status.info
  const Icon = toast.tone === 'success' ? CheckCircle2 : toast.tone === 'error' ? XCircle : Info

  return (
    <View
      pointerEvents="box-none"
      style={{ position: 'absolute', left: 16, right: 16, top: insets.top + 10, zIndex: 100 }}
    >
      <Pressable
        onPress={dismiss}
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
  )
}

function useToastState(): ToastState {
  const ctx = useContext(ToastStateContext)
  if (!ctx) throw new Error('ToastViewport must be used inside ToastProvider')
  return ctx
}

export function useToast(): ToastApi {
  const ctx = useContext(ToastContext)
  if (!ctx) throw new Error('useToast must be used inside ToastProvider')
  return ctx
}
