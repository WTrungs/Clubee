import type { PersonRef } from '@/api/commonTypes'
import type { MemberStatus } from '@/features/account/model/accountTypes'
import type { ClubPublicInfo, JoinAction, MyClubMembership } from '@/features/club/model/clubTypes'

export interface DepartmentRef {
  id: string
  name: string
}

export type LeaveRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN' | 'CLOSED'

export interface LeaveRequest {
  id: string
  membershipId: string
  member: PersonRef
  department: DepartmentRef | null
  reason: string
  status: LeaveRequestStatus
  createdAt: string
  decidedBy: PersonRef | null
  decidedAt: string | null
  decisionNote: string | null
  blockers: string[]
  version: number
}

/** Khoản còn tồn khiến chưa tự xin rời được (BR-MEM-03). */
export interface ResignBlocker {
  kind: 'POSITION' | 'TASK' | 'TASK_REVIEW' | 'APPOINTMENT' | 'ADVANCE' | 'ASSET_LOAN'
  refId: string
  clubId: string
  title: string
}

export type MyMembershipAction = 'REQUEST_LEAVE' | 'WITHDRAW_LEAVE_REQUEST' | 'RETURN' | 'RESIGN'

/** Tư cách của chính người đang xem ở CLB (FR-MEM-07). */
export interface MyMembership {
  membershipId: string
  status: MemberStatus
  department: DepartmentRef | null
  joinedOn: string | null
  leaveRequest: LeaveRequest | null
  leaveBlockers: string[]
  resignBlockers: ResignBlocker[]
  allowedActions: MyMembershipAction[]
  version: number
}

export interface MyMembershipTransitionRequest {
  action: 'RETURN' | 'RESIGN'
  reason?: string
  version: number
}

export interface CreateJoinRequest {
  introduction: string
  invitationToken?: string
}

export interface JoinRequestReceipt {
  membershipId: string
  status: MemberStatus
  requestedAt: string
}

export interface InvitationPreview {
  token: string
  kind: 'LINK' | 'EMAIL'
  status: 'ACTIVE' | 'EXPIRED' | 'REVOKED' | 'USED'
  club: ClubPublicInfo
  invitedBy: PersonRef
  expiresAt: string
  myMembership: MyClubMembership | null
  allowedActions: JoinAction[]
}
