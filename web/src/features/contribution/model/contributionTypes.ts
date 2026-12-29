import type { PersonRef } from '@/api/commonTypes'
import type { AttendanceStatus } from '@/features/attendance/model/attendanceTypes'
import type { ReportPeriodQuery, ReportRange } from '@/features/report/model/reportPeriodTypes'

/** Vai trò BTC tính điểm khi sự kiện Đã đóng; mỗi người chỉ tính vai trò cao nhất. */
export type ContributionEventRole = 'EVENT_LEAD' | 'SUBCOMMITTEE_LEAD' | 'MEMBER' | 'COLLABORATOR'

/** FR-KPI-01: mức điểm theo nguồn; mặc định 0 (không tính). */
export interface ContributionRules {
  attendance: Record<AttendanceStatus, number>
  taskDone: number
  /** Trừ thêm khi việc được nghiệm thu sau hạn. */
  taskLatePenalty: number
  eventRoles: Record<ContributionEventRole, number>
}

export interface ContributionRuleSet {
  id: string
  /** Hiệu lực từ lúc lưu; không tính lại điểm đã ghi. */
  effectiveFrom: string
  createdBy: PersonRef
  rules: ContributionRules
}

export type ContributionRulesAction = 'EDIT'

export interface ContributionRulesView {
  /** Quy tắc đang áp dụng; CLB chưa lưu lần nào thì mọi mức là 0 và `current` null. */
  rules: ContributionRules
  current: ContributionRuleSet | null
  /** Các bộ quy tắc trước đây, mới nhất trước. */
  history: ContributionRuleSet[]
  allowedActions: ContributionRulesAction[]
  version: number
}

export interface UpdateContributionRulesRequest {
  rules: ContributionRules
  version: number
}

/** FR-KPI-02, 03: nguồn của một bản ghi điểm. */
export type ContributionSource = 'ATTENDANCE' | 'ATTENDANCE_EDIT' | 'TASK' | 'EVENT_ROLE' | 'MANUAL'

/** Đối tượng gốc của bản ghi, để mở trang liên quan. */
export interface ContributionRef {
  type: 'SESSION' | 'EVENT' | 'TASK'
  id: string
}

export interface ContributionRecord {
  id: string
  person: PersonRef
  source: ContributionSource
  ref: ContributionRef | null
  /** Tên buổi, sự kiện, việc chụp lúc ghi (BR-DATA-02). */
  refLabel: string
  detail: string
  points: number
  at: string
  adjustedBy: PersonRef | null
  reason: string | null
}

export interface ContributionSourceTotal {
  source: ContributionSource
  points: number
  count: number
}

/** FR-KPI-04: điểm của một người trong kỳ. */
export interface ContributionSummary {
  person: PersonRef
  range: ReportRange
  total: number
  bySource: ContributionSourceTotal[]
  records: ContributionRecord[]
}

/** Tổng điểm theo người cho ban chủ nhiệm. */
export interface ContributionMemberRow {
  person: PersonRef
  departmentName: string | null
  total: number
  bySource: ContributionSourceTotal[]
}

export interface ContributionAdjustmentRequest {
  userId: string
  points: number
  reason: string
}

export interface ContributionMemberOption {
  id: string
  fullName: string
  departmentName: string | null
}

/** FR-KPI-05: một dòng bảng xếp hạng; đồng điểm thì đồng hạng. */
export interface LeaderboardRow {
  rank: number
  person: PersonRef
  departmentName: string | null
  total: number
  isMe: boolean
}

export interface Leaderboard {
  range: ReportRange
  rows: LeaderboardRow[]
  /** Dòng của người xem nếu có tư cách ở CLB. */
  me: LeaderboardRow | null
}

export type ContributionQuery = ReportPeriodQuery & { q?: string; page?: number }
