import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { recordEventRolePoints, ruleSetAt } from '@/api/mocks/mockContributions'
import { nowIso, toVnIso } from '@/api/mocks/mockTime'
import { attendanceRepository } from '@/features/attendance/model/attendanceRepository'
import { taskRepository } from '@/features/task/model/taskRepository'
import { formatPoints, parsePoints } from '@/shared/lib/contributionRules'
import { signInAs } from '@/testUtils'
import { contributionRepository } from '../model/contributionRepository'
import type { ContributionRules } from '../model/contributionTypes'
import { recordLink } from './contributionDisplay'
import { draftChanged, draftErrors, draftOf } from './useContributionRulesViewModel'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const recordsOf = (userId: string, source?: string) => db.contributionRecords.filter((record) => record.userId === userId && (!source || record.source === source))
const weekly = { type: 'SESSION' as const, clubId: 'c-guitar', id: 's-weekly-now' }

const rules = (patch: Partial<ContributionRules> = {}): ContributionRules => ({
  attendance: { PRESENT: 3, LATE: 1, EXCUSED: 0, ABSENT: -4 },
  taskDone: 6,
  taskLatePenalty: 3,
  eventRoles: { EVENT_LEAD: 12, SUBCOMMITTEE_LEAD: 7, MEMBER: 4, COLLABORATOR: 2 },
  ...patch,
})

describe('quy tắc điểm (FR-KPI-01)', () => {
  it('thành viên xem quy tắc hiện hành; chỉ ban chủ nhiệm lưu, lệch version thì 409, mức ngoài −100..100 thì 400', async () => {
    signInAs('u-ha')
    const view = await contributionRepository.rules('c-guitar')
    expect(view).toMatchObject({ version: 1, allowedActions: [], current: { createdBy: { id: 'u-anh' } }, history: [] })
    expect(view.rules.attendance.ABSENT).toBe(-2)
    expect(await fail(contributionRepository.updateRules('c-guitar', { rules: rules(), version: 1 }))).toMatchObject({ status: 403 })

    signInAs('u-anh')
    expect(await fail(contributionRepository.updateRules('c-guitar', { rules: rules(), version: 0 }))).toMatchObject({ status: 409 })
    const invalid = await fail(contributionRepository.updateRules('c-guitar', { rules: rules({ taskDone: 101, eventRoles: { EVENT_LEAD: 1.5, SUBCOMMITTEE_LEAD: 0, MEMBER: 0, COLLABORATOR: 0 } }), version: 1 }))
    expect(invalid?.fieldErrors.map((field) => field.field)).toEqual(['taskDone', 'eventRoles.EVENT_LEAD'])
    const saved = await contributionRepository.updateRules('c-guitar', { rules: rules(), version: 1 })
    expect(saved).toMatchObject({ version: 2, allowedActions: ['EDIT'], rules: { taskDone: 6 } })
    expect(saved.history.map((set) => set.id)).toEqual(['kpi-rules-guitar-1'])
  })

  it('CLB chưa đặt quy tắc thì mọi mức là 0', async () => {
    signInAs('u-ha')
    expect(await contributionRepository.rules('c-english')).toMatchObject({ current: null, version: 0, rules: { taskDone: 0, attendance: { PRESENT: 0 } } })
  })
})

describe('tự ghi điểm (FR-KPI-02)', () => {
  it('dữ liệu mẫu có bản ghi điểm sinh từ hoạt động sau khi quy tắc có hiệu lực', () => {
    const guitar = db.contributionRecords.filter((record) => record.clubId === 'c-guitar')
    expect(guitar.length).toBeGreaterThan(0)
    expect(guitar.every((record) => record.points !== 0 && record.ruleSetId === 'kpi-rules-guitar-1')).toBe(true)
    expect(db.contributionRecords.some((record) => record.clubId !== 'c-guitar')).toBe(false)
  })

  it('chốt điểm danh ghi điểm theo trạng thái; sửa sau chốt ghi điều chỉnh theo quy tắc lúc chốt', async () => {
    signInAs('u-anh')
    await attendanceRepository.mark(weekly, 'u-long', { day: null, status: 'PRESENT', version: 0 })
    const sheet = await attendanceRepository.sheet(weekly, {})
    await attendanceRepository.close(weekly, { action: 'CLOSE', day: null, version: sheet.version })
    expect(recordsOf('u-long', 'ATTENDANCE').at(-1)).toMatchObject({ points: 2, detail: 'Có mặt', ref: { type: 'SESSION', id: 's-weekly-now' } })
    const absentees = db.contributionRecords.filter((record) => record.ref?.id === 's-weekly-now' && record.detail === 'Vắng không phép')
    expect(absentees.length).toBeGreaterThan(0)
    expect(absentees.every((record) => record.points === -2)).toBe(true)

    // Quy tắc mới lưu sau khi chốt không làm đổi cách tính điều chỉnh của buổi đã chốt; lùi giờ chốt vì giờ mock chỉ tới giây.
    const stored = db.attendanceSheets.find((item) => item.activityId === 's-weekly-now')
    if (stored) stored.closedAt = toVnIso(Date.now() - 60_000)
    await contributionRepository.updateRules('c-guitar', { rules: rules(), version: 1 })
    const absent = absentees[0]
    if (!absent) throw new Error('Thiếu người vắng')
    const closed = await attendanceRepository.sheet(weekly, {})
    const row = closed.rows.content.find((item) => item.person.id === absent.userId)
    await attendanceRepository.mark(weekly, absent.userId, { day: null, status: 'PRESENT', version: row?.record?.version ?? 0, reason: 'Điểm danh nhầm, bạn có đến.' })
    expect(recordsOf(absent.userId, 'ATTENDANCE_EDIT').at(-1)).toMatchObject({ points: 4, detail: 'Sửa điểm danh: Vắng không phép → Có mặt' })
  })

  it('nghiệm thu việc ghi điểm cho người làm chính, trễ hạn thì trừ thêm', async () => {
    const task = db.tasks.find((candidate) => candidate.id === 't-setlist')
    if (!task) throw new Error('Thiếu việc mẫu')
    task.dueAt = toVnIso(Date.now() - 60 * 60 * 1000)
    signInAs('u-anh')
    const detail = await taskRepository.get('c-guitar', 't-setlist')
    await taskRepository.transition('c-guitar', 't-setlist', { action: 'APPROVE', version: detail.version })
    expect(recordsOf('u-bao', 'TASK').at(-1)).toMatchObject({ points: 3, detail: 'Hoàn thành trễ hạn', refLabel: task.title })
  })

  it('đóng sự kiện ghi điểm vai trò cao nhất; nhân sự CLB đồng tổ chức không có điểm', () => {
    const event = db.events.find((candidate) => candidate.id === 'e-winter')
    if (!event) throw new Error('Thiếu sự kiện mẫu')
    const before = db.contributionRecords.length
    recordEventRolePoints(event, nowIso())
    const added = db.contributionRecords.slice(before)
    expect(added.find((record) => record.userId === 'u-bao')).toMatchObject({ detail: 'Trưởng BTC', points: 10 })
    expect(added.filter((record) => record.userId === 'u-bao')).toHaveLength(1)
    const coHosts = db.eventStaff.filter((staff) => staff.eventId === 'e-winter' && staff.kind === 'CO_HOST').map((staff) => staff.userId)
    expect(added.some((record) => coHosts.includes(record.userId) && record.clubId !== 'c-guitar')).toBe(false)
    expect(ruleSetAt('c-volunteer', nowIso())).toBeNull()
  })
})

describe('form và hiển thị quy tắc', () => {
  it('đọc điểm có dấu và báo ô sai', () => {
    expect(parsePoints('-2')).toBe(-2)
    expect(parsePoints('+5')).toBe(5)
    expect(parsePoints('101')).toBeNull()
    expect(parsePoints('1,5')).toBeNull()
    expect(formatPoints(5)).toBe('+5')
    expect(formatPoints(-2)).toBe('−2')
    const draft = draftOf(rules())
    expect(draftErrors(draft)).toBeNull()
    expect(draftChanged(draft, rules())).toBe(false)
    expect(draftErrors({ ...draft, taskDone: 'abc' })).toEqual({ taskDone: 'Số nguyên từ −100 đến 100.' })
    expect(draftChanged({ ...draft, 'attendance.ABSENT': '-5' }, rules())).toBe(true)
    expect(recordLink({ ref: { type: 'EVENT', id: 'e-winter' } }, 'c-guitar')).toBe('/clubs/c-guitar/events/e-winter')
    expect(recordLink({ ref: null }, 'c-guitar')).toBeNull()
  })
})
