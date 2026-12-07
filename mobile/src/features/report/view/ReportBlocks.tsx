import { Text, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Card } from '@/shared/ui/Card'
import type { AttendanceTally } from '../model/reportTypes'
export function StatGrid({ rows }: { rows: Array<{ label: string; value: string | number }> }) {
  const { colors } = useAppTheme()
  return <View className="flex-row flex-wrap" style={{ gap: 10 }}>{rows.map((row) => <Card key={row.label} style={{ flexBasis: '47%', flexGrow: 1, minWidth: 140 }} className="gap-1"><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{row.label}</Text><Text className="font-bold text-lg" style={{ color: colors.foreground }}>{row.value}</Text></Card>)}</View>
}
export function AttendanceStats({ tally }: { tally: AttendanceTally }) {
  return <StatGrid rows={[{ label: 'Tỷ lệ chuyên cần', value: tally.rate === null ? '—' : `${Math.round(tally.rate * 100)}%` }, { label: 'Có mặt', value: tally.present }, { label: 'Đi muộn', value: tally.late }, { label: 'Vắng có phép', value: tally.excused }, { label: 'Vắng không phép', value: tally.absent }]} />
}
