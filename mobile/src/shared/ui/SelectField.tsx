import { Check, ChevronDown } from 'lucide-react-native'
import { useState } from 'react'
import { Pressable, Text, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { BottomSheet } from './BottomSheet'

interface SelectFieldProps {
  title: string
  placeholder: string
  value: string
  options: ReadonlyArray<{ value: string; label: string }>
  onChange: (value: string) => void
  disabled?: boolean
  hasError?: boolean
}

/** Ô chọn một giá trị, danh sách mở ở trang trượt từ đáy. */
export function SelectField({ title, placeholder, value, options, onChange, disabled = false, hasError = false }: SelectFieldProps) {
  const { colors } = useAppTheme()
  const [open, setOpen] = useState(false)
  const selected = options.find((option) => option.value === value)

  return (
    <>
      <Pressable
        onPress={() => setOpen(true)}
        disabled={disabled}
        accessibilityRole="button"
        accessibilityLabel={`${title}: ${selected?.label ?? placeholder}`}
        accessibilityState={{ disabled }}
        className="flex-row items-center justify-between gap-2 px-3"
        style={{
          minHeight: 46,
          borderRadius: 12,
          borderWidth: 1.5,
          borderColor: hasError ? colors.destructive : colors.border,
          backgroundColor: colors.card,
          opacity: disabled ? 0.55 : 1,
        }}
      >
        <Text className="flex-1 font-sans text-[15px]" style={{ color: selected ? colors.foreground : colors.mutedForeground }} numberOfLines={1}>
          {selected?.label ?? placeholder}
        </Text>
        <ChevronDown size={18} color={colors.mutedForeground} />
      </Pressable>

      <BottomSheet open={open} onClose={() => setOpen(false)} title={title}>
        <View className="gap-1">
          {options.map((option) => {
            const active = option.value === value
            return (
              <Pressable
                key={option.value}
                onPress={() => {
                  onChange(option.value)
                  setOpen(false)
                }}
                accessibilityRole="button"
                accessibilityState={{ selected: active }}
                className="flex-row items-center justify-between gap-2 rounded-xl px-3"
                style={{ minHeight: 46, backgroundColor: active ? colors.primarySoft : 'transparent' }}
              >
                <Text className={active ? 'flex-1 font-semibold text-sm' : 'flex-1 font-sans text-sm'} style={{ color: active ? colors.onPrimarySoft : colors.foreground }}>
                  {option.label}
                </Text>
                {active && <Check size={18} color={colors.onPrimarySoft} />}
              </Pressable>
            )
          })}
        </View>
      </BottomSheet>
    </>
  )
}
