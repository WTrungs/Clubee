import { Search, X } from 'lucide-react-native'
import { useEffect } from 'react'
import { Pressable, Text, TextInput, TouchableOpacity, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Button } from './Button'

export function SearchInput({
  value,
  onChangeText,
  placeholder = 'Tìm kiếm…',
}: {
  value: string
  onChangeText: (text: string) => void
  placeholder?: string
}) {
  const { colors } = useAppTheme()
  return (
    <View
      style={{
        flexDirection: 'row',
        alignItems: 'center',
        backgroundColor: colors.card,
        borderColor: colors.border,
        borderWidth: 1,
        borderRadius: 12,
        paddingHorizontal: 12,
        minHeight: 44,
        gap: 8,
      }}
    >
      <Search size={18} color={colors.mutedForeground} />
      <TextInput
        value={value}
        onChangeText={onChangeText}
        placeholder={placeholder}
        placeholderTextColor={colors.mutedForeground}
        returnKeyType="search"
        className="flex-1 font-sans text-sm"
        style={{ color: colors.foreground, paddingVertical: 8, minWidth: 0 }}
      />
      {value.length > 0 && (
        <Pressable onPress={() => onChangeText('')} hitSlop={10} accessibilityLabel="Xóa từ khóa">
          <X size={17} color={colors.mutedForeground} />
        </Pressable>
      )}
    </View>
  )
}

export function FilterChip({
  label,
  selected,
  count,
  onPress,
}: {
  label: string
  selected: boolean
  count?: number
  onPress: () => void
}) {
  const { colors } = useAppTheme()
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityState={{ selected }}
      style={{
        minHeight: 36,
        paddingHorizontal: 12,
        paddingVertical: 6,
        borderRadius: 999,
        borderWidth: 1,
        borderColor: selected ? colors.primary : colors.border,
        backgroundColor: selected ? colors.primarySoft : colors.card,
        flexDirection: 'row',
        alignItems: 'center',
        gap: 6,
      }}
    >
      <Text
        className="font-semibold text-xs"
        style={{ color: selected ? colors.onPrimarySoft : colors.foreground }}
        maxFontSizeMultiplier={1.25}
      >
        {label}
      </Text>
      {count !== undefined && count > 0 && (
        <Text
          className="font-bold text-xs"
          style={{ color: selected ? colors.onPrimarySoft : colors.mutedForeground }}
          maxFontSizeMultiplier={1.2}
        >
          {count}
        </Text>
      )}
    </Pressable>
  )
}

/** Thanh tab phân đoạn dùng chung (chuyển Danh sách / Lịch tháng, Quỹ / Điểm / Báo cáo…). */
export function SegmentedTabs<T extends string>({
  options,
  value,
  onChange,
}: {
  options: Array<{ value: T; label: string; count?: number }>
  value: T
  onChange: (next: T) => void
}) {
  const { colors } = useAppTheme()
  return (
    <View
      style={{
        flexDirection: 'row',
        backgroundColor: colors.muted,
        borderRadius: 12,
        padding: 4,
        borderWidth: 1,
        borderColor: colors.border,
        gap: 4,
      }}
    >
      {options.map((opt) => {
        const active = opt.value === value
        return (
          <TouchableOpacity
            key={opt.value}
            activeOpacity={0.8}
            accessibilityRole="tab"
            accessibilityState={{ selected: active }}
            onPress={() => onChange(opt.value)}
            style={{
              flex: 1,
              minHeight: 40,
              borderRadius: 9,
              paddingHorizontal: 10,
              paddingVertical: 8,
              alignItems: 'center',
              justifyContent: 'center',
              flexDirection: 'row',
              gap: 6,
              backgroundColor: active ? colors.card : 'transparent',
            }}
          >
            <Text
              className="font-semibold text-xs"
              style={{ color: active ? colors.primary : colors.mutedForeground }}
              numberOfLines={1}
              maxFontSizeMultiplier={1.2}
            >
              {opt.label}
            </Text>
            {opt.count !== undefined && opt.count > 0 && (
              <Text
                className="font-bold text-[11px]"
                style={{ color: active ? colors.primary : colors.mutedForeground }}
                maxFontSizeMultiplier={1.15}
              >
                {opt.count}
              </Text>
            )}
          </TouchableOpacity>
        )
      })}
    </View>
  )
}

/** FR-RPT-01: phân trang chuẩn trên mobile (Trang trước / Trang sau). */
export function LoadMoreFooter({
  page,
  totalPages,
  totalElements,
  loading,
  onLoadMore,
  onPrevPage,
}: {
  page: number
  totalPages: number
  totalElements: number
  loading?: boolean
  onLoadMore: () => void
  onPrevPage?: () => void
}) {
  const { colors } = useAppTheme()
  // Danh sách vừa ngắn lại (đọc hết, lọc khác) nên trang đang đứng không còn: lùi dần về trang cuối còn dữ liệu.
  const beyondLast = totalPages > 0 && page >= totalPages
  useEffect(() => {
    if (beyondLast) onPrevPage?.()
  }, [beyondLast, page, onPrevPage])
  if (totalElements === 0) return null
  const hasPrev = page > 0 && Boolean(onPrevPage)
  const hasMore = page + 1 < totalPages
  return (
    <View className="items-center py-4 gap-2">
      <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
        Trang {page + 1}/{totalPages}
      </Text>
      {(hasPrev || hasMore) && (
        <View className="flex-row items-center gap-2">
          {hasPrev && onPrevPage && (
            <Button variant="outline" size="sm" disabled={loading} onPress={onPrevPage}>
              Trang trước
            </Button>
          )}
          {hasMore && (
            <Button variant="outline" size="sm" loading={loading} onPress={onLoadMore}>
              Trang sau
            </Button>
          )}
        </View>
      )}
    </View>
  )
}
