import { http, HttpResponse } from 'msw'
import { can, forbidden } from '../mockAccess'
import type { InterviewSlotRequest, UpdateInterviewSlotRequest } from '@/features/recruitment/model/recruitmentTypes'
import { formatDateTime } from '@/shared/format/formatDate'
import { db, type DbInterviewSlot } from '../db'
import { applicationOf, currentRoundOf } from '../mockApplications'
import { canAccessClub } from '../mockMembers'
import { API, currentUser, networkDelay, newId, problem, writer } from '../mockHttp'
import { bookingBlocker, bookingOf, bookedCount, bookingsOfSlot, isFinalized, myInterviewOf, parseSlot, slotStarted, toInterviewSlot, waitingApplicantsOf } from '../mockInterviews'
import { applicationTarget, notify } from '../mockNotifications'
import { nowIso } from '../mockTime'

const notMember = () => problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
const boardOnly = (clubId: string) => forbidden(clubId, 'REC-05', 'quản lý ca phỏng vấn')
const findRecruitment = (clubId: string, id: unknown) => db.recruitments.find((recruitment) => recruitment.id === id && recruitment.clubId === clubId)
const findSlot = (recruitmentId: string, id: unknown) => db.interviewSlots.find((slot) => slot.id === id && slot.recruitmentId === recruitmentId)
const finalizedProblem = () => problem(422, 'Đợt tuyển đã chốt kết quả nên không đổi ca phỏng vấn được nữa.', 'RECRUITMENT_FINALIZED')
const slotText = (slot: DbInterviewSlot) => `${formatDateTime(slot.startsAt)} tại ${slot.location}`
const byStart = (a: DbInterviewSlot, b: DbInterviewSlot) => Number(a.status === 'CANCELLED') - Number(b.status === 'CANCELLED') || a.startsAt.localeCompare(b.startsAt)

/** Đơn của chính người gọi; 404 khi không phải đơn của mình. */
const myApplication = (userId: string, applicationId: unknown) => db.applications.find((application) => application.id === applicationId && application.userId === userId)

export const interviewHandlers = [
  http.get(`${API}/clubs/:clubId/recruitments/:recruitmentId/interview-slots`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!can(user.value.id, clubId, 'REC-05')) return boardOnly(clubId)
    const recruitment = findRecruitment(clubId, params.recruitmentId)
    if (!recruitment) return problem(404, 'Không tìm thấy đợt tuyển.', 'RECRUITMENT_NOT_FOUND')
    const roundId = new URL(request.url).searchParams.get('roundId')
    if (roundId !== null && !recruitment.rounds.some((round) => round.id === roundId)) return problem(400, 'Vòng không hợp lệ.', 'VALIDATION')
    const rows = db.interviewSlots
      .filter((slot) => slot.recruitmentId === recruitment.id && (roundId === null || slot.roundId === roundId))
      .toSorted(byStart)
      .map(toInterviewSlot)
    return HttpResponse.json(rows)
  }),

  http.post(`${API}/clubs/:clubId/recruitments/:recruitmentId/interview-slots`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!can(user.value.id, clubId, 'REC-05')) return boardOnly(clubId)
    const recruitment = findRecruitment(clubId, params.recruitmentId)
    if (!recruitment) return problem(404, 'Không tìm thấy đợt tuyển.', 'RECRUITMENT_NOT_FOUND')
    if (isFinalized(recruitment)) return finalizedProblem()
    const body = (await request.json()) as Partial<InterviewSlotRequest>
    if (!recruitment.rounds.some((round) => round.id === body.roundId)) return problem(422, 'Vòng này không có trong đợt tuyển.', 'ROUND_NOT_FOUND')
    const { value, errors } = parseSlot(recruitment, body)
    if (errors.length > 0) return problem(400, 'Thông tin ca phỏng vấn chưa hợp lệ.', 'VALIDATION', errors)
    const slot: DbInterviewSlot = { id: newId('is'), recruitmentId: recruitment.id, clubId, roundId: String(body.roundId), ...value, status: 'ACTIVE', createdBy: user.value.id, createdAt: nowIso(), cancelledAt: null, version: 1 }
    db.interviewSlots.push(slot)
    notify(waitingApplicantsOf(recruitment, slot.roundId), {
      clubId,
      category: 'RECRUITMENT',
      title: `${recruitment.name}: đã có ca phỏng vấn`,
      body: `Ca ${slotText(slot)}. Chọn ca phù hợp ở trang đợt tuyển.`,
      target: applicationTarget(recruitment.id),
      actorId: user.value.id,
    })
    return HttpResponse.json(toInterviewSlot(slot), { status: 201 })
  }),

  http.patch(`${API}/clubs/:clubId/recruitments/:recruitmentId/interview-slots/:slotId`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!can(user.value.id, clubId, 'REC-05')) return boardOnly(clubId)
    const recruitment = findRecruitment(clubId, params.recruitmentId)
    const slot = recruitment && findSlot(recruitment.id, params.slotId)
    if (!recruitment || !slot) return problem(404, 'Không tìm thấy ca phỏng vấn.', 'SLOT_NOT_FOUND')
    const body = (await request.json()) as Partial<UpdateInterviewSlotRequest>
    if (body.version !== slot.version) return problem(409, 'Ca vừa được người khác cập nhật. Tải lại để xem thông tin mới nhất.', 'VERSION_CONFLICT')
    if (isFinalized(recruitment)) return finalizedProblem()
    if (slot.status === 'CANCELLED') return problem(422, 'Ca đã hủy.', 'SLOT_CANCELLED')
    if (slotStarted(slot)) return problem(422, 'Ca đã bắt đầu nên không sửa được nữa.', 'SLOT_STARTED')
    const booked = bookedCount(slot.id)
    if (typeof body.capacity === 'number' && body.capacity < booked) return problem(422, `Đã có ${booked} ứng viên chọn ca này nên sức chứa không nhỏ hơn ${booked}.`, 'CAPACITY_BELOW_BOOKED')
    const { value, errors } = parseSlot(recruitment, body, slot)
    if (errors.length > 0) return problem(400, 'Thông tin ca phỏng vấn chưa hợp lệ.', 'VALIDATION', errors)
    const moved = Date.parse(value.startsAt) !== Date.parse(slot.startsAt) || Date.parse(value.endsAt) !== Date.parse(slot.endsAt) || value.location !== slot.location
    Object.assign(slot, value)
    slot.version += 1
    if (moved) {
      const applicants = bookingsOfSlot(slot.id).map((booking) => db.applications.find((application) => application.id === booking.applicationId)?.userId)
      notify(applicants, { clubId, category: 'RECRUITMENT', title: `${recruitment.name}: ca phỏng vấn đổi giờ hoặc nơi`, body: `Ca của bạn nay là ${slotText(slot)}.`, target: applicationTarget(recruitment.id), actorId: user.value.id })
    }
    return HttpResponse.json(toInterviewSlot(slot))
  }),

  http.post(`${API}/clubs/:clubId/recruitments/:recruitmentId/interview-slots/:slotId/cancellation`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!can(user.value.id, clubId, 'REC-05')) return boardOnly(clubId)
    const recruitment = findRecruitment(clubId, params.recruitmentId)
    const slot = recruitment && findSlot(recruitment.id, params.slotId)
    if (!recruitment || !slot) return problem(404, 'Không tìm thấy ca phỏng vấn.', 'SLOT_NOT_FOUND')
    const body = (await request.json()) as { version?: number }
    if (body.version !== slot.version) return problem(409, 'Ca vừa được người khác cập nhật. Tải lại để xem thông tin mới nhất.', 'VERSION_CONFLICT')
    if (isFinalized(recruitment)) return finalizedProblem()
    if (slot.status === 'CANCELLED') return problem(422, 'Ca đã hủy.', 'SLOT_CANCELLED')
    const applicants = bookingsOfSlot(slot.id).map((booking) => db.applications.find((application) => application.id === booking.applicationId)?.userId)
    slot.status = 'CANCELLED'
    slot.cancelledAt = nowIso()
    slot.version += 1
    db.interviewBookings = db.interviewBookings.filter((booking) => booking.slotId !== slot.id)
    notify(applicants, {
      clubId,
      category: 'RECRUITMENT',
      title: `${recruitment.name}: ca phỏng vấn bị hủy`,
      body: `Ca ${slotText(slot)} đã hủy. Chọn lại ca khác ở trang đợt tuyển.`,
      target: applicationTarget(recruitment.id),
      actorId: user.value.id,
    })
    return HttpResponse.json(toInterviewSlot(slot))
  }),

  http.get(`${API}/recruitments/:recruitmentId/interview-slots`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const application = applicationOf(String(params.recruitmentId), user.value.id)
    if (!application) return problem(404, 'Bạn chưa có đơn ở đợt tuyển này.', 'APPLICATION_NOT_FOUND')
    return HttpResponse.json(myInterviewOf(application))
  }),

  http.put(`${API}/me/applications/:applicationId/interview-booking`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const application = myApplication(user.value.id, params.applicationId)
    if (!application) return problem(404, 'Không tìm thấy đơn của bạn.', 'APPLICATION_NOT_FOUND')
    const body = (await request.json()) as { slotId?: string }
    const slot = findSlot(application.recruitmentId, body.slotId)
    if (!slot) return problem(404, 'Không tìm thấy ca phỏng vấn.', 'SLOT_NOT_FOUND')
    const recruitment = db.recruitments.find((candidate) => candidate.id === application.recruitmentId)
    if (!recruitment) return problem(404, 'Không tìm thấy đợt tuyển.', 'RECRUITMENT_NOT_FOUND')
    const blocked = bookingBlocker(application, recruitment)
    if (blocked) return problem(422, blocked.message, blocked.code)
    if (currentRoundOf(application, recruitment) !== slot.roundId) return problem(422, 'Ca này thuộc vòng khác với vòng đơn của bạn đang xét.', 'NOT_IN_ROUND')
    if (slot.status === 'CANCELLED') return problem(422, 'Ca đã hủy. Chọn ca khác.', 'SLOT_CANCELLED')
    const mine = bookingOf(application.id, slot.roundId)
    if (mine?.slot.id === slot.id) return HttpResponse.json(myInterviewOf(application))
    if (slotStarted(slot)) return problem(422, 'Ca đã bắt đầu nên không chọn được.', 'SLOT_STARTED')
    if (bookedCount(slot.id) >= slot.capacity) return problem(422, 'Ca đã đủ chỗ. Chọn ca khác.', 'SLOT_FULL')
    db.interviewBookings = db.interviewBookings.filter((booking) => !(booking.applicationId === application.id && booking.roundId === slot.roundId))
    db.interviewBookings.push({ slotId: slot.id, applicationId: application.id, roundId: slot.roundId, bookedAt: nowIso() })
    return HttpResponse.json(myInterviewOf(application))
  }),

  http.post(`${API}/me/applications/:applicationId/interview-booking/cancellation`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const application = myApplication(user.value.id, params.applicationId)
    if (!application) return problem(404, 'Không tìm thấy đơn của bạn.', 'APPLICATION_NOT_FOUND')
    const recruitment = db.recruitments.find((candidate) => candidate.id === application.recruitmentId)
    if (!recruitment) return problem(404, 'Không tìm thấy đợt tuyển.', 'RECRUITMENT_NOT_FOUND')
    const blocked = bookingBlocker(application, recruitment)
    if (blocked) return problem(422, blocked.message, blocked.code)
    const roundId = currentRoundOf(application, recruitment)
    const mine = roundId ? bookingOf(application.id, roundId) : null
    if (!mine) return problem(422, 'Bạn chưa chọn ca nào ở vòng này.', 'NO_BOOKING')
    db.interviewBookings = db.interviewBookings.filter((booking) => booking !== mine.booking)
    return HttpResponse.json(myInterviewOf(application))
  }),
]

