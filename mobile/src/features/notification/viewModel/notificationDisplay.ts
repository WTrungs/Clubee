import type { NotificationCategory } from '../model/notificationTypes'
import type { Tone } from '@/shared/theme/tokens'

export const NOTIFICATION_CATEGORIES: NotificationCategory[] = [
  'ANNOUNCEMENT',
  'TASK',
  'EVENT',
  'SESSION',
  'FINANCE',
  'POSITION',
  'TERM',
  'MEMBERSHIP',
  'RECRUITMENT',
  'ASSET',
]

export const notificationCategoryDisplay: Record<NotificationCategory, { label: string; tone: Tone; description: string }> = {
  ANNOUNCEMENT: { label: 'Thông báo CLB', tone: 'info', description: 'Thông báo thủ công từ ban chủ nhiệm, trưởng ban, BTC.' },
  TASK: { label: 'Công việc', tone: 'progress', description: 'Giao việc mới, nhắc hạn, quá hạn, kết quả nghiệm thu.' },
  EVENT: { label: 'Sự kiện', tone: 'info', description: 'Đăng ký sự kiện, đôn danh sách chờ, dời lịch hoặc hủy.' },
  SESSION: { label: 'Sinh hoạt', tone: 'success', description: 'Lịch sinh hoạt mới, điểm danh và đơn xin phép vắng.' },
  FINANCE: { label: 'Tài chính', tone: 'warning', description: 'Đợt đóng quỹ, nhắc nộp quỹ và khoản chi liên quan.' },
  POSITION: { label: 'Chức vụ', tone: 'progress', description: 'Gán, thu hồi chức vụ hoặc thay đổi quyền hạn.' },
  TERM: { label: 'Nhiệm kỳ', tone: 'warning', description: 'Chuyển nhiệm kỳ và bàn giao.' },
  MEMBERSHIP: { label: 'Tư cách thành viên', tone: 'neutral', description: 'Duyệt gia nhập, tạm nghỉ, điểm đóng góp.' },
  RECRUITMENT: { label: 'Tuyển thành viên', tone: 'success', description: 'Ca phỏng vấn và kết quả trúng tuyển.' },
  ASSET: { label: 'Tài sản', tone: 'neutral', description: 'Duyệt mượn, nhận trả và nhắc quá hạn tài sản.' },
}
