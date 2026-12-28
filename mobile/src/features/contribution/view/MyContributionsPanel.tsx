import { useQuery } from '@tanstack/react-query'
import { Award } from 'lucide-react-native'
import { useState } from 'react'
import { Text, View } from 'react-native'
import { ApiError, blockingError } from '@/api/apiError'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { PeriodPicker, PeriodPlaceholder } from '@/features/report/view/PeriodPicker'
import { usePeriodFilter } from '@/features/report/viewModel/usePeriodFilter'
import { formatDateTime } from '@/shared/format/formatDate'
import { matchesKeyword } from '@/shared/lib/searchText'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Card } from '@/shared/ui/Card'
import { FilterBar, FilterGroup, FilterSheet } from '@/shared/ui/FilterSheet'
import { LoadMoreFooter, SearchInput } from '@/shared/ui/ListControls'
import { EmptyState, ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { contributionRepository, type ContributionSource } from '../model/contributionRepository'
const sources: Record<ContributionSource, string> = {
  ATTENDANCE: 'Điểm danh',
  ATTENDANCE_EDIT: 'Sửa điểm danh',
  TASK: 'Công việc',
  EVENT_ROLE: 'Ban tổ chức sự kiện',
  MANUAL: 'Điều chỉnh thủ công',
}
const sourceOptions = [{ value: 'ALL', label: 'Tất cả nguồn' }, ...Object.entries(sources).map(([value, label]) => ({ value, label }))]
export function MyContributionsPanel({ clubId }: { clubId: string }) {
  const { user } = useSession(), { colors } = useAppTheme()
  const [page, setPage] = useState(0), [keyword, setKeyword] = useState(''), [source, setSource] = useState('ALL'), [filterOpen, setFilterOpen] = useState(false)
  const periodFilter = usePeriodFilter(clubId, () => setPage(0)), period = periodFilter.period
  const activeCount = (periodFilter.isDefault ? 0 : 1) + (source === 'ALL' ? 0 : 1)
  const selectSource = (value: string) => { setSource(value); setPage(0) }
  const list = useQuery({ queryKey: ['member', 'report', 'contributions', user?.id, clubId, period], queryFn: () => contributionRepository.mine(clubId, period!), enabled: Boolean(period) })
  const rows = (list.data?.records ?? []).filter((entry) => matchesKeyword(`${entry.refLabel} ${entry.detail} ${sources[entry.source]} ${entry.reason ?? ''}`, keyword) && (source === 'ALL' || entry.source === source))
  return <View className="gap-4">
    <FilterBar activeCount={activeCount} onOpen={() => setFilterOpen(true)}>
      <SearchInput value={keyword} onChangeText={(value) => { setKeyword(value); setPage(0) }} placeholder="Tìm nguồn điểm…" />
    </FilterBar>
    {!period ? <PeriodPlaceholder filter={periodFilter} /> : list.isPending ? <LoadingBlock /> : list.error instanceof ApiError && list.error.status === 404
        ? <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Chức năng điểm đóng góp chưa sẵn sàng trên máy chủ.</Text>
        : blockingError(list) ? <ErrorState error={list.error} onRetry={() => { void list.refetch() }} /> : list.data ? <>
      <Card className="gap-1"><Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Tổng điểm ({periodFilter.label})</Text><Text className="font-bold text-3xl" style={{ color: colors.primary }}>{list.data.total}</Text>{list.data.bySource.map((row) => <Text key={row.source} className="font-medium text-sm" style={{ color: colors.foreground }}>{sources[row.source]}: {row.points} điểm ({row.count} bản ghi)</Text>)}</Card>
      {rows.length === 0 && <EmptyState icon={Award} title="Không có điểm phù hợp" description="Thử đổi kỳ hoặc bộ lọc; CLB cũng có thể chưa bật quy tắc tính điểm." />}
      {rows.slice(page * 10, (page + 1) * 10).map((entry) => <Card key={entry.id} className="gap-2"><Badge label={sources[entry.source]} tone={entry.points < 0 ? 'warning' : 'success'} /><Text className="font-bold text-base" style={{ color: colors.foreground }}>{entry.refLabel || entry.detail}</Text>{Boolean(entry.refLabel && entry.detail && entry.refLabel !== entry.detail) && <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{entry.detail}</Text>}<Text className="font-bold text-xl" style={{ color: entry.points < 0 ? colors.status.danger.fg : colors.status.success.fg }}>{entry.points > 0 ? '+' : ''}{entry.points} điểm</Text><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{formatDateTime(entry.at)}</Text>{Boolean(entry.reason) && <Text className="font-sans text-sm" style={{ color: colors.foreground }}>Lý do: {entry.reason}</Text>}{entry.adjustedBy && <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Điều chỉnh bởi {entry.adjustedBy.fullName}</Text>}</Card>)}
      <LoadMoreFooter page={page} totalPages={Math.ceil(rows.length / 10)} totalElements={rows.length} loading={list.isFetching} onLoadMore={() => setPage((p) => p + 1)} onPrevPage={() => setPage((p) => Math.max(0, p - 1))} />
    </> : null}
    <FilterSheet open={filterOpen} onClose={() => setFilterOpen(false)} activeCount={activeCount} onClear={() => { periodFilter.reset(); selectSource('ALL') }}>
      <PeriodPicker filter={periodFilter} />
      <FilterGroup title="Nguồn điểm" options={sourceOptions} selected={[source]} onSelect={selectSource} />
    </FilterSheet>
  </View>
}
