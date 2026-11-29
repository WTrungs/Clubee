export type ClubStatus = 'ACTIVE' | 'SUSPENDED' | 'DISSOLVED'

export interface ClubDirectoryEntry {
  id: string
  name: string
  shortName: string
  field: string
  description: string
  logoUrl: string | null
  memberCount: number
  collectsStudentId: boolean
  /** Tư cách hiện có của người xem (nếu đã là thành viên hoặc đang chờ duyệt). */
  myMemberStatus: 'PENDING' | 'PROBATION' | 'ACTIVE' | 'ON_LEAVE' | 'LEFT' | null
}

export interface ClubDirectoryQuery {
  q?: string
  page?: number
  size?: number
}

export interface ClubDetail {
  id: string
  name: string
  shortName: string
  field: string
  description: string
  logoUrl: string | null
  status: ClubStatus
  memberCount: number
  collectsStudentId: boolean
  publicContact: string | null
  rules: string | null
  allowedActions: string[]
}
