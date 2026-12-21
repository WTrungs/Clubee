import type { PersonRef } from '@/api/commonTypes'
import type { ClubStatus } from '@/features/club/model/clubTypes'
import type { AccountType, MemberStatus } from './accountTypes'
import type { StudentInfo } from './schoolTypes'

/** ST-ACC: Chờ xác thực, Hoạt động, Bị khóa. */
export type AccountStatus = 'PENDING_VERIFICATION' | 'ACTIVE' | 'LOCKED'

export type AdminAccountAction = 'LOCK' | 'UNLOCK' | 'SEND_PASSWORD_RESET'

/** FR-ACC-09: một dòng trong danh sách mọi tài khoản. */
export interface AdminAccount {
  id: string
  fullName: string
  email: string
  status: AccountStatus
  accountType: AccountType
  createdAt: string
  lastLoginAt: string | null
  clubCount: number
  lockReason: string | null
  lockedAt: string | null
  allowedActions: AdminAccountAction[]
  version: number
}

export interface AdminAccountQuery {
  q?: string
  status?: AccountStatus | ''
  type?: AccountType | ''
  page?: number
  size?: number
}

export interface AdminAccountMembership {
  clubId: string
  clubName: string
  status: MemberStatus
  joinedOn: string | null
  leftOn: string | null
}

export interface AdminLockEvent {
  action: 'LOCK' | 'UNLOCK'
  at: string
  by: PersonRef | null
  reason: string | null
}

export interface AdminAccountDetail extends AdminAccount {
  pendingEmail: string | null
  phone: string | null
  birthDate: string | null
  avatarUrl: string | null
  studentInfo: StudentInfo | null
  memberships: AdminAccountMembership[]
  lockHistory: AdminLockEvent[]
}

export interface AdminClub {
  id: string
  name: string
  shortName: string
  field: string
  status: ClubStatus
  logoUrl: string | null
  foundedOn: string
  memberCount: number
}

export interface AdminClubQuery {
  q?: string
  status?: ClubStatus | ''
  page?: number
  size?: number
}

export interface AccountTransitionRequest {
  action: 'LOCK' | 'UNLOCK'
  reason: string
  version: number
}

/** Số liệu vận hành ở trang đầu của Admin (FR-ACC-09). */
export interface AdminMetrics {
  clubCount: number
  accounts: Record<AccountStatus, number>
  activeLast30Days: number
  systemErrorsLast24h: number | null
  errorObservationStartedAt?: string | null
  generatedAt: string
}
