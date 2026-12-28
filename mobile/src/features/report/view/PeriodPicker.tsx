import { Text, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Button } from '@/shared/ui/Button'
import { FilterGroup, type FilterOption } from '@/shared/ui/FilterSheet'
import { FormAlert, FormField, Input } from '@/shared/ui/Input'
import { ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import type { PeriodKind } from '../model/reportTypes'
import type { PeriodFilter } from '../viewModel/usePeriodFilter'

const kinds: Array<FilterOption<PeriodKind>> = [
  { value: 'MONTH', label: 'Tháng' },
  { value: 'SEMESTER', label: 'Học kỳ' },
  { value: 'TERM', label: 'Nhiệm kỳ' },
  { value: 'CUSTOM', label: 'Khoảng ngày' },
]

const optionTitles: Record<PeriodKind, string> = {
  MONTH: 'Chọn tháng',
  SEMESTER: 'Chọn học kỳ',
  TERM: 'Chọn nhiệm kỳ',
  CUSTOM: 'Chọn khoảng ngày',
}

export function PeriodPicker({ filter }: { filter: PeriodFilter }) {
  const { colors } = useAppTheme()
  return (
    <>
      <FilterGroup title="Xem theo kỳ" options={kinds} selected={[filter.kind]} onSelect={filter.selectKind} />
      {filter.kind === 'CUSTOM' ? (
        <View className="gap-3">
          <FormField label="Từ ngày (dd/mm/yyyy)">
            <Input value={filter.fromText} onChangeText={filter.setFromText} placeholder="01/11/2026" maxLength={10} />
          </FormField>
          <FormField label="Đến ngày (dd/mm/yyyy)">
            <Input value={filter.toText} onChangeText={filter.setToText} placeholder="30/11/2026" maxLength={10} />
          </FormField>
          <FormAlert message={filter.error} />
          {Boolean(filter.label) && (
            <Text className="font-medium text-sm" style={{ color: colors.primary }}>
              Đang xem {filter.label}
            </Text>
          )}
          <Button variant="secondary" onPress={filter.applyCustom}>
            Áp dụng khoảng ngày
          </Button>
        </View>
      ) : filter.loading ? (
        <LoadingBlock label="Đang tải các kỳ…" />
      ) : filter.loadError ? (
        <ErrorState error={filter.loadError} onRetry={filter.retry} />
      ) : filter.options.length === 0 ? (
        <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
          CLB chưa có kỳ nào thuộc loại này.
        </Text>
      ) : (
        <FilterGroup
          title={optionTitles[filter.kind]}
          options={filter.options.map((option) => ({ value: option.key, label: option.label }))}
          selected={filter.period?.key ? [filter.period.key] : []}
          onSelect={filter.selectKey}
        />
      )}
    </>
  )
}

export function PeriodPlaceholder({ filter }: { filter: PeriodFilter }) {
  const { colors } = useAppTheme()
  if (filter.kind !== 'CUSTOM' && filter.loading) return <LoadingBlock label="Đang tải các kỳ…" />
  if (filter.kind !== 'CUSTOM' && filter.loadError) return <ErrorState error={filter.loadError} onRetry={filter.retry} />
  return (
    <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
      {filter.kind === 'CUSTOM' ? 'Mở bộ lọc, nhập khoảng ngày rồi bấm “Áp dụng khoảng ngày” để xem dữ liệu.' : 'Chọn kỳ khác trong bộ lọc để xem dữ liệu.'}
    </Text>
  )
}
