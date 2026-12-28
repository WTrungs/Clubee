import { focusManager } from '@tanstack/react-query'
import { AppState, Platform } from 'react-native'

/** Điện thoại không có sự kiện "quay lại tab" như trình duyệt, nên phải tự báo khi app được mở lại để dữ liệu cũ được tải mới. */
export function refetchOnAppForeground(): void {
  if (Platform.OS === 'web') return
  focusManager.setEventListener((setFocused) => {
    const subscription = AppState.addEventListener('change', (status) => setFocused(status === 'active'))
    return () => subscription.remove()
  })
}
