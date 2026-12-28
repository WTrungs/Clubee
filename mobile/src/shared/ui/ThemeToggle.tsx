import { Moon, Sun } from 'lucide-react-native'
import { Pressable } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { LIGHT_COLORS } from '@/shared/theme/tokens'

/** Nút đổi giao diện Sáng/Tối. `onImage` dùng khi nút nằm trên ảnh nền tối. */
export function ThemeToggle({ onImage = false }: { onImage?: boolean }) {
  const { colors, isDark, toggleTheme } = useAppTheme()
  const iconColor = onImage ? LIGHT_COLORS.brandForeground : colors.foreground
  const Icon = isDark ? Sun : Moon
  return (
    <Pressable
      onPress={toggleTheme}
      accessibilityRole="button"
      accessibilityLabel={isDark ? 'Chuyển sang giao diện sáng' : 'Chuyển sang giao diện tối'}
      hitSlop={4}
      style={{
        width: 40,
        height: 40,
        borderRadius: 12,
        backgroundColor: onImage ? 'rgba(0, 0, 0, 0.35)' : colors.muted,
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <Icon size={18} color={iconColor} />
    </Pressable>
  )
}
