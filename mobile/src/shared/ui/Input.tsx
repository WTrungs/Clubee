import { AlertCircle, Eye, EyeOff } from 'lucide-react-native'
import { useState, type ReactNode } from 'react'
import { Pressable, Text, TextInput, View, type TextInputProps } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'

interface FormFieldProps {
  label: string
  required?: boolean
  error?: string
  hint?: string
  labelAside?: ReactNode
  children: ReactNode
}

export function FormField({ label, required, error, hint, labelAside, children }: FormFieldProps) {
  const { colors } = useAppTheme()
  return (
    <View className="gap-1.5">
      <View className="flex-row items-center justify-between gap-2">
        <Text className="font-semibold text-sm flex-shrink" style={{ color: colors.foreground }} maxFontSizeMultiplier={1.3}>
          {label}
          {required && <Text style={{ color: colors.destructive }}> *</Text>}
        </Text>
        {labelAside}
      </View>
      {children}
      {error ? (
        <Text className="font-medium text-xs" style={{ color: colors.destructive }} maxFontSizeMultiplier={1.3}>
          {error}
        </Text>
      ) : hint ? (
        <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }} maxFontSizeMultiplier={1.3}>
          {hint}
        </Text>
      ) : null}
    </View>
  )
}

interface InputProps extends TextInputProps {
  hasError?: boolean
  rightElement?: ReactNode
}

export function Input({ hasError, rightElement, multiline, style, onFocus, onBlur, ...rest }: InputProps) {
  const { colors } = useAppTheme()
  const [focused, setFocused] = useState(false)

  return (
    <View
      style={{
        flexDirection: 'row',
        alignItems: multiline ? 'flex-start' : 'center',
        borderWidth: 1.5,
        borderColor: hasError ? colors.destructive : focused ? colors.primary : colors.border,
        backgroundColor: colors.card,
        borderRadius: 12,
        minHeight: multiline ? 92 : 46,
        paddingHorizontal: 12,
        paddingVertical: multiline ? 10 : 0,
      }}
    >
      <TextInput
        placeholderTextColor={colors.mutedForeground}
        onFocus={(e) => {
          setFocused(true)
          onFocus?.(e)
        }}
        onBlur={(e) => {
          setFocused(false)
          onBlur?.(e)
        }}
        multiline={multiline}
        textAlignVertical={multiline ? 'top' : 'center'}
        className="flex-1 font-sans text-[15px]"
        style={[{ color: colors.foreground, paddingVertical: multiline ? 0 : 10 }, style]}
        {...rest}
      />
      {rightElement && <View className="ml-2">{rightElement}</View>}
    </View>
  )
}

export function PasswordInput(props: Omit<InputProps, 'secureTextEntry' | 'rightElement'>) {
  const { colors } = useAppTheme()
  const [visible, setVisible] = useState(false)
  return (
    <Input
      secureTextEntry={!visible}
      autoCapitalize="none"
      autoCorrect={false}
      rightElement={
        <Pressable
          onPress={() => setVisible((v) => !v)}
          hitSlop={10}
          accessibilityRole="button"
          accessibilityLabel={visible ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
        >
          {visible ? <EyeOff size={20} color={colors.mutedForeground} /> : <Eye size={20} color={colors.mutedForeground} />}
        </Pressable>
      }
      {...props}
    />
  )
}

export function FormAlert({ message }: { message: string | null | undefined }) {
  const { colors } = useAppTheme()
  if (!message) return null
  return (
    <View
      accessibilityRole="alert"
      style={{
        backgroundColor: colors.status.danger.bg,
        borderRadius: 12,
        paddingHorizontal: 12,
        paddingVertical: 10,
        flexDirection: 'row',
        alignItems: 'flex-start',
        gap: 8,
      }}
    >
      <AlertCircle size={18} color={colors.status.danger.fg} style={{ marginTop: 1 }} />
      <Text className="flex-1 font-medium text-sm" style={{ color: colors.status.danger.fg }}>
        {message}
      </Text>
    </View>
  )
}
