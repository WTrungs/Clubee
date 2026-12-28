import { useQuery } from '@tanstack/react-query'
import { useRouter } from 'expo-router'
import { CalendarDays, ChevronLeft, ChevronRight } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { Text, TouchableOpacity, View } from 'react-native'
import { blockingError } from '@/api/apiError'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { formatLongDate, formatTimeRange, toVnDateKey } from '@/shared/format/formatDate'
import { matchesKeyword } from '@/shared/lib/searchText'
import { toggleValue } from '@/shared/lib/toggleValue'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { FilterBar, FilterGroup, FilterSheet } from '@/shared/ui/FilterSheet'
import { LoadMoreFooter, SearchInput, SegmentedTabs } from '@/shared/ui/ListControls'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState, ErrorState, LoadingBlock, RefreshNotice } from '@/shared/ui/StateViews'
import { scheduleRepository } from '../model/scheduleRepository'
import { monthDays, occursOn, shiftMonth } from '../viewModel/calendarDisplay'

const relationLabels = { AUDIENCE: 'Trong phạm vi', CREATOR: 'Bạn tạo', REGISTERED: 'Đã đăng ký', WAITLISTED: 'Đang chờ chỗ', STAFF: 'Ban tổ chức', OPEN: 'Mở đăng ký' }
const kindOptions = [{ value: 'SESSION', label: 'Sinh hoạt' }, { value: 'EVENT', label: 'Sự kiện' }] as const
type ActivityKind = (typeof kindOptions)[number]['value']
export function ScheduleScreen() {
  const { user, activeClubId, activeWorkspace } = useSession()
  return <ScheduleContent key={`${user?.id}-${activeClubId}-${activeWorkspace?.kind === 'STAFF_EVENT' ? activeWorkspace.event.eventId : ''}`} />
}
function ScheduleContent() {
  const { user, activeClubId, activeWorkspace } = useSession(), { colors } = useAppTheme(), router = useRouter()
  const today = toVnDateKey(new Date())
  const [month, setMonth] = useState(today.slice(0, 7)), [selectedDay, setSelectedDay] = useState(today)
  const [mode, setMode] = useState<'list' | 'month'>('list'), [keyword, setKeyword] = useState(''), [kinds, setKinds] = useState<ActivityKind[]>([]), [filterOpen, setFilterOpen] = useState(false), [page, setPage] = useState(0)
  const days = monthDays(month)
  const weeks = Array.from({ length: days.length / 7 }, (_, index) => days.slice(index * 7, index * 7 + 7))
  const calendar = useQuery({ queryKey: ['member', 'calendar', user?.id, activeClubId, month], queryFn: () => scheduleRepository.calendar(days[0]!, days[days.length - 1]!, activeClubId ?? undefined), enabled: Boolean(user), refetchInterval: 30000 })
  const items = (calendar.data?.items ?? []).filter((item) => (activeWorkspace?.kind !== 'STAFF_EVENT' || (item.type === 'EVENT' && item.id === activeWorkspace.event.eventId)) && matchesKeyword(`${item.title} ${item.location}`, keyword) && (kinds.length === 0 || kinds.includes(item.type)))
  const visible = items.filter((item) => mode === 'month' ? occursOn(item, selectedDay) : toVnDateKey(item.startAt).slice(0, 7) === month || occursOn(item, `${month}-01`))
  useEffect(() => { setPage(0) }, [keyword, kinds, mode, month, selectedDay])
  const changeMonth = (by: number) => { const next = shiftMonth(month, by); setMonth(next); setSelectedDay(`${next}-01`) }
  return <ScreenContainer header={<ClubBannerHeader title="Lịch hoạt động" />} refreshing={calendar.isRefetching} onRefresh={() => { void calendar.refetch() }}>
    <View className="gap-4 pb-4">
      <SegmentedTabs options={[{ value: 'list', label: 'Danh sách' }, { value: 'month', label: 'Lịch tháng' }]} value={mode} onChange={setMode} />
      <View className="flex-row items-center justify-between gap-2">
        <Button variant="outline" accessibilityLabel="Tháng trước" onPress={() => changeMonth(-1)}><ChevronLeft size={18} color={colors.foreground} /></Button>
        <TouchableOpacity accessibilityRole="button" accessibilityLabel="Về tháng hiện tại" onPress={() => { setMonth(today.slice(0, 7)); setSelectedDay(today) }} style={{ minHeight: 44, justifyContent: 'center' }}><Text className="font-bold text-base" maxFontSizeMultiplier={1.25} style={{ color: colors.foreground }}>Tháng {Number(month.slice(5))}/{month.slice(0, 4)}</Text></TouchableOpacity>
        <Button variant="outline" accessibilityLabel="Tháng sau" onPress={() => changeMonth(1)}><ChevronRight size={18} color={colors.foreground} /></Button>
      </View>
      <FilterBar activeCount={kinds.length} onOpen={() => setFilterOpen(true)}>
        <SearchInput value={keyword} onChangeText={setKeyword} placeholder="Tìm hoạt động…" />
      </FilterBar>
      {calendar.isPending ? <LoadingBlock /> : blockingError(calendar) ? <ErrorState error={calendar.error} onRetry={() => { void calendar.refetch() }} /> : <>
        <RefreshNotice query={calendar} />
        {mode === 'month' && <Card padded={false} style={{ padding: 8 }}>
          <View className="flex-row">{['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map((day) => <Text key={day} className="font-semibold text-xs text-center" maxFontSizeMultiplier={1.2} style={{ flex: 1, color: colors.mutedForeground, paddingVertical: 8 }}>{day}</Text>)}</View>
          <View className="gap-1">{weeks.map((week) => <View key={week[0]} className="flex-row">{week.map((day) => {
            const active = day === selectedDay, hasItems = items.some((item) => occursOn(item, day))
            return <TouchableOpacity key={day} accessibilityRole="button" accessibilityState={{ selected: active }} accessibilityLabel={`${formatLongDate(day)}${hasItems ? ', có hoạt động' : ''}`} onPress={() => { setSelectedDay(day); setPage(0) }} activeOpacity={0.8} style={{ flex: 1, minHeight: 46, alignItems: 'center', justifyContent: 'center', gap: 4, borderRadius: 10, backgroundColor: active ? colors.primary : day === today ? colors.primarySoft : 'transparent' }}>
              <Text className="font-semibold text-sm" maxFontSizeMultiplier={1.2} style={{ color: active ? colors.primaryForeground : day.startsWith(month) ? colors.foreground : colors.mutedForeground }}>{Number(day.slice(8))}</Text>
              <View style={{ width: 4, height: 4, borderRadius: 2, backgroundColor: hasItems ? active ? colors.primaryForeground : colors.primary : 'transparent' }} />
            </TouchableOpacity>
          })}</View>)}</View>
        </Card>}
        {mode === 'month' && <Text className="font-bold text-sm" style={{ color: colors.foreground }}>{formatLongDate(selectedDay)}</Text>}
        {visible.length === 0 && <EmptyState icon={CalendarDays} title="Chưa có hoạt động phù hợp" description="Thử đổi ngày, tháng hoặc bỏ bộ lọc." />}
        {visible.slice(page * 10, (page + 1) * 10).map((item) => <Card key={`${item.type}-${item.id}`} className="gap-2" onPress={() => router.push({ pathname: item.type === 'EVENT' ? '/events/[id]' : '/sessions/[id]', params: { id: item.id, clubId: item.clubId } })}>
          <View className="flex-row flex-wrap gap-2"><Badge label={item.type === 'SESSION' ? 'Sinh hoạt' : 'Sự kiện'} tone={item.type === 'SESSION' ? 'info' : 'progress'} />{item.cancelled && <Badge label="Đã hủy" tone="danger" />}</View>
          <Text className="font-bold text-base" style={{ color: colors.foreground }}>{item.title}</Text>
          {!activeClubId && <Text className="font-medium text-xs" style={{ color: colors.primary }}>{item.clubName}</Text>}
          <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{formatTimeRange(item.startAt, item.endAt)}</Text>
          <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{item.location || 'Trực tuyến'}</Text>
          <View className="flex-row flex-wrap gap-2">{item.relations.map((relation) => <Badge key={relation} label={relationLabels[relation]} tone={relation === 'REGISTERED' ? 'success' : relation === 'WAITLISTED' ? 'warning' : 'neutral'} />)}</View>
        </Card>)}
        <LoadMoreFooter page={page} totalPages={Math.ceil(visible.length / 10)} totalElements={visible.length} onLoadMore={() => setPage((p) => p + 1)} onPrevPage={() => setPage((p) => Math.max(0, p - 1))} />
      </>}
    </View>
    <FilterSheet open={filterOpen} onClose={() => setFilterOpen(false)} activeCount={kinds.length} onClear={() => setKinds([])}>
      <FilterGroup title="Loại hoạt động" options={kindOptions} selected={kinds} onSelect={(value) => setKinds((old) => toggleValue(old, value))} />
    </FilterSheet>
  </ScreenContainer>
}
