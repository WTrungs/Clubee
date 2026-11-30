import { useQueryClient } from '@tanstack/react-query'
import { useLocalSearchParams } from 'expo-router'
import { UsersRound } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { View } from 'react-native'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { MyContributionsPanel } from '@/features/contribution/view/MyContributionsPanel'
import { MyDuesPanel } from '@/features/finance/view/MyDuesPanel'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { SegmentedTabs } from '@/shared/ui/ListControls'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState } from '@/shared/ui/StateViews'
import { MyReportPanel } from './MyReportPanel'
type Section = 'dues' | 'contribution' | 'report'
const validSection = (value?: string): Section => value === 'dues' || value === 'contribution' ? value : 'report'
export function PersonalHubScreen() {
  const { section } = useLocalSearchParams<{ section?: string }>(), { user, activeClubId, activeClub } = useSession(), cache = useQueryClient()
  const [current, setCurrent] = useState<Section>(validSection(section)), [refreshing, setRefreshing] = useState(false)
  useEffect(() => { setCurrent(validSection(section)) }, [section])
  return <ScreenContainer keyboard edges={['bottom', 'left', 'right']} header={<ClubBannerHeader title="Đóng quỹ · Điểm · Báo cáo" />} refreshing={refreshing} onRefresh={() => { setRefreshing(true); void cache.invalidateQueries({ queryKey: ['member'] }).finally(() => setRefreshing(false)) }}>
    <View className="gap-4 pb-4">
      <SegmentedTabs options={[{ value: 'dues', label: 'Đóng quỹ' }, { value: 'contribution', label: 'Điểm' }, { value: 'report', label: 'Báo cáo' }]} value={current} onChange={setCurrent} />
      {current === 'report' ? <MyReportPanel key={`${user?.id}-${activeClubId}`} /> : !activeClub || !activeClubId || !['ACTIVE', 'PROBATION', 'ON_LEAVE'].includes(activeClub.memberStatus) ? <EmptyState icon={UsersRound} title="Chọn CLB bạn là thành viên" description="CTV của sự kiện không có khoản đóng quỹ hoặc điểm thành viên của CLB chủ trì." /> : current === 'dues' ? <MyDuesPanel key={`${user?.id}-${activeClubId}`} clubId={activeClubId} /> : <MyContributionsPanel key={`${user?.id}-${activeClubId}`} clubId={activeClubId} />}
    </View>
  </ScreenContainer>
}
