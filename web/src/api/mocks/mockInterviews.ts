import type { FieldError } from '@/api/apiError'
import type { InterviewBookingRef, InterviewSlot, InterviewSlotOption, InterviewSlotRequest, MyInterview } from '@/features/recruitment/model/recruitmentTypes'
import { INTERVIEW_CAPACITY_MAX, INTERVIEW_CAPACITY_MIN, INTERVIEW_LOCATION_MAX, INTERVIEW_LOCATION_MIN, INTERVIEW_MAX_HOURS } from '@/shared/lib/recruitmentRules'
import { db, type DbApplication, type DbInterviewSlot, type DbRecruitment } from './db'
import { currentRoundOf } from './mockApplications'
import { isClubDissolved } from './mockClubStatus'
import { personRef } from './mockMembers'
import { recruitmentStatusOf } from './mockRecruitments'

const isTimestamp = (value: unknown): value is string => typeof value === 'string' && !Number.isNaN(Date.parse(value))
const roundName = (recruitment: DbRecruitment, roundId: string) => recruitment.rounds.find((round) => round.id === roundId)?.name ?? 'Vòng'
const recruitmentOfSlot = (slot: DbInterviewSlot) => db.recruitments.find((recruitment) => recruitment.id === slot.recruitmentId) as DbRecruitment

export const bookingsOfSlot = (slotId: string) => db.interviewBookings.filter((booking) => booking.slotId === slotId)
export const bookedCount = (slotId: string) => bookingsOfSlot(slotId).length
export const slotStarted = (slot: DbInterviewSlot, now = Date.now()) => now >= Date.parse(slot.startsAt)
export const isFinalized = (recruitment: DbRecruitment) => ['RESULTS', 'CLOSED'].includes(recruitmentStatusOf(recruitment))

/** Ca đơn đã chọn ở một vòng, chỉ tính ca chưa hủy. */
export function bookingOf(applicationId: string, roundId: string) {
  const booking = db.interviewBookings.find((candidate) => candidate.applicationId === applicationId && candidate.roundId === roundId)
  const slot = booking && db.interviewSlots.find((candidate) => candidate.id === booking.slotId && candidate.status === 'ACTIVE')
  return booking && slot ? { booking, slot } : null
}

function toBookingRef(slot: DbInterviewSlot): InterviewBookingRef {
  return { roundId: slot.roundId, roundName: roundName(recruitmentOfSlot(slot), slot.roundId), slotId: slot.id, startsAt: slot.startsAt, endsAt: slot.endsAt, location: slot.location }
}

/** Ca đã chọn của một đơn ở mọi vòng, theo giờ bắt đầu. */
export function interviewsOf(application: DbApplication): InterviewBookingRef[] {
  return db.interviewBookings
    .filter((booking) => booking.applicationId === application.id)
    .flatMap((booking) => {
      const slot = db.interviewSlots.find((candidate) => candidate.id === booking.slotId && candidate.status === 'ACTIVE')
      return slot ? [toBookingRef(slot)] : []
    })
    .toSorted((a, b) => a.startsAt.localeCompare(b.startsAt))
}

export function toInterviewSlot(slot: DbInterviewSlot): InterviewSlot {
  const recruitment = recruitmentOfSlot(slot)
  const editable = slot.status === 'ACTIVE' && !isFinalized(recruitment)
  return {
    id: slot.id,
    roundId: slot.roundId,
    roundName: roundName(recruitment, slot.roundId),
    startsAt: slot.startsAt,
    endsAt: slot.endsAt,
    location: slot.location,
    capacity: slot.capacity,
    booked: bookedCount(slot.id),
    judges: slot.judgeIds.map(personRef),
    status: slot.status,
    bookings: bookingsOfSlot(slot.id)
      .map((booking) => {
        const application = db.applications.find((candidate) => candidate.id === booking.applicationId)
        return { applicationId: booking.applicationId, applicant: personRef(application?.userId ?? ''), bookedAt: booking.bookedAt }
      })
      .toSorted((a, b) => a.applicant.fullName.localeCompare(b.applicant.fullName, 'vi')),
    allowedActions: editable ? (slotStarted(slot) ? ['CANCEL'] : ['EDIT', 'CANCEL']) : [],
    version: slot.version,
  }
}

const activeSlotsOf = (recruitmentId: string, roundId: string) =>
  db.interviewSlots.filter((slot) => slot.recruitmentId === recruitmentId && slot.roundId === roundId && slot.status === 'ACTIVE').toSorted((a, b) => a.startsAt.localeCompare(b.startsAt))

/** Lý do ứng viên chưa chọn hoặc đổi được ca; null là được. */
export function bookingBlocker(application: DbApplication, recruitment: DbRecruitment): { code: string; message: string } | null {
  if (isClubDissolved(recruitment.clubId)) return { code: 'CLUB_DISSOLVED', message: 'CLB đã giải thể nên không chọn ca được nữa.' }
  if (isFinalized(recruitment)) return { code: 'RECRUITMENT_FINALIZED', message: 'Đợt tuyển đã chốt kết quả.' }
  const roundId = currentRoundOf(application, recruitment)
  if (!roundId) return { code: 'NOT_IN_ROUND', message: 'Đơn không còn ở vòng nào đang xét.' }
  const mine = bookingOf(application.id, roundId)
  if (mine && slotStarted(mine.slot)) return { code: 'BOOKING_LOCKED', message: 'Ca của bạn đã bắt đầu nên không đổi được nữa.' }
  return null
}

export function myInterviewOf(application: DbApplication): MyInterview {
  const recruitment = db.recruitments.find((candidate) => candidate.id === application.recruitmentId) as DbRecruitment
  const roundId = currentRoundOf(application, recruitment)
  const mine = roundId ? bookingOf(application.id, roundId) : null
  const blocker = bookingBlocker(application, recruitment)
  const slots: InterviewSlotOption[] = roundId
    ? activeSlotsOf(recruitment.id, roundId).map((slot) => {
        const seatsLeft = Math.max(slot.capacity - bookedCount(slot.id), 0)
        return { id: slot.id, startsAt: slot.startsAt, endsAt: slot.endsAt, location: slot.location, seatsLeft, full: seatsLeft === 0, started: slotStarted(slot), mine: mine?.slot.id === slot.id }
      })
    : []
  return {
    applicationId: application.id,
    round: roundId ? { id: roundId, name: roundName(recruitment, roundId) } : null,
    slots,
    booking: mine ? toBookingRef(mine.slot) : null,
    canChange: blocker === null && slots.length > 0,
    blocker: slots.length === 0 && !mine ? null : (blocker?.message ?? null),
  }
}

/** Ca đã chọn ở vòng đơn đang xét, để hiện trên thẻ đơn của tôi. */
export function currentInterviewOf(application: DbApplication): InterviewBookingRef | null {
  const roundId = currentRoundOf(application)
  const mine = roundId ? bookingOf(application.id, roundId) : null
  return mine ? toBookingRef(mine.slot) : null
}

export const canBookInterview = (application: DbApplication) => myInterviewOf(application).canChange

/** Bỏ mọi ca đã chọn của đơn (rút đơn); trả về số ca được nhả. */
export function releaseBookings(applicationId: string): number {
  const before = db.interviewBookings.length
  db.interviewBookings = db.interviewBookings.filter((booking) => booking.applicationId !== applicationId)
  return before - db.interviewBookings.length
}

/** Kiểm ca (400 theo ô): giờ trong tương lai, dài tối đa 8 giờ, nơi, sức chứa, giám khảo thuộc đợt. */
export function parseSlot(recruitment: DbRecruitment, body: Partial<InterviewSlotRequest>, existing?: DbInterviewSlot): { value: Omit<InterviewSlotRequest, 'roundId'>; errors: FieldError[] } {
  const errors: FieldError[] = []
  const { startsAt, endsAt } = body
  if (!isTimestamp(startsAt)) errors.push({ field: 'startsAt', message: 'Giờ bắt đầu không hợp lệ.' })
  else if (Date.parse(startsAt) !== Date.parse(existing?.startsAt ?? '') && Date.parse(startsAt) <= Date.now()) errors.push({ field: 'startsAt', message: 'Giờ bắt đầu phải sau thời điểm hiện tại.' })
  if (!isTimestamp(endsAt)) errors.push({ field: 'endsAt', message: 'Giờ kết thúc không hợp lệ.' })
  else if (isTimestamp(startsAt) && Date.parse(endsAt) <= Date.parse(startsAt)) errors.push({ field: 'endsAt', message: 'Giờ kết thúc phải sau giờ bắt đầu.' })
  else if (isTimestamp(startsAt) && Date.parse(endsAt) - Date.parse(startsAt) > INTERVIEW_MAX_HOURS * 3_600_000) errors.push({ field: 'endsAt', message: `Một ca dài tối đa ${INTERVIEW_MAX_HOURS} giờ.` })
  const location = typeof body.location === 'string' ? body.location.trim() : ''
  if (location.length < INTERVIEW_LOCATION_MIN || location.length > INTERVIEW_LOCATION_MAX) errors.push({ field: 'location', message: `Nơi phỏng vấn cần từ ${INTERVIEW_LOCATION_MIN} đến ${INTERVIEW_LOCATION_MAX} ký tự.` })
  const capacity = body.capacity
  if (typeof capacity !== 'number' || !Number.isInteger(capacity) || capacity < INTERVIEW_CAPACITY_MIN || capacity > INTERVIEW_CAPACITY_MAX) {
    errors.push({ field: 'capacity', message: `Sức chứa là số nguyên từ ${INTERVIEW_CAPACITY_MIN} đến ${INTERVIEW_CAPACITY_MAX}.` })
  }
  const judgeIds = Array.isArray(body.judgeIds) ? [...new Set(body.judgeIds.filter((id): id is string => typeof id === 'string'))] : []
  // Giám khảo đã gắn ca giữ được dù vừa bị bỏ khỏi đợt, để sửa phần khác không bị kẹt.
  if (judgeIds.some((id) => !recruitment.judgeIds.includes(id) && !existing?.judgeIds.includes(id))) errors.push({ field: 'judgeIds', message: 'Chỉ chọn giám khảo của đợt tuyển.' })
  return { value: { startsAt: String(startsAt), endsAt: String(endsAt), location, capacity: Number(capacity), judgeIds }, errors }
}

/** Ứng viên đang ở vòng của ca, chưa chọn ca nào ở vòng đó. */
export function waitingApplicantsOf(recruitment: DbRecruitment, roundId: string): string[] {
  return db.applications
    .filter((application) => application.recruitmentId === recruitment.id && currentRoundOf(application, recruitment) === roundId && !bookingOf(application.id, roundId))
    .map((application) => application.userId)
}
