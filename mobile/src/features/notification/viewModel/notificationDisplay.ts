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

export const notificationCategoryDisplay: Record<NotificationCategory, { label: string; tone: Tone }> = {
  ANNOUNCEMENT: { label: 'Thông báo CLB', tone: 'info' },
  TASK: { label: 'Công việc', tone: 'progress' },
  EVENT: { label: 'Sự kiện', tone: 'info' },
  SESSION: { label: 'Sinh hoạt', tone: 'success' },
  FINANCE: { label: 'Tài chính', tone: 'warning' },
  POSITION: { label: 'Chức vụ', tone: 'progress' },
  TERM: { label: 'Nhiệm kỳ', tone: 'warning' },
  MEMBERSHIP: { label: 'Tư cách thành viên', tone: 'neutral' },
  RECRUITMENT: { label: 'Tuyển thành viên', tone: 'success' },
  ASSET: { label: 'Tài sản', tone: 'neutral' },
}
