import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { ScrollView, View } from 'react-native'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { parseVnDate, toVnDateKey } from '@/shared/format/formatDate'
import { Button } from '@/shared/ui/Button'
import { FormAlert, FormField, Input } from '@/shared/ui/Input'
import { FilterChip } from '@/shared/ui/ListControls'
import { ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { reportRepository } from '../model/reportRepository'
import type { PeriodKind, PeriodQuery } from '../model/reportTypes'

const kinds: Array<{ value: PeriodKind; label: string }> = [{ value: 'MONTH', label: 'Tháng' }, { value: 'SEMESTER', label: 'Học kỳ' }, { value: 'TERM', label: 'Nhiệm kỳ' }, { value: 'CUSTOM', label: 'Khoảng ngày' }]
/** Dùng chung cho báo cáo, lịch sử tham gia và điểm đóng góp; chỉ phát kỳ hợp lệ. */
export function PeriodPicker({ clubId, value, onChange }: { clubId: string; value: PeriodQuery | null; onChange: (value: PeriodQuery | null) => void }) {
  const { user } = useSession()
  const periods = useQuery({ queryKey: ['member', 'report', 'periods', user?.id, clubId], queryFn: () => reportRepository.periods(clubId), enabled: Boolean(clubId && user) })
  const [kind, setKind] = useState<PeriodKind>('MONTH'), [fromText, setFromText] = useState(''), [toText, setToText] = useState(''), [error, setError] = useState<string | null>(null)
  useEffect(() => {
    if (value || !periods.data || kind === 'CUSTOM') return
    const options = kind === 'MONTH' ? periods.data.months : kind === 'SEMESTER' ? periods.data.semesters : periods.data.terms
    const selected = options.find((p) => p.key === toVnDateKey(new Date()).slice(0, 7)) ?? options[0]
    if (selected) onChange({ period: selected.kind, key: selected.key })
  }, [periods.data, kind, value, onChange])
  const options = kind === 'MONTH' ? periods.data?.months : kind === 'SEMESTER' ? periods.data?.semesters : kind === 'TERM' ? periods.data?.terms : []
  return <View className="gap-3">
    <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>{kinds.map((k) => <FilterChip key={k.value} label={k.label} selected={kind === k.value} onPress={() => { setKind(k.value); setError(null); onChange(null) }} />)}</ScrollView>
    {periods.isPending ? <LoadingBlock label="Đang tải các kỳ…" /> : periods.error ? <ErrorState error={periods.error} onRetry={() => { void periods.refetch() }} /> : kind !== 'CUSTOM' ? <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>{options?.map((p) => <FilterChip key={p.key} label={p.label} selected={value?.key === p.key && value.period === p.kind} onPress={() => onChange({ period: p.kind, key: p.key })} />)}</ScrollView> : <>
      <FormField label="Từ ngày (dd/mm/yyyy)"><Input value={fromText} onChangeText={setFromText} placeholder="01/11/2026" keyboardType="numbers-and-punctuation" maxLength={10} /></FormField>
      <FormField label="Đến ngày (dd/mm/yyyy)"><Input value={toText} onChangeText={setToText} placeholder="30/11/2026" keyboardType="numbers-and-punctuation" maxLength={10} /></FormField>
      <FormAlert message={error} />
      <Button variant="outline" onPress={() => {
        const from = parseVnDate(fromText), to = parseVnDate(toText)
        if (!from || !to || from > to || Date.parse(to) - Date.parse(from) > 5 * 366 * 86400000) { setError('Nhập ngày hợp lệ, từ ngày không sau đến ngày, tối đa 5 năm.'); onChange(null); return }
        setError(null); onChange({ period: 'CUSTOM', from, to })
      }}>Xem khoảng ngày</Button>
    </>}
  </View>
}
