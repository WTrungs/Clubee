import { CheckSquare } from 'lucide-react-native'
import { Text, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Card } from '@/shared/ui/Card'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'

/**
 * MÀN HÌNH DÀNH CHO NGƯỜI 2 (Công việc của tôi, Nộp kết quả, Bình luận).
 * Các FR phụ trách: FR-TASK-02 (P0), FR-TASK-03 (P0), FR-RPT-01 (P0), FR-TASK-07 (P2).
 * Tạo code trong `src/features/task/` (dùng sẵn FilePickerButton kiểm tra ≤ 15 MB ở src/shared/ui/FilePickerButton.tsx).
 */
export default function TasksTabScreen() {
  const { colors } = useAppTheme()
  return (
    <ScreenContainer header={<ClubBannerHeader title="Công việc của tôi" />}>
      <View className="gap-4 pb-4">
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
              <CheckSquare size={20} color={colors.onPrimarySoft} />
            </View>
            <View className="flex-1 min-w-0">
              <Text className="font-bold text-base" style={{ color: colors.foreground }}>
                Khu vực Công việc của tôi
              </Text>
              <Badge label="Phân công cho Người 2" tone="progress" />
            </View>
          </View>
          <Text className="font-sans text-sm leading-5" style={{ color: colors.mutedForeground }}>
            Bộ lọc <Text className="font-semibold">SearchInput / FilterChip / LoadMoreFooter</Text> và bộ chọn tệp{' '}
            <Text className="font-semibold">FilePickerButton (≤ 15 MB)</Text> đã xây sẵn trong <Text className="font-semibold">src/shared/ui/</Text>. Người 2 làm tại <Text className="font-semibold">src/features/task/</Text>:
          </Text>
          <View className="gap-1.5">
            {[
              '• FR-TASK-02 (P0): Tổng hợp công việc mọi CLB/ban/sự kiện + lọc trạng thái, hạn, ưu tiên',
              '• FR-TASK-03 (P0): Chuyển Đang làm & nộp kết quả kèm tệp đính kèm (người phối hợp chỉ xem)',
              '• FR-RPT-01 (P0): Tìm kiếm không dấu, lọc, phân trang tải thêm',
              '• FR-TASK-07 (P2): Bình luận công việc kèm tệp & ẩn bình luận',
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
