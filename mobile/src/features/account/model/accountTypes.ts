import type { ClubStatus } from '@/features/club/model/clubTypes'
import type { StudentInfo } from './schoolTypes'

/** ST-MEM: Chờ duyệt, Thử việc, Chính thức, Tạm nghỉ, Đã rời. */
export type MemberStatus = 'PENDING' | 'PROBATION' | 'ACTIVE' | 'ON_LEAVE' | 'LEFT'

export interface ClubMembershipSummary {
  clubId: string
  clubName: string
  shortName: string
  logoUrl: string | null
  coverUrl: string | null
  field: string
  memberStatus: MemberStatus
  departmentName: string | null
  positionTitles: string[]
  memberCount: number
  clubStatus: ClubStatus
}

/** Sự kiện người dùng đang làm BTC ở CLB mà họ không là thành viên (FR-ACC-06). */
export interface StaffEventSummary {
  eventId: string
  eventName: string
  clubId: string
  clubName: string
  roleTitle: string
}

export type AccountType = 'USER' | 'ADMIN'

export interface CurrentUser {
  id: string
  fullName: string
  email: string
  avatarUrl: string | null
  accountType: AccountType
  /** Null khi là quản trị viên hoặc tài khoản cũ chưa bổ sung MSSV. */
  studentInfo: StudentInfo | null
  memberships: ClubMembershipSummary[]
  staffEvents: StaffEventSummary[]
}

export interface LoginRequest {
  email: string
  password: string
}

export interface RegisterRequest {
  fullName: string
  email: string
  password: string
  studentId: string
  facultyId: string
  className: string
}

export interface RegisterResponse {
  email: string
}

/** Hồ sơ cá nhân dùng chung cho mọi CLB (FR-ACC-05). */
export interface Profile {
  fullName: string
  email: string
  pendingEmail: string | null
  phone: string | null
  birthDate: string | null
  avatarUrl: string | null
  accountType: AccountType
  studentInfo: StudentInfo | null
  version: number
}

export interface UpdateProfileRequest {
  fullName: string
  phone: string | null
  birthDate: string | null
  /** Ba trường sinh viên bắt buộc với tài khoản người dùng, quản trị viên không gửi. */
  studentId?: string
  facultyId?: string
  className?: string
  version: number
}

export interface EmailChangeRequest {
  newEmail: string
  currentPassword: string
}

export interface EmailChangeReceipt {
  pendingEmail: string
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}

export type PasswordResetLinkStatus = 'VALID' | 'EXPIRED' | 'USED'

export interface PasswordResetLink {
  status: PasswordResetLinkStatus
  emailHint: string
  expiresAt: string
}

export interface CompletePasswordResetRequest {
  newPassword: string
}
