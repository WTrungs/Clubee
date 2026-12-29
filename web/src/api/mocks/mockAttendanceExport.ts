import type { AttendanceExportFilter, AttendanceStatus } from '@/features/attendance/model/attendanceTypes'
import { formatDate, formatDateTime, formatTimeRange } from '@/shared/format/formatDate'
import { db } from './db'
import { can } from './mockAccess'
import { sheetEntries, sheetStateOf, type AttendanceActivity } from './mockAttendance'
import type { ExportCell, ExportDocument } from './mockExport'
import { departmentNameOf, membershipOf, personRef, studentInfoOf } from './mockMembers'
import { activeRegistrations, holdsSeat } from './mockRegistrations'
import { slug } from './mockReportExports'
import { nowIso } from './mockTime'

export const ATTENDANCE_EXPORT_FILTERS: AttendanceExportFilter[] = ['PRESENT', 'ABSENT', 'ALL']

export const attendanceExportFilterLabel: Record<AttendanceExportFilter, string> = {
  PRESENT: 'Có mặt (gồm đi muộn)',
  ABSENT: 'Vắng (có phép và không phép)',
  ALL: 'Tất cả',
}

type RowStatus = AttendanceStatus | 'UNMARKED'

const statusLabel: Record<RowStatus, string> = {
  PRESENT: 'Có mặt',
  LATE: 'Đi muộn',
  EXCUSED: 'Vắng có phép',
  ABSENT: 'Vắng không phép',
  UNMARKED: 'Chưa điểm danh',
}

const FILTER_STATUSES: Record<AttendanceExportFilter, RowStatus[]> = {
  PRESENT: ['PRESENT', 'LATE'],
  ABSENT: ['EXCUSED', 'ABSENT'],
  ALL: ['PRESENT', 'LATE', 'EXCUSED', 'ABSENT', 'UNMARKED'],
}

export interface AttendanceExportRow {
  userId: string | null
  fullName: string
  departmentName: string | null
  status: RowStatus
  recordedAt: string | null
  method: string | null
  notes: string[]
}

export function seesStudentInfo(viewerId: string, activity: AttendanceActivity, userId: string): boolean {
  if (!db.clubs.find((club) => club.id === activity.clubId)?.collectsStudentId) return false
  if (activity.type === 'EVENT' && can(viewerId, activity.clubId, 'MEM-01', { type: 'EVENT', id: activity.id })) return true
  const membership = membershipOf(userId, activity.clubId)
  if (!membership) return false
  return can(viewerId, activity.clubId, 'MEM-01', membership.departmentId ? { type: 'DEPARTMENT', id: membership.departmentId } : { type: 'CLUB' })
}

function memberRows(activity: AttendanceActivity, day: string | null): AttendanceExportRow[] {
  return sheetEntries(activity, day).map(({ userId, extra, record }) => {
    const absence = activity.absenceOf(userId)
    const notes = [
      ...(extra ? ['Người phát sinh'] : []),
      ...(absence?.status === 'APPROVED' ? ['Có đơn xin phép đã duyệt'] : []),
      ...(record && record.changes.length > 0 ? ['Đã sửa sau khi chốt'] : []),
    ]
    return {
      userId,
      fullName: personRef(userId).fullName,
      departmentName: departmentNameOf(userId, activity.clubId),
      status: record?.status ?? 'UNMARKED',
      recordedAt: record?.recordedAt ?? null,
      method: record ? (record.method === 'QR' ? 'Quét mã QR' : `Ghi tay bởi ${personRef(record.recordedBy).fullName}`) : null,
      notes,
    }
  })
}

function guestRows(activity: AttendanceActivity, day: string | null, closed: boolean): AttendanceExportRow[] {
  if (activity.type !== 'EVENT') return []
  return activeRegistrations(activity.id).flatMap((registration) => {
    const guest = registration.guest
    const checkIn = guest?.checkIns.find((candidate) => candidate.day === day) ?? null
    if (!guest || (!checkIn && !holdsSeat(registration))) return []
    return [
      {
        userId: null,
        fullName: guest.fullName,
        departmentName: null,
        status: checkIn ? 'PRESENT' : closed ? 'ABSENT' : 'UNMARKED',
        recordedAt: checkIn?.at ?? null,
        method: checkIn ? 'Ban tổ chức ghi theo mã tham dự' : null,
        notes: ['Khách mời'],
      },
    ]
  })
}

export function attendanceExportRows(activity: AttendanceActivity, day: string | null, filter: AttendanceExportFilter): AttendanceExportRow[] {
  const closed = sheetStateOf(activity, day).closedAt !== null
  const byName = (a: AttendanceExportRow, b: AttendanceExportRow) => a.fullName.localeCompare(b.fullName, 'vi')
  const keep = (row: AttendanceExportRow) => FILTER_STATUSES[filter].includes(row.status)
  return [...memberRows(activity, day).filter(keep).toSorted(byName), ...guestRows(activity, day, closed).filter(keep).toSorted(byName)]
}

function scheduleLines(activity: AttendanceActivity, day: string | null): string[] {
  if (activity.type === 'SESSION') {
    const session = db.sessions.find((candidate) => candidate.id === activity.id)
    return session ? [`Thời gian: ${formatTimeRange(session.startAt, session.endAt)}`, `Địa điểm: ${session.location}`] : []
  }
  const event = db.events.find((candidate) => candidate.id === activity.id)
  if (!event) return []
  const index = day ? activity.days.indexOf(day) : -1
  return [
    `Thời gian sự kiện: ${formatTimeRange(event.startAt, event.endAt)}`,
    ...(activity.days.length > 1 && day ? [`Ngày điểm danh: ${formatDate(day)} (ngày ${index + 1}/${activity.days.length})`] : []),
    `Địa điểm: ${event.location ?? 'Chưa có'}`,
  ]
}

export function attendanceExportDocument(
  activity: AttendanceActivity,
  viewerId: string,
  day: string | null,
  filter: AttendanceExportFilter,
): { document: ExportDocument; rows: number; studentColumns: boolean } {
  const rows = attendanceExportRows(activity, day, filter)
  const visible = new Set(
    attendanceExportRows(activity, day, 'ALL').flatMap((row) => (row.userId && seesStudentInfo(viewerId, activity, row.userId) ? [row.userId] : [])),
  )
  const studentColumns = visible.size > 0
  const state = sheetStateOf(activity, day)
  const clubName = db.clubs.find((club) => club.id === activity.clubId)?.name ?? ''
  const student = (row: AttendanceExportRow): ExportCell[] => {
    if (!studentColumns) return []
    const info = row.userId && visible.has(row.userId) ? studentInfoOf(row.userId) : null
    return [info?.studentId ?? null, info?.facultyName ?? null, info?.className ?? null]
  }
  const filterPart = filter === 'ALL' ? '' : filter === 'PRESENT' ? '-co-mat' : '-vang'
  return {
    rows: rows.length,
    studentColumns,
    document: {
      title: `Danh sách điểm danh: ${activity.name}`,
      subtitle: state.closedAt
        ? `Đã chốt lúc ${formatDateTime(state.closedAt)}${state.closedBy ? ` bởi ${personRef(state.closedBy).fullName}` : ''}`
        : 'CHƯA CHỐT: danh sách có thể còn thay đổi.',
      details: [
        `CLB: ${clubName}`,
        ...scheduleLines(activity, day),
        `Lọc: ${attendanceExportFilterLabel[filter]} (${rows.length} người)`,
        `Người xuất: ${personRef(viewerId).fullName}, lúc ${formatDateTime(nowIso())}`,
      ],
      fileBase: `diem-danh-${slug(activity.name)}${day ? `-ngay-${day}` : ''}${filterPart}`,
      sheets: [
        {
          name: day ? `Ngày ${formatDate(day).replaceAll('/', '-')}` : 'Điểm danh',
          columns: [
            { label: 'STT', width: 6 },
            { label: 'Họ tên' },
            ...(studentColumns ? [{ label: 'MSSV' }, { label: 'Khoa' }, { label: 'Lớp' }] : []),
            { label: 'Ban' },
            { label: 'Trạng thái' },
            { label: 'Thời điểm ghi nhận' },
            { label: 'Phương thức' },
            { label: 'Ghi chú' },
          ],
          rows: rows.map((row, index) => [
            index + 1,
            row.fullName,
            ...student(row),
            row.departmentName,
            statusLabel[row.status],
            row.recordedAt ? formatDateTime(row.recordedAt) : null,
            row.method,
            row.notes.join('; ') || null,
          ]),
        },
      ],
    },
  }
}
