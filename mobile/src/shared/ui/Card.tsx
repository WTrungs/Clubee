import type { ReactNode } from 'react'
import { TouchableOpacity, View, type ViewProps } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'

interface CardProps extends ViewProps {
  children: ReactNode
  padded?: boolean
  onPress?: () => void
}

export function Card({ children, padded = true, onPress, style, ...rest }: CardProps) {
  const { colors } = useAppTheme()
  const baseStyle = {
    backgroundColor: colors.card,
    borderColor: colors.border,
    borderWidth: 1,
    borderRadius: 16,
    padding: padded ? 16 : 0,
  }

  if (onPress) {
    return (
      <TouchableOpacity activeOpacity={0.85} onPress={onPress} accessibilityRole="button" style={[baseStyle, style]} {...rest}>
        {children}
      </TouchableOpacity>
    )
  }

  return (
    <View style={[baseStyle, style]} {...rest}>
      {children}
    </View>
  )
}
