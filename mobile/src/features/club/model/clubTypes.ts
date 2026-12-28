import type { MemberStatus } from '@/features/account/model/accountTypes'

export type ClubStatus = 'ACTIVE' | 'SUSPENDED' | 'DISSOLVED'

/** Tư cách gần nhất của người đang xem ở CLB; lý do chỉ có khi yêu cầu bị từ chối. */
export interface MyClubMembership {
  status: MemberStatus
  exitKind: 'REJECTED' | 'REMOVED' | 'RESIGNED' | null
  rejectionReason: string | null
}

export type JoinAction = 'REQUEST_TO_JOIN'

export interface ClubPublicInfo {
  id: string
  name: string
  shortName: string
  field: string
  description: string
  logoUrl: string | null
  coverUrl: string | null
  contactEmail: string | null
  contactPhone: string | null
  contactUrl: string | null
  collectsStudentId: boolean
}

export interface ClubDirectoryEntry extends ClubPublicInfo {
  myMembership: MyClubMembership | null
  allowedActions: JoinAction[]
}

export interface ClubDirectoryQuery {
  q?: string
  page?: number
  size?: number
}
