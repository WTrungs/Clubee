import { useQuery } from '@tanstack/react-query'
import { HandCoins } from 'lucide-react-native'
import { useState } from 'react'
import { Text, View } from 'react-native'
import { blockingError } from '@/api/apiError'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { formatDate } from '@/shared/format/formatDate'
import { formatMoney } from '@/shared/format/formatMoney'
import { matchesKeyword } from '@/shared/lib/searchText'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Card } from '@/shared/ui/Card'
import { FilterBar, FilterGroup, FilterSheet } from '@/shared/ui/FilterSheet'
import { LoadMoreFooter, SearchInput } from '@/shared/ui/ListControls'
import { EmptyState, ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { duesRepository } from '../model/duesRepository'

const statuses = { UNPAID: 'Chưa nộp', PARTIAL: 'Nộp một phần', PAID: 'Đã nộp', EXEMPT: 'Miễn đóng' }
const statusOptions = [{ value: 'ALL', label: 'Tất cả' }, ...Object.entries(statuses).map(([value, label]) => ({ value, label })), { value: 'OVERDUE', label: 'Quá hạn' }]
export function MyDuesPanel({ clubId }: { clubId: string }) {
  const { user } = useSession(), { colors } = useAppTheme()
  const [keyword, setKeyword] = useState(''), [status, setStatus] = useState('ALL'), [page, setPage] = useState(0), [filterOpen, setFilterOpen] = useState(false)
  const activeCount = status === 'ALL' ? 0 : 1
  const selectStatus = (value: string) => { setStatus(value); setPage(0) }
  const list = useQuery({ queryKey: ['member', 'dues', user?.id, clubId], queryFn: () => duesRepository.mine(clubId), enabled: Boolean(user && clubId) })
  const items = list.data ?? [], open = items.filter((d) => d.campaign.status === 'OPEN' && d.remaining > 0)
  const filtered = items.filter((d) => matchesKeyword(d.campaign.name, keyword) && (status === 'ALL' || (status === 'OVERDUE' ? d.overdue : d.status === status)))
  return <View className="gap-4">
    <FilterBar activeCount={activeCount} onOpen={() => setFilterOpen(true)}>
      <SearchInput value={keyword} onChangeText={(value) => { setKeyword(value); setPage(0) }} placeholder="Tìm đợt đóng quỹ…" />
    </FilterBar>
    {list.isPending ? <LoadingBlock /> : blockingError(list) ? <ErrorState error={list.error} onRetry={() => { void list.refetch() }} /> : <>
      <Card className="gap-2"><Text className="font-bold text-lg" style={{ color: colors.foreground }}>Còn thiếu {formatMoney(open.reduce((sum, d) => sum + d.remaining, 0))}</Text><Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>{open.length} đợt đang mở, {open.filter((d) => d.overdue).length} đợt quá hạn. Nộp cho Thủ quỹ để được xác nhận.</Text></Card>
      {filtered.length === 0 && <EmptyState icon={HandCoins} title="Không có khoản đóng phù hợp" />}
      {filtered.slice(page * 10, (page + 1) * 10).map((d) => <Card key={d.id} className="gap-3">
        <Text className="font-bold text-base" style={{ color: colors.foreground }}>{d.campaign.name}</Text>
        <View className="flex-row flex-wrap gap-2"><Badge label={statuses[d.status]} tone={d.status === 'PAID' ? 'success' : d.status === 'EXEMPT' ? 'neutral' : 'warning'} />{d.overdue && <Badge label="Quá hạn" tone="danger" />}<Badge label={d.campaign.status === 'OPEN' ? 'Đang mở' : 'Đã đóng'} /></View>
        <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Hạn nộp {formatDate(d.campaign.dueOn)}</Text>
        <Text className="font-medium text-sm leading-6" style={{ color: colors.foreground }}>Phải đóng: {formatMoney(d.amountDue)}{'\n'}Đã nộp: {formatMoney(d.paidAmount)}{'\n'}Còn thiếu: {formatMoney(d.remaining)}</Text>
        {d.exemption && <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{d.exemption.kind === 'EXEMPT' ? 'Miễn đóng' : `Giảm từ ${formatMoney(d.campaign.amount)}`}. Lý do: {d.exemption.reason}</Text>}
        {d.payments.map((p) => <Text key={p.id} className="font-sans text-xs" style={{ color: colors.mutedForeground }}>Nộp {formatMoney(p.amount)} ngày {formatDate(p.paidOn)}, {p.confirmedBy.fullName} xác nhận</Text>)}
      </Card>)}
      <LoadMoreFooter page={page} totalPages={Math.ceil(filtered.length / 10)} totalElements={filtered.length} onLoadMore={() => setPage((p) => p + 1)} onPrevPage={() => setPage((p) => Math.max(0, p - 1))} />
    </>}
    <FilterSheet open={filterOpen} onClose={() => setFilterOpen(false)} activeCount={activeCount} onClear={() => selectStatus('ALL')}>
      <FilterGroup title="Tình trạng nộp" options={statusOptions} selected={[status]} onSelect={selectStatus} />
    </FilterSheet>
  </View>
}
