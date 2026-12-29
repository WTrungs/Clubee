import { describe, expect, it } from 'vitest'
import { taskRepository } from '@/features/task/model/taskRepository'
import type { TaskTimeline, TimelineTask } from '@/features/task/model/taskTypes'
import { addDaysToKey } from '@/features/task/viewModel/timelineLayout'
import { toVnDateKey } from '@/shared/format/formatDate'
import { signInAs } from '@/testUtils'
import { db } from './db'
import { timelineExportDocument, timelineFiltersOf } from './mockTimelineExport'

const scope = { type: 'CLUB' as const, id: null, name: 'Toàn CLB' }
const task = (changes: Partial<TimelineTask>): TimelineTask => ({
  id: 't-a',
  clubId: 'c-guitar',
  title: 'Thiết kế poster',
  scopeName: 'Ban Truyền thông',
  status: 'IN_PROGRESS',
  owner: { id: 'u-ha', fullName: 'Lê Thu Hà' },
  startAt: '2026-12-08T02:00:00.000Z',
  dueAt: '2026-12-10T10:00:00.000Z',
  overdue: false,
  prerequisiteIds: [],
  version: 1,
  allowedActions: [],
  ...changes,
})
const timeline = (tasks: TimelineTask[]): TaskTimeline => ({ scopes: [scope], scope, from: '2026-12-07', to: '2026-12-13', tasks })
const open = { status: 'OPEN' as const, ownerId: '', overdueOnly: false }

describe('xuất timeline ra Excel (FR-TASK-10, FR-RPT-07)', () => {
  it('mỗi ngày một cột; ô trong khoảng thực hiện được tô màu, việc quá hạn tô đỏ', () => {
    const { document, rows } = timelineExportDocument(
      timeline([task({}), task({ id: 't-b', title: 'Đặt phòng', startAt: '2026-12-12T01:00:00.000Z', dueAt: '2026-12-12T09:00:00.000Z', overdue: true, prerequisiteIds: ['t-a'] })]),
      open,
      'CLB Guitar Sinh viên',
    )
    const sheet = document.sheets[0]
    if (!sheet) throw new Error('Thiếu sheet')
    expect(rows).toBe(2)
    expect(sheet.columns.map((column) => column.label)).toEqual(['Việc', 'Phạm vi', 'Người chính', 'Trạng thái', 'Bắt đầu', 'Hạn', 'Việc tiền đề', '07/12', '08/12', '09/12', '10/12', '11/12', '12/12', '13/12'])
    expect(sheet.fills?.filter((fill) => fill.row === 0).map((fill) => fill.column)).toEqual([8, 9, 10])
    expect(sheet.fills?.filter((fill) => fill.row === 1)).toEqual([{ row: 1, column: 12, argb: 'FFFCA5A5' }])
    expect(sheet.rows[1]?.slice(3, 7)).toEqual(['Đang làm, quá hạn', '08:00 12/12/2026', '16:00 12/12/2026', 'Thiết kế poster'])
    expect(document.subtitle).toBe('CLB Guitar Sinh viên · Toàn CLB')
  })

  it('áp cùng bộ lọc đang xem: trạng thái, người chính, chỉ việc quá hạn', () => {
    const tasks = [task({}), task({ id: 't-b', status: 'DONE' }), task({ id: 't-c', owner: { id: 'u-long', fullName: 'Bùi Đức Long' }, overdue: true })]
    expect(timelineExportDocument(timeline(tasks), open, '').rows).toBe(2)
    expect(timelineExportDocument(timeline(tasks), { ...open, status: 'ALL' }, '').rows).toBe(3)
    const filtered = timelineExportDocument(timeline(tasks), { status: 'ALL', ownerId: 'u-long', overdueOnly: true }, '')
    expect(filtered.rows).toBe(1)
    expect(filtered.document.details).toContain('Bộ lọc: Tất cả, người chính Bùi Đức Long, chỉ việc quá hạn')
  })

  it('đọc bộ lọc từ URL, trạng thái lạ thì báo lỗi', () => {
    expect(timelineFiltersOf(new URL('http://x/?status=DONE&ownerId=u-ha&overdue=true'))).toEqual({ status: 'DONE', ownerId: 'u-ha', overdueOnly: true })
    expect(timelineFiltersOf(new URL('http://x/'))).toEqual(open)
    expect(timelineFiltersOf(new URL('http://x/?status=BOGUS'))).toBeNull()
  })

  it('tải về tệp .xlsx và ghi nhật ký xuất vì có họ tên thành viên (BR-DATA-03)', async () => {
    signInAs('u-anh')
    const today = toVnDateKey(new Date())
    const before = db.auditLogs.length
    const file = await taskRepository.exportTimeline('c-guitar', { from: addDaysToKey(today, -7), to: addDaysToKey(today, 6), status: 'OPEN' })
    expect(file.fileName).toMatch(/^timeline-cong-viec-.*\.xlsx$/)
    expect(file.blob.size).toBeGreaterThan(0)
    expect(db.auditLogs.length).toBe(before + 1)
    expect(db.auditLogs.at(-1)).toMatchObject({ action: 'EXPORT_REPORT', clubId: 'c-guitar' })
  }, 15_000)
})
