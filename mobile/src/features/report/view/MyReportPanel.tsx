import { useQuery } from '@tanstack/react-query'
import { History } from 'lucide-react-native'
import { useState } from 'react'
import { ScrollView, Text, View } from 'react-native'
import { ApiError } from '@/api/apiError'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { contributionRepository } from '@/features/contribution/model/contributionRepository'
import { formatDate } from '@/shared/format/formatDate'
import { formatMoney } from '@/shared/format/formatMoney'
import { matchesKeyword } from '@/shared/lib/searchText'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Card } from '@/shared/ui/Card'
import { FilterChip, LoadMoreFooter, SearchInput, SegmentedTabs } from '@/shared/ui/ListControls'
import { EmptyState, ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { reportRepository } from '../model/reportRepository'
import type { ClubHistory, PeriodQuery } from '../model/reportTypes'
import { AttendanceStats, StatGrid } from './ReportBlocks'
import { PeriodPicker } from './PeriodPicker'

const attendanceLabels = { PRESENT: 'Có mặt', LATE: 'Đi muộn', EXCUSED: 'Vắng có phép', ABSENT: 'Vắng không phép' }
export function MyReportPanel() {
  const { user, activeClubId } = useSession()
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const clubs = useQuery({ queryKey: ['member', 'report', 'clubs', user?.id], queryFn: reportRepository.clubs, enabled: Boolean(user) })
  const clubId = selectedId ?? (clubs.data?.some((c) => c.clubId === activeClubId) ? activeClubId : clubs.data?.[0]?.clubId)
  const club = clubs.data?.find((c) => c.clubId === clubId)
  return <View className="gap-4">
    {clubs.isPending ? <LoadingBlock /> : clubs.error ? <ErrorState error={clubs.error} onRetry={() => { void clubs.refetch() }} /> : !club ? <EmptyState icon={History} title="Bạn chưa có lịch sử thành viên" /> : <>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>{clubs.data.map((c) => <FilterChip key={c.clubId} label={`${c.clubName}${c.status === 'LEFT' ? ' (Đã rời)' : ''}`} selected={c.clubId === clubId} onPress={() => setSelectedId(c.clubId)} />)}</ScrollView>
      <ReportContent key={`${user?.id}-${clubId}`} club={club} />
    </>}
  </View>
}
function ReportContent({ club }: { club: ClubHistory }) {
  const { user } = useSession(), { colors } = useAppTheme()
  const [period, setPeriod] = useState<PeriodQuery | null>(null), [tab, setTab] = useState<'report' | 'history'>('report'), [page, setPage] = useState(0), [keyword, setKeyword] = useState(''), [status, setStatus] = useState<string>('ALL')
  const report = useQuery({ queryKey: ['member', 'report', user?.id, club.clubId, period], queryFn: () => reportRepository.report(club.clubId, period!), enabled: Boolean(period && tab === 'report') })
  const showPoints = club.status !== 'LEFT'
  const points = useQuery({ queryKey: ['member', 'report', 'contributions', user?.id, club.clubId, period], queryFn: () => contributionRepository.mine(club.clubId, period!), enabled: Boolean(period && tab === 'report' && showPoints) })
  const attendance = useQuery({ queryKey: ['member', 'report', 'attendance', user?.id, club.clubId, period], queryFn: () => reportRepository.attendanceInPeriod(club.clubId, period!), enabled: Boolean(period && tab === 'history') })
  const rows = (attendance.data?.content ?? []).filter((r) => matchesKeyword(r.activity.title, keyword) && (status === 'ALL' || r.status === status))
  const selectedQuery = tab === 'report' ? report : attendance
  return <View className="gap-4">
    <Text className="font-medium text-sm" style={{ color: colors.foreground }}>{club.clubName}{club.status === 'LEFT' ? ' (đã rời CLB, chỉ xem lịch sử cá nhân)' : ''}</Text>
    <PeriodPicker clubId={club.clubId} value={period} onChange={(value) => { setPage(0); setPeriod(value) }} />
    <SegmentedTabs options={[{ value: 'report', label: 'Báo cáo' }, { value: 'history', label: 'Lịch sử tham gia' }]} value={tab} onChange={setTab} />
    {!period ? <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Chọn kỳ hợp lệ để xem dữ liệu.</Text> : selectedQuery.isPending ? <LoadingBlock /> : selectedQuery.error ? <ErrorState error={selectedQuery.error} onRetry={() => { void selectedQuery.refetch() }} /> : tab === 'report' && report.data ? <>
      <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{report.data.range.label}: {formatDate(report.data.range.from)} – {formatDate(report.data.range.to)}</Text>
      <Text className="font-bold text-base" style={{ color: colors.foreground }}>Chuyên cần</Text><AttendanceStats tally={report.data.attendance} />
      <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>Tỷ lệ = (Có mặt + Đi muộn) / (tổng − Vắng có phép). Không có mẫu số thì hiển thị “—”.</Text>
      <Text className="font-bold text-base" style={{ color: colors.foreground }}>Công việc làm chính</Text>
      <StatGrid rows={[{ label: 'Xong đúng hạn', value: report.data.tasks.doneOnTime }, { label: 'Xong trễ hạn', value: report.data.tasks.doneLate }, { label: 'Còn mở', value: report.data.tasks.open }, { label: 'Đang quá hạn', value: report.data.tasks.overdue }]} />
      {showPoints && <>
      <Text className="font-bold text-base" style={{ color: colors.foreground }}>Điểm đóng góp trong kỳ</Text>
      {points.isPending ? <LoadingBlock /> : points.error instanceof ApiError && points.error.status === 404
        ? <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Chức năng điểm đóng góp chưa sẵn sàng trên máy chủ.</Text>
        : points.error ? <ErrorState error={points.error} onRetry={() => { void points.refetch() }} /> : <StatGrid rows={[{ label: 'Tổng điểm', value: points.data?.total ?? 0 }]} />}
      </>}
      <Text className="font-bold text-base" style={{ color: colors.foreground }}>Đóng quỹ trong kỳ</Text>
      {report.data.dues.length === 0 && <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Không có đợt đóng quỹ trong kỳ này.</Text>}
      {report.data.dues.map((d) => <Card key={d.campaignId} className="gap-2"><Text className="font-semibold text-sm" style={{ color: colors.foreground }}>{d.name}</Text><Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Đã nộp {formatMoney(d.paid)} / {formatMoney(d.amountDue)}, hạn {formatDate(d.dueOn)}</Text></Card>)}
    </> : attendance.data ? <>
      <AttendanceStats tally={attendance.data.tally} />
      <SearchInput value={keyword} onChangeText={(value) => { setKeyword(value); setPage(0) }} placeholder="Tìm trong lịch sử của kỳ…" />
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>{[{ key: 'ALL', label: 'Tất cả' }, ...Object.entries(attendanceLabels).map(([key, label]) => ({ key, label }))].map((s) => <FilterChip key={s.key} label={s.label} selected={s.key === status} onPress={() => { setStatus(s.key); setPage(0) }} />)}</ScrollView>
      {rows.length === 0 && <EmptyState icon={History} title="Không có điểm danh phù hợp" />}
      {rows.slice(page * 10, (page + 1) * 10).map((r) => <Card key={r.id} className="gap-2"><Text className="font-semibold text-sm" style={{ color: colors.foreground }}>{r.activity.title}</Text><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{r.activity.type === 'SESSION' ? 'Sinh hoạt' : 'Sự kiện'} ngày {formatDate(r.date)}, {r.method === 'QR' ? 'quét QR' : 'điểm danh thủ công'}</Text><View className="flex-row flex-wrap gap-2"><Badge label={attendanceLabels[r.status]} tone={r.status === 'ABSENT' ? 'danger' : r.status === 'PRESENT' ? 'success' : 'warning'} />{r.edited && <Badge label="Đã sửa sau khi chốt" tone="info" />}</View></Card>)}
      <LoadMoreFooter page={page} totalPages={Math.ceil(rows.length / 10)} totalElements={rows.length} loading={attendance.isFetching} onLoadMore={() => setPage((p) => p + 1)} onPrevPage={() => setPage((p) => Math.max(0, p - 1))} />
    </> : null}
  </View>
}
