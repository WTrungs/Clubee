import type { AttendanceStatus } from '@/features/attendance/model/attendanceTypes'
import type { ContributionEventRole, ContributionRecord, ContributionRules, ContributionSource } from '../model/contributionTypes'

export const SOURCE_LABELS: Record<ContributionSource, string> = {
  ATTENDANCE: 'Điểm danh',
  ATTENDANCE_EDIT: 'Sửa điểm danh',
  TASK: 'Công việc',
  EVENT_ROLE: 'Vai trò BTC',
  MANUAL: 'Điều chỉnh thủ công',
}

/** Các ô của form quy tắc, theo nhóm; `path` là tên ô trong form và tên trường lỗi của máy chủ. */
export const RULE_FIELDS: Array<{ group: string; fields: Array<{ path: RuleFieldPath; label: string }> }> = [
  {
    group: 'Điểm danh (khi chốt)',
    fields: [
      { path: 'attendance.PRESENT', label: 'Có mặt' },
      { path: 'attendance.LATE', label: 'Đi muộn' },
      { path: 'attendance.EXCUSED', label: 'Vắng có phép' },
      { path: 'attendance.ABSENT', label: 'Vắng không phép' },
    ],
  },
  {
    group: 'Công việc (người làm chính, khi Hoàn thành)',
    fields: [
      { path: 'taskDone', label: 'Hoàn thành' },
      { path: 'taskLatePenalty', label: 'Trừ thêm khi trễ hạn' },
    ],
  },
  {
    group: 'Vai trò BTC (khi sự kiện Đã đóng)',
    fields: [
      { path: 'eventRoles.EVENT_LEAD', label: 'Trưởng BTC' },
      { path: 'eventRoles.SUBCOMMITTEE_LEAD', label: 'Trưởng tiểu ban' },
      { path: 'eventRoles.MEMBER', label: 'Nhân sự BTC' },
      { path: 'eventRoles.COLLABORATOR', label: 'Cộng tác viên' },
    ],
  },
]

export type RuleFieldPath = `attendance.${AttendanceStatus}` | 'taskDone' | 'taskLatePenalty' | `eventRoles.${ContributionEventRole}`

export const ALL_RULE_PATHS: RuleFieldPath[] = RULE_FIELDS.flatMap((group) => group.fields.map((field) => field.path))

/** Đọc một mức điểm theo đường dẫn ô. */
export function ruleValue(rules: ContributionRules, path: RuleFieldPath): number {
  const [head, key] = path.split('.') as [keyof ContributionRules, string | undefined]
  const value = rules[head]
  return typeof value === 'number' ? value : (value as Record<string, number>)[key ?? ''] ?? 0
}

/** Dựng quy tắc từ các giá trị ô đã đọc thành số. */
export function rulesFromValues(values: Record<RuleFieldPath, number>): ContributionRules {
  return {
    attendance: { PRESENT: values['attendance.PRESENT'], LATE: values['attendance.LATE'], EXCUSED: values['attendance.EXCUSED'], ABSENT: values['attendance.ABSENT'] },
    taskDone: values.taskDone,
    taskLatePenalty: values.taskLatePenalty,
    eventRoles: {
      EVENT_LEAD: values['eventRoles.EVENT_LEAD'],
      SUBCOMMITTEE_LEAD: values['eventRoles.SUBCOMMITTEE_LEAD'],
      MEMBER: values['eventRoles.MEMBER'],
      COLLABORATOR: values['eventRoles.COLLABORATOR'],
    },
  }
}

/** Trang gốc của bản ghi điểm; trang đích tự kiểm quyền. */
export function recordLink(record: Pick<ContributionRecord, 'ref'>, clubId: string): string | null {
  if (!record.ref) return null
  const club = encodeURIComponent(clubId)
  const id = encodeURIComponent(record.ref.id)
  if (record.ref.type === 'SESSION') return `/clubs/${club}/sessions/${id}`
  if (record.ref.type === 'EVENT') return `/clubs/${club}/events/${id}`
  return `/me/tasks?task=${id}&taskClub=${club}`
}
