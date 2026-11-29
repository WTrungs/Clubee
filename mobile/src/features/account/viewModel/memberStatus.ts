import type { MemberStatus } from '@/features/account/model/accountTypes'
import type { Tone } from '@/shared/theme/tokens'

export const memberStatusDisplay: Record<MemberStatus, { label: string; tone: Tone }> = {
  PENDING: { label: 'Chờ duyệt', tone: 'warning' },
  PROBATION: { label: 'Thử việc', tone: 'info' },
  ACTIVE: { label: 'Chính thức', tone: 'success' },
  ON_LEAVE: { label: 'Tạm nghỉ', tone: 'neutral' },
  LEFT: { label: 'Đã rời', tone: 'danger' },
}
