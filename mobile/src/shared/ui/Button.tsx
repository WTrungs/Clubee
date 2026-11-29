import type { ReactNode } from 'react'
import { ActivityIndicator, Text, TouchableOpacity, View, type StyleProp, type TouchableOpacityProps, type ViewStyle } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'

export type ButtonVariant = 'primary' | 'secondary' | 'outline' | 'ghost' | 'destructive'
export type ButtonSize = 'sm' | 'md' | 'lg'

interface ButtonProps extends Omit<TouchableOpacityProps, 'children' | 'onPress' | 'style'> {
  children: ReactNode
  variant?: ButtonVariant
  size?: ButtonSize
  loading?: boolean
  leftIcon?: ReactNode
  rightIcon?: ReactNode
  fullWidth?: boolean
  onPress?: (() => void) | TouchableOpacityProps['onPress']
  style?: StyleProp<ViewStyle>
}

function isTextChildren(node: ReactNode): boolean {
  if (typeof node === 'string' || typeof node === 'number') return true
  if (Array.isArray(node)) {
    return node.every(
      (item) =>
        item === null ||
        item === undefined ||
        typeof item === 'boolean' ||
        typeof item === 'string' ||
        typeof item === 'number',
    )
  }
  return false
}

/** Nút phẳng đồng bộ bản web, dùng TouchableOpacity với style tĩnh để tương thích 100% NativeWind v4. */
export function Button({
  children,
  variant = 'primary',
  size = 'md',
  loading = false,
  disabled = false,
  leftIcon,
  rightIcon,
  fullWidth = false,
  onPress,
  style,
  ...rest
}: ButtonProps) {
  const { colors } = useAppTheme()
  const inactive = disabled || loading

  const heights: Record<ButtonSize, number> = { sm: 40, md: 46, lg: 52 }
  const padX: Record<ButtonSize, number> = { sm: 12, md: 16, lg: 20 }

  const bg =
    variant === 'primary'
      ? colors.primary
      : variant === 'destructive'
        ? colors.destructive
        : variant === 'secondary'
          ? colors.secondary
          : variant === 'outline'
            ? colors.card
            : 'transparent'

  const fg =
    variant === 'primary'
      ? colors.primaryForeground
      : variant === 'destructive'
        ? colors.destructiveForeground
        : variant === 'ghost'
          ? colors.primary
          : colors.foreground

  const borderColor = variant === 'outline' ? colors.border : 'transparent'

  return (
    <TouchableOpacity
      activeOpacity={0.82}
      disabled={inactive}
      onPress={onPress ? (event) => (onPress as (e: typeof event) => void)(event) : undefined}
      accessibilityRole="button"
      accessibilityState={{ disabled: inactive, busy: loading }}
      style={[
        {
          minHeight: heights[size],
          paddingHorizontal: padX[size],
          paddingVertical: 10,
          borderRadius: 12,
          backgroundColor: bg,
          borderWidth: variant === 'outline' ? 1 : 0,
          borderColor,
          flexDirection: 'row',
          alignItems: 'center',
          justifyContent: 'center',
          gap: 8,
          opacity: inactive ? 0.6 : 1,
          width: fullWidth ? '100%' : undefined,
        },
        style,
      ]}
      {...rest}
    >
      {loading ? (
        <ActivityIndicator size="small" color={fg} />
      ) : (
        leftIcon && <View>{leftIcon}</View>
      )}
      {isTextChildren(children) ? (
        <Text
          className={size === 'sm' ? 'font-semibold text-sm' : 'font-semibold text-[15px]'}
          style={{ color: fg, flexShrink: 1 }}
          numberOfLines={1}
          maxFontSizeMultiplier={1.25}
        >
          {children}
        </Text>
      ) : (
        children
      )}
      {!loading && rightIcon && <View>{rightIcon}</View>}
    </TouchableOpacity>
  )
}
