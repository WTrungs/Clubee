import { expect, test } from '@playwright/test'
import { admit, foundClub, inMinutes, signIn, vnDay } from './client.ts'

const session = (title: string, start: number, extra: Partial<{ capacity: number; departmentId: string }> = {}) => ({
  scopeType: extra.departmentId ? ('DEPARTMENT' as const) : ('CLUB' as const),
  departmentId: extra.departmentId ?? null,
  title,
  description: '',
  startAt: inMinutes(start),
  endAt: inMinutes(start + 90),
  location: 'Phòng B2.14',
  capacity: extra.capacity ?? null,
  registrationDeadline: null,
})

const codeIn = (payload: string) => new URL(payload).searchParams.get('code') ?? ''

test('buổi giới hạn chỗ: danh sách chờ, đôn chỗ, xin vắng, quét QR, chốt, sửa, xuất', async ({ browser }) => {
  const [president, first, second, third] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly'), signIn(browser, 'vy.hoang'), signIn(browser, 'long.bui')])
  const club = await foundClub(president)
  await admit(club, [first, second, third])

  const far = await president.do('sessionRepository', 'create', club.id, session('Buổi có chỗ', 60 * 48, { capacity: 1 }))
  const seated = await first.do('sessionRepository', 'register', club.id, far.id)
  expect(seated.myRegistration?.status).toBe('CONFIRMED')
  const waiting = await second.do('sessionRepository', 'register', club.id, far.id)
  expect(waiting.myRegistration).toMatchObject({ status: 'WAITLISTED', waitlistPosition: 1 })
  await first.refused('ALREADY_REGISTERED', 'sessionRepository', 'register', club.id, far.id)
  await first.do('sessionRepository', 'cancelRegistration', club.id, far.id, seated.myRegistration?.id ?? '')
  expect((await second.do('sessionRepository', 'get', club.id, far.id)).myRegistration?.status).toBe('CONFIRMED')

  const soon = await president.do('sessionRepository', 'create', club.id, session('Sinh hoạt tuần', 5))
  await first.refused('REGISTRATION_NOT_REQUIRED', 'sessionRepository', 'register', club.id, soon.id)
  const asked = await third.do('sessionRepository', 'requestAbsence', club.id, soon.id, { reason: 'Em bị ốm hôm nay.' })
  await third.refused('ALREADY_REQUESTED', 'sessionRepository', 'requestAbsence', club.id, soon.id, { reason: 'Em gửi lại đơn.' })
  const requests = await president.do('sessionRepository', 'absenceRequests', club.id, soon.id)
  await president.do('sessionRepository', 'decideAbsence', club.id, soon.id, asked.myAbsenceRequest?.id ?? '', { decision: 'APPROVE', note: null, version: requests[0]?.version ?? 0 })

  const activity = { type: 'SESSION' as const, clubId: club.id, id: soon.id }
  const shown = await president.do('attendanceRepository', 'code', activity, null)
  await first.refused('FORBIDDEN', 'attendanceRepository', 'code', activity, null)
  await first.refused('INVALID_CODE', 'attendanceRepository', 'checkIn', activity, { code: 'sai-ma', day: null })
  const scanned = await first.do('attendanceRepository', 'checkIn', activity, { code: codeIn(shown.payload), day: null })
  expect(scanned).toMatchObject({ status: 'PRESENT', alreadyRecorded: false })
  expect((await first.do('attendanceRepository', 'checkIn', activity, { code: codeIn(shown.payload), day: null })).alreadyRecorded).toBe(true)

  let sheet = await president.do('attendanceRepository', 'sheet', activity, {})
  await president.do('attendanceRepository', 'mark', activity, second.id, { day: null, status: 'LATE', version: 0 })
  await president.refused('VERSION_CONFLICT', 'attendanceRepository', 'mark', activity, second.id, { day: null, status: 'PRESENT', version: 0 })
  sheet = await president.do('attendanceRepository', 'sheet', activity, {})
  sheet = await president.do('attendanceRepository', 'close', activity, { action: 'CLOSE', day: null, version: sheet.version })
  expect(sheet.counts).toMatchObject({ present: 1, late: 1, excused: 1, absent: 1 })
  await president.do('attendanceRepository', 'mark', activity, president.id, { day: null, status: 'PRESENT', version: sheet.rows.content.find((row) => row.person.id === president.id)?.record?.version ?? 0, reason: 'Quên tự ghi cho mình.' })
  for (const format of ['xlsx', 'pdf'] as const) {
    const exported = await president.do('attendanceRepository', 'exportList', activity, { day: null, status: 'ALL', format })
    expect(exported.blob.size).toBeGreaterThan(500)
  }
  const report = await first.do('myReportRepository', 'report', { clubId: club.id, period: 'CUSTOM', from: vnDay(-1), to: vnDay(1) })
  expect(report.attendance.present).toBe(1)
})

test('chuỗi buổi, sửa, hủy, buổi của ban', async ({ browser }) => {
  const [president, head, member] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly'), signIn(browser, 'vy.hoang')])
  const club = await foundClub(president)
  const media = await president.do('orgRepository', 'createDepartment', club.id, { name: 'Truyền thông', description: '' })
  await admit(club, [head], media.id)
  await admit(club, [member])
  const terms = await president.do('termRepository', 'list', club.id)
  await president.do('orgRepository', 'assign', club.id, { userId: head.id, role: 'DEPARTMENT_HEAD', scopeId: media.id, startOn: vnDay(), endOn: terms[0]?.endOn ?? vnDay(300) })

  const series = await president.do('sessionRepository', 'createSeries', club.id, { ...session('Tập hằng tuần', 60 * 30), recurrence: { frequency: 'WEEKLY', until: vnDay(28) } })
  expect(series.sessions.length).toBeGreaterThanOrEqual(3)
  const one = await president.do('sessionRepository', 'get', club.id, series.sessions[0]?.id ?? '')
  const moved = await president.do('sessionRepository', 'update', club.id, one.id, {
    title: 'Tập hằng tuần (dời phòng)', description: one.description, startAt: one.startAt, endAt: one.endAt, location: 'Phòng C1', capacity: null, registrationDeadline: null, version: one.version,
  })
  expect(moved.location).toBe('Phòng C1')
  await president.do('sessionRepository', 'cancel', club.id, one.id, { reason: 'Trùng lịch thi.', version: moved.version })
  await member.refused('SESSION_CANCELLED', 'sessionRepository', 'requestAbsence', club.id, one.id, { reason: 'Em xin vắng ạ.' })

  const scopes = await head.do('sessionRepository', 'scopes', club.id)
  expect(scopes.map((scope) => scope.type)).toEqual(['DEPARTMENT'])
  const own = await head.do('sessionRepository', 'create', club.id, session('Họp ban', 60 * 24, { departmentId: media.id }))
  await member.refused('FORBIDDEN', 'sessionRepository', 'requestAbsence', club.id, own.id, { reason: 'Em xin vắng ạ.' })
  const calendar = await head.do('calendarRepository', 'mine', { from: vnDay(), to: vnDay(10), clubId: club.id })
  expect(calendar.items.some((item) => item.id === own.id)).toBe(true)
})
