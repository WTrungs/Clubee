import { useLocalSearchParams } from 'expo-router'
import { Award, FileBarChart2, HandCoins } from 'lucide-react-native'
import { Text, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Card } from '@/shared/ui/Card'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'

/**
 * MÀN HÌNH DÀNH CHO NGƯỜI 2 (Khoản đóng quỹ, Điểm đóng góp, Báo cáo cá nhân).
 * Các FR phụ trách: FR-FIN-13 (P2), FR-KPI-04 (P2), FR-RPT-02 (P1).
 */
export default function PersonalHubScreen() {
  const { section } = useLocalSearchParams<{ section?: string }>()
  const { colors } = useAppTheme()

  const activeTitle =
    section === 'dues'
      ? 'Khoản đóng quỹ của tôi (FR-FIN-13)'
      : section === 'contribution'
        ? 'Điểm đóng góp của tôi (FR-KPI-04)'
        : 'Báo cáo cá nhân theo kỳ (FR-RPT-02)'

  const Icon = section === 'dues' ? HandCoins : section === 'contribution' ? Award : FileBarChart2

  return (
    <ScreenContainer edges={['bottom', 'left', 'right']}>
      <View className="gap-4 pb-6">
        <Card className="gap-3">
          <View className="flex-row items-center gap-2.5">
            <View
              style={{
                width: 40,
                height: 40,
                borderRadius: 12,
                backgroundColor: colors.primarySoft,
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <Icon size={20} color={colors.onPrimarySoft} />
            </View>
            <View className="flex-1 min-w-0 gap-1">
              <Text className="font-bold text-base" style={{ color: colors.foreground }}>
                {activeTitle}
              </Text>
              <Badge label="Phân công cho Người 2" tone="warning" />
            </View>
          </View>
          <Text className="font-sans text-sm leading-5" style={{ color: colors.mutedForeground }}>
            Người 2 triển khai 3 màn hình cá nhân này trong các thư mục độc lập:
          </Text>
          <View className="gap-1.5">
            {[
              '• src/features/finance/ — FR-FIN-13: Đợt đóng quỹ, số đã nộp, còn thiếu, miễn giảm',
              '• src/features/contribution/ — FR-KPI-04: Tổng điểm trong kỳ & danh sách nguồn từng điểm',
              '• src/features/report/ — FR-RPT-02: Báo cáo cá nhân theo kỳ (chuyên cần, việc, quỹ, điểm)',
            ].map((line) => (
              <Text key={line} className="font-sans text-xs leading-5" style={{ color: colors.foreground }}>
                {line}
              </Text>
            ))}
          </View>
        </Card>
      </View>
    </ScreenContainer>
  )
}
