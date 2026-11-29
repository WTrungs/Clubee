import { CalendarDays } from 'lucide-react-native'
import { Text, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Card } from '@/shared/ui/Card'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'

/**
 * MÀN HÌNH DÀNH CHO NGƯỜI 2 (Lịch hoạt động, Sinh hoạt & Sự kiện).
 * Các FR phụ trách: FR-ATT-09, FR-ATT-03, FR-ATT-04, FR-ATT-10, FR-EVT-11, FR-EVT-13.
 * Tạo code trong `src/features/schedule/` và `src/features/event/`, rồi gắn vào màn hình này.
 */
export default function ScheduleTabScreen() {
  const { colors } = useAppTheme()
  return (
    <ScreenContainer header={<ClubBannerHeader title="Lịch hoạt động" />}>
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
              <CalendarDays size={20} color={colors.onPrimarySoft} />
            </View>
            <View className="flex-1 min-w-0">
              <Text className="font-bold text-base" style={{ color: colors.foreground }}>
                Khu vực Lịch · Sinh hoạt · Sự kiện
              </Text>
              <Badge label="Phân công cho Người 2" tone="info" />
            </View>
          </View>
          <Text className="font-sans text-sm leading-5" style={{ color: colors.mutedForeground }}>
            Khung navigation, ClubHeader, Theme Light/Dark và Shared UI Kit đã sẵn sàng. Người 2 triển khai các chức năng sau tại{' '}
            <Text className="font-semibold">src/features/schedule/</Text> và <Text className="font-semibold">src/features/event/</Text>:
          </Text>
          <View className="gap-1.5">
            {[
              '• FR-EVT-11 (P0): Đăng ký tham dự sự kiện (nhận chỗ / danh sách chờ)',
              '• FR-ATT-09 (P1): Lịch hoạt động dạng danh sách và lịch tháng',
              '• FR-ATT-03 (P1): Đăng ký / hủy buổi sinh hoạt giới hạn chỗ',
              '• FR-ATT-04 (P1): Gửi đơn xin phép vắng trước giờ bắt đầu',
              '• FR-EVT-13 (P1): Hủy đăng ký sự kiện (trước 24h) & xác nhận khi dời lịch',
              '• FR-ATT-10 (P1): Lịch sử tham gia & tỷ lệ chuyên cần của tôi',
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
