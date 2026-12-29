import type { CSSProperties } from 'react'
import { Toaster as Sonner } from 'sonner'
import { useMediaQuery } from '@/shared/hooks/useMediaQuery'
import { useTheme } from '@/shared/theme/themeContext'

/** Màn hẹp hiện toast ở đáy để không che chuông và menu tài khoản trên header. */
const MOBILE_OFFSET = { bottom: 'calc(16px + env(safe-area-inset-bottom))' }

/** Nút X ở góc phải trên của toast (sonner mặc định đặt bên trái). */
const CLOSE_BUTTON_RIGHT = {
  '--toast-close-button-start': 'unset',
  '--toast-close-button-end': '0',
  '--toast-close-button-transform': 'translate(35%, -35%)',
} as CSSProperties

export function Toaster() {
  const { scheme } = useTheme()
  const narrow = useMediaQuery('(max-width: 639px)')
  return (
    <Sonner
      theme={scheme}
      position={narrow ? 'bottom-center' : 'top-center'}
      mobileOffset={MOBILE_OFFSET}
      richColors
      closeButton
      style={CLOSE_BUTTON_RIGHT}
      toastOptions={{ className: 'font-sans', duration: 5000 }}
    />
  )
}
