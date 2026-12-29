import { useCallback, useEffect, useState } from 'react'
import { Keyboard, Platform, useWindowDimensions, type LayoutChangeEvent } from 'react-native'
import { useSafeAreaInsets } from 'react-native-safe-area-context'
import { modalKeyboardOffset, trackModalFrame, type ModalFrame } from '@/shared/lib/modalKeyboard'
import { useKeyboardHeight } from './useKeyboardHeight'

interface ModalKeyboard {
  /** Gắn vào View ngoài cùng của Modal để đo khung thật. */
  onLayout: (event: LayoutChangeEvent) => void
  /** Khoảng đệm dưới của View ngoài cùng. */
  bottomOffset: number
  /** Chiều cao còn lại phía trên bàn phím. */
  visibleHeight: number
  keyboardOpen: boolean
}

/** Tránh bàn phím cho nội dung trong Modal, đúng cả khi Android tự thu nhỏ khung lẫn khi không. */
export function useModalKeyboard(open: boolean): ModalKeyboard {
  const insets = useSafeAreaInsets()
  const { height: windowHeight } = useWindowDimensions()
  const keyboardHeight = useKeyboardHeight()
  const [frame, setFrame] = useState<ModalFrame | null>(null)

  // Bàn phím của màn hình nền còn mở lúc này sẽ làm đo sai chiều cao hộp thoại.
  useEffect(() => {
    if (open) Keyboard.dismiss()
  }, [open])

  const onLayout = useCallback((event: LayoutChangeEvent) => {
    const { width, height } = event.nativeEvent.layout
    setFrame((previous) => trackModalFrame(previous, width, height))
  }, [])

  const bottomOffset = modalKeyboardOffset({
    keyboardHeight,
    bottomInset: Platform.OS === 'android' ? insets.bottom : 0,
    frame,
  })
  return {
    onLayout,
    bottomOffset,
    visibleHeight: (frame?.current ?? windowHeight) - bottomOffset,
    keyboardOpen: keyboardHeight > 0,
  }
}
