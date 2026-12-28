import type { MemberStatus } from '@/features/account/model/accountTypes'
import type { MyClubMembership } from '@/features/club/model/clubTypes'
import type { InvitationPreview } from '../model/memberTypes'

/** Tư cách còn hiệu lực ở CLB, kể cả đang chờ duyệt. Người đã rời hoặc bị từ chối thì không tính. */
export function currentStatus(membership: MyClubMembership | null): Exclude<MemberStatus, 'LEFT'> | null {
  return membership === null || membership.status === 'LEFT' ? null : membership.status
}

export function rejectionNote(membership: MyClubMembership | null): string | null {
  if (membership?.exitKind !== 'REJECTED') return null
  return membership.rejectionReason ? `Yêu cầu trước bị từ chối: ${membership.rejectionReason}` : 'Yêu cầu trước đã bị từ chối.'
}

type InvitationState = 'JOIN' | 'PENDING' | 'MEMBER' | 'EXPIRED' | 'REVOKED' | 'USED'

/** Mở lời mời ra thì gửi được yêu cầu, hay vướng lý do gì. */
export function invitationState(preview: Pick<InvitationPreview, 'status' | 'myMembership' | 'allowedActions'>): InvitationState {
  const status = currentStatus(preview.myMembership)
  if (status !== null) return status === 'PENDING' ? 'PENDING' : 'MEMBER'
  if (preview.allowedActions.includes('REQUEST_TO_JOIN')) return 'JOIN'
  return preview.status === 'REVOKED' || preview.status === 'USED' ? preview.status : 'EXPIRED'
}

export const invitationMessage: Record<Exclude<InvitationState, 'JOIN'>, { title: string; description: string }> = {
  PENDING: { title: 'Yêu cầu của bạn đang chờ duyệt', description: 'Ban chủ nhiệm sẽ xem lời giới thiệu và báo kết quả cho bạn.' },
  MEMBER: { title: 'Bạn đã là thành viên CLB này', description: 'Không cần gửi yêu cầu nữa.' },
  EXPIRED: { title: 'Lời mời đã hết hạn', description: 'Xin người mời gửi liên kết mới, hoặc tìm CLB ở danh sách bên dưới để gửi yêu cầu.' },
  REVOKED: { title: 'Lời mời đã bị thu hồi', description: 'Bạn vẫn có thể tìm CLB ở danh sách bên dưới để gửi yêu cầu.' },
  USED: { title: 'Lời mời đã được dùng', description: 'Lời mời qua email chỉ dùng được một lần.' },
}
