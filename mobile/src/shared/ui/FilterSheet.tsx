import { ListFilter } from 'lucide-react-native'
import type { ReactNode } from 'react'
import { Text, TouchableOpacity, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { BottomSheet } from './BottomSheet'
import { Button } from './Button'
import { FilterChip } from './ListControls'

export interface FilterOption<T extends string> {
  value: T
  label: string
}

export function toggleValue<T>(values: readonly T[], value: T): T[] {
  return values.includes(value) ? values.filter((item) => item !== value) : [...values, value]
}

export function FilterBar({
  children,
  activeCount,
  onOpen,
}: {
  children: ReactNode
  activeCount: number
  onOpen: () => void
}) {
  const { colors } = useAppTheme()
  const active = activeCount > 0
  return (
    <View className="flex-row items-center gap-2">
      <View className="flex-1 min-w-0">{children}</View>
      <TouchableOpacity
        activeOpacity={0.8}
        onPress={onOpen}
        accessibilityRole="button"
        accessibilityLabel={active ? `Bộ lọc, đang bật ${activeCount}` : 'Bộ lọc'}
        style={{
          minHeight: 44,
          paddingHorizontal: 12,
          borderRadius: 12,
          borderWidth: 1,
          borderColor: active ? colors.primary : colors.border,
          backgroundColor: active ? colors.primarySoft : colors.card,
          flexDirection: 'row',
          alignItems: 'center',
          gap: 6,
        }}
      >
        <ListFilter size={17} color={active ? colors.onPrimarySoft : colors.foreground} />
        <Text
          className="font-semibold text-sm"
          style={{ color: active ? colors.onPrimarySoft : colors.foreground }}
          maxFontSizeMultiplier={1.2}
        >
          Bộ lọc
        </Text>
        {active && (
          <View
            style={{
              minWidth: 20,
              height: 20,
              borderRadius: 10,
              paddingHorizontal: 5,
              backgroundColor: colors.primary,
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Text className="font-bold text-[11px]" style={{ color: colors.primaryForeground }} maxFontSizeMultiplier={1.1}>
              {activeCount}
            </Text>
          </View>
        )}
      </TouchableOpacity>
    </View>
  )
}

export function FilterSheet({
  open,
  onClose,
  onClear,
  activeCount,
  children,
}: {
  open: boolean
  onClose: () => void
  onClear: () => void
  activeCount: number
  children: ReactNode
}) {
  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      title="Bộ lọc"
      footer={
        <View className="flex-row gap-2.5">
          <View className="flex-1">
            <Button variant="outline" fullWidth disabled={activeCount === 0} onPress={onClear}>
              Xóa bộ lọc
            </Button>
          </View>
          <View className="flex-1">
            <Button fullWidth onPress={onClose}>
              Xong
            </Button>
          </View>
        </View>
      }
    >
      <View className="gap-5">{children}</View>
    </BottomSheet>
  )
}

export function FilterGroup<T extends string>({
  title,
  options,
  selected,
  onSelect,
}: {
  title: string
  options: ReadonlyArray<FilterOption<T>>
  selected: readonly T[]
  onSelect: (value: T) => void
}) {
  const { colors } = useAppTheme()
  return (
    <View className="gap-2.5">
      <Text className="font-bold text-sm" style={{ color: colors.foreground }}>
        {title}
      </Text>
      <View className="flex-row flex-wrap gap-2">
        {options.map((option) => (
          <FilterChip
            key={option.value}
            label={option.label}
            selected={selected.includes(option.value)}
            onPress={() => onSelect(option.value)}
          />
        ))}
      </View>
    </View>
  )
}
