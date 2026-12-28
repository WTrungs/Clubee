import type { Page } from '@/api/pagination'
import type { MemberStatus } from '@/features/account/model/accountTypes'
import type { ContributionSummary } from '@/features/contribution/model/contributionRepository'
export type PeriodKind = 'MONTH' | 'SEMESTER' | 'TERM' | 'CUSTOM'
export interface PeriodQuery { period: PeriodKind; key?: string; from?: string; to?: string }
export interface PeriodOption { kind: Exclude<PeriodKind, 'CUSTOM'>; key: string; label: string; from: string; to: string }
export interface ReportPeriods { months: PeriodOption[]; semesters: PeriodOption[]; terms: PeriodOption[] }
export interface AttendanceTally { present: number; late: number; excused: number; absent: number; total: number; rate: number | null }
export interface ClubHistory { clubId: string; clubName: string; status: MemberStatus; departmentName: string | null; joinedOn: string | null; leftOn: string | null }
export interface AttendanceRow { id: string; activity: { type: 'SESSION' | 'EVENT'; id: string; title: string }; date: string; status: 'PRESENT' | 'LATE' | 'EXCUSED' | 'ABSENT'; method: 'QR' | 'MANUAL'; edited: boolean }
export interface AttendancePage extends Page<AttendanceRow> { range: { label: string; from: string; to: string }; tally: AttendanceTally }
export interface MyReport {
  club: { id: string; name: string }; range: { label: string; from: string; to: string }; attendance: AttendanceTally
  tasks: { doneOnTime: number; doneLate: number; open: number; overdue: number }
  dues: Array<{ campaignId: string; name: string; dueOn: string; amountDue: number; paid: number; status: 'UNPAID' | 'PARTIAL' | 'PAID' | 'EXEMPT' }>
  contribution: Pick<ContributionSummary, 'total' | 'bySource'>
}
