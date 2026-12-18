import type { Tone } from '@/shared/theme/tokens'
import type { TaskPriority, TaskStatus } from '../model/taskTypes'
export const taskStatuses: Record<TaskStatus, { label: string; tone: Tone }> = {
  ASSIGNED: { label: 'Mới giao', tone: 'info' }, IN_PROGRESS: { label: 'Đang làm', tone: 'progress' },
  PENDING_REVIEW: { label: 'Chờ nghiệm thu', tone: 'warning' }, DONE: { label: 'Hoàn thành', tone: 'success' }, CANCELLED: { label: 'Đã hủy', tone: 'neutral' },
}
export const taskPriorities: Record<TaskPriority, { label: string; tone: Tone }> = {
  LOW: { label: 'Thấp', tone: 'neutral' }, MEDIUM: { label: 'Trung bình', tone: 'info' }, HIGH: { label: 'Cao', tone: 'warning' }, URGENT: { label: 'Khẩn cấp', tone: 'danger' },
}
