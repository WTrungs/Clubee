import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { vnDayAt } from '@/api/mocks/mockTime'
import { signInAs } from '@/testUtils'
import { recruitmentRepository } from '../model/recruitmentRepository'
import type { InterviewSlotRequest } from '../model/recruitmentTypes'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const INTERVIEW = 'rr-k1-interview'
const slotRequest = (overrides: Partial<InterviewSlotRequest> = {}): InterviewSlotRequest => ({
  roundId: INTERVIEW,
  startsAt: vnDayAt(14, 18),
  endsAt: vnDayAt(14, 19),
  location: 'Phòng tập A2.101',
  capacity: 2,
  judgeIds: ['u-linh'],
  ...overrides,
})
const passScreen = async (applicationId: string) => {
  signInAs('u-anh')
  const application = db.applications.find((candidate) => candidate.id === applicationId)
  await recruitmentRepository.reviewRound('c-guitar', 'rec-guitar-k1', applicationId, 'rr-k1-screen', { result: 'PASS', score: 75, note: '', version: application?.version ?? 0 })
}
const inboxOf = (userId: string) =>
  db.notificationRecipients.filter((recipient) => recipient.userId === userId).map((recipient) => db.notifications.find((notification) => notification.id === recipient.notificationId)?.title ?? '')

describe('ca phỏng vấn phía ban chủ nhiệm (FR-REC-05)', () => {
  it('chỉ ban chủ nhiệm xem, tạo ca; tạo ca báo ứng viên ở vòng chưa chọn ca', async () => {
    signInAs('u-ha')
    expect(await fail(recruitmentRepository.interviewSlots('c-guitar', 'rec-guitar-k1'))).toMatchObject({ status: 403 })
    await passScreen('ap-dat')
    const rows = await recruitmentRepository.interviewSlots('c-guitar', 'rec-guitar-k1', INTERVIEW)
    expect(rows.map((slot) => [slot.id, slot.booked, slot.capacity])).toEqual([
      ['is-k1-a', 1, 1],
      ['is-k1-b', 0, 3],
      ['is-k1-c', 0, 2],
    ])
    expect(rows[0]?.bookings.map((booking) => booking.applicant.id)).toEqual(['u-tu'])

    const created = await recruitmentRepository.createInterviewSlot('c-guitar', 'rec-guitar-k1', slotRequest())
    expect(created).toMatchObject({ status: 'ACTIVE', booked: 0, judges: [{ id: 'u-linh' }], allowedActions: ['EDIT', 'CANCEL'] })
    // Tú đã chọn ca nên không được báo; Đạt vừa vào vòng thì được báo.
    expect(inboxOf('u-dat').some((title) => title.includes('đã có ca phỏng vấn'))).toBe(true)
    expect(inboxOf('u-tu').some((title) => title.includes('đã có ca phỏng vấn'))).toBe(false)
  })

  it('kiểm giờ, sức chứa, giám khảo; vòng không có trong đợt 422', async () => {
    signInAs('u-anh')
    expect(await fail(recruitmentRepository.createInterviewSlot('c-guitar', 'rec-guitar-k1', slotRequest({ roundId: 'rr-none' })))).toMatchObject({ status: 422, code: 'ROUND_NOT_FOUND' })
    const invalid = await fail(
      recruitmentRepository.createInterviewSlot('c-guitar', 'rec-guitar-k1', slotRequest({ startsAt: vnDayAt(-1, 8), endsAt: vnDayAt(-1, 7), capacity: 0, location: 'x', judgeIds: ['u-bao'] })),
    )
    expect(invalid?.fieldErrors.map((error) => error.field)).toEqual(['startsAt', 'endsAt', 'location', 'capacity', 'judgeIds'])
    expect((await fail(recruitmentRepository.createInterviewSlot('c-guitar', 'rec-guitar-k1', slotRequest({ endsAt: vnDayAt(15, 3) }))))?.fieldErrors[0]?.field).toBe('endsAt')
  })

  it('sức chứa không nhỏ hơn số đã chọn; đổi giờ báo người đã chọn; hủy ca nhả chỗ và báo chọn lại', async () => {
    signInAs('u-anh')
    const [full] = await recruitmentRepository.interviewSlots('c-guitar', 'rec-guitar-k1', INTERVIEW)
    if (!full) throw new Error('Thiếu ca seed')
    const base = { startsAt: full.startsAt, endsAt: full.endsAt, location: full.location, judgeIds: ['u-linh'], version: full.version }
    expect(await fail(recruitmentRepository.updateInterviewSlot('c-guitar', 'rec-guitar-k1', full.id, { ...base, capacity: 0 }))).toMatchObject({ status: 422, code: 'CAPACITY_BELOW_BOOKED' })
    expect(await fail(recruitmentRepository.updateInterviewSlot('c-guitar', 'rec-guitar-k1', full.id, { ...base, capacity: 2, version: 99 }))).toMatchObject({ status: 409 })
    const moved = await recruitmentRepository.updateInterviewSlot('c-guitar', 'rec-guitar-k1', full.id, { ...base, capacity: 2, location: 'Hội trường lớn' })
    expect(moved).toMatchObject({ capacity: 2, location: 'Hội trường lớn', version: 2 })
    expect(inboxOf('u-tu').some((title) => title.includes('đổi giờ hoặc nơi'))).toBe(true)

    const cancelled = await recruitmentRepository.cancelInterviewSlot('c-guitar', 'rec-guitar-k1', full.id, moved.version)
    expect(cancelled).toMatchObject({ status: 'CANCELLED', booked: 0, allowedActions: [] })
    expect(inboxOf('u-tu').some((title) => title.includes('bị hủy'))).toBe(true)
    expect(await fail(recruitmentRepository.cancelInterviewSlot('c-guitar', 'rec-guitar-k1', full.id, cancelled.version))).toMatchObject({ status: 422, code: 'SLOT_CANCELLED' })
    signInAs('u-tu')
    expect((await recruitmentRepository.myInterview('rec-guitar-k1')).booking).toBeNull()
  })
})

describe('ứng viên chọn ca (FR-REC-05)', () => {
  it('thấy ca của vòng đang xét, ca đủ chỗ bị khóa; chọn, đổi, bỏ chọn', async () => {
    await passScreen('ap-dat')
    signInAs('u-dat')
    const mine = (await recruitmentRepository.myApplications()).find((application) => application.id === 'ap-dat')
    expect(mine).toMatchObject({ interview: null })
    expect(mine?.allowedActions).toContain('BOOK_INTERVIEW')
    const view = await recruitmentRepository.myInterview('rec-guitar-k1')
    expect(view).toMatchObject({ round: { id: INTERVIEW, name: 'Phỏng vấn' }, booking: null, canChange: true, blocker: null })
    expect(view.slots.map((slot) => [slot.id, slot.seatsLeft, slot.full])).toEqual([
      ['is-k1-a', 0, true],
      ['is-k1-b', 3, false],
      ['is-k1-c', 2, false],
    ])
    expect(JSON.stringify(view)).not.toContain('Châu Minh Tú')

    expect(await fail(recruitmentRepository.bookInterview('ap-dat', 'is-k1-a'))).toMatchObject({ status: 422, code: 'SLOT_FULL' })
    expect((await recruitmentRepository.bookInterview('ap-dat', 'is-k1-b')).booking).toMatchObject({ slotId: 'is-k1-b', location: 'Phòng tập A2.101' })
    const changed = await recruitmentRepository.bookInterview('ap-dat', 'is-k1-c')
    expect(changed.slots.map((slot) => [slot.id, slot.mine, slot.seatsLeft])).toEqual([
      ['is-k1-a', false, 0],
      ['is-k1-b', false, 3],
      ['is-k1-c', true, 1],
    ])
    expect((await recruitmentRepository.myApplications()).find((application) => application.id === 'ap-dat')?.interview).toMatchObject({ slotId: 'is-k1-c' })
    expect((await recruitmentRepository.cancelInterviewBooking('ap-dat')).booking).toBeNull()
    expect(await fail(recruitmentRepository.cancelInterviewBooking('ap-dat'))).toMatchObject({ status: 422, code: 'NO_BOOKING' })
  })

  it('chỉ đơn ở vòng đó chọn được; sau giờ bắt đầu không đổi được; rút đơn nhả chỗ', async () => {
    signInAs('u-dat')
    expect(await fail(recruitmentRepository.bookInterview('ap-dat', 'is-k1-b'))).toMatchObject({ status: 422, code: 'NOT_IN_ROUND' })
    expect((await recruitmentRepository.myInterview('rec-guitar-k1')).slots).toEqual([])
    signInAs('u-bao')
    expect(await fail(recruitmentRepository.bookInterview('ap-dat', 'is-k1-b'))).toMatchObject({ status: 404 })

    const booked = db.interviewSlots.find((slot) => slot.id === 'is-k1-a')
    if (booked) booked.startsAt = vnDayAt(-1, 18)
    signInAs('u-tu')
    expect(await recruitmentRepository.myInterview('rec-guitar-k1')).toMatchObject({ canChange: false, blocker: 'Ca của bạn đã bắt đầu nên không đổi được nữa.' })
    expect(await fail(recruitmentRepository.bookInterview('ap-tu', 'is-k1-b'))).toMatchObject({ status: 422, code: 'BOOKING_LOCKED' })
    expect((await recruitmentRepository.myApplications()).find((application) => application.id === 'ap-tu')?.allowedActions).not.toContain('BOOK_INTERVIEW')

    if (booked) booked.startsAt = vnDayAt(12, 18)
    const tu = db.applications.find((application) => application.id === 'ap-tu')
    if (tu) tu.status = 'SUBMITTED'
    await recruitmentRepository.withdraw('ap-tu', tu?.version ?? 0)
    expect(db.interviewBookings.filter((booking) => booking.applicationId === 'ap-tu')).toHaveLength(0)
  })

  it('đơn phía ban chủ nhiệm kèm ca đã chọn theo vòng', async () => {
    signInAs('u-anh')
    const page = await recruitmentRepository.applications('c-guitar', 'rec-guitar-k1', { roundId: INTERVIEW, roundState: 'PENDING' })
    expect(page.content.find((application) => application.id === 'ap-tu')?.interviews).toMatchObject([{ roundId: INTERVIEW, slotId: 'is-k1-a', roundName: 'Phỏng vấn' }])
    expect((await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')).allowedActions).toContain('MANAGE_INTERVIEWS')
  })
})
