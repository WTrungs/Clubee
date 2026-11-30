import { http, HttpResponse } from 'msw'
import type { ConflictDeclarationRequest, ScorecardRequest } from '@/features/recruitment/model/recruitmentTypes'
import { db, type DbScorecard } from '../db'
import { currentRoundOf } from '../mockApplications'
import { API, currentUser, networkDelay, newId, problem, writer } from '../mockHttp'
import { canAccessClub } from '../mockMembers'
import { isBoardMember } from '../mockPermissions'
import { cardOf, isFinalizedRecruitment, isJudgeOf, judgingBoardOf, parseScorecard, relationNoteError, scorecardsOf, toScorecard } from '../mockScorecards'
import { nowIso } from '../mockTime'

const notMember = () => problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
const notJudge = () => problem(403, 'Bạn không phải giám khảo của đợt tuyển này.', 'NOT_A_JUDGE')
const findRecruitment = (clubId: string, id: unknown) => db.recruitments.find((recruitment) => recruitment.id === id && recruitment.clubId === clubId)

/** Đơn và vòng mà giám khảo đang thao tác; lỗi theo thứ tự 403 → 404 → 422. */
function judgeTarget(userId: string, params: Record<string, string | readonly string[] | undefined>) {
  const clubId = String(params.clubId)
  if (!canAccessClub(userId, clubId)) return { error: notMember() }
  const recruitment = findRecruitment(clubId, params.recruitmentId)
  if (recruitment && !isJudgeOf(userId, recruitment)) return { error: notJudge() }
  const application = recruitment && db.applications.find((candidate) => candidate.id === params.applicationId && candidate.recruitmentId === recruitment.id)
  const roundId = String(params.roundId)
  if (!recruitment || !application || !recruitment.rounds.some((round) => round.id === roundId)) return { error: problem(404, 'Không tìm thấy đơn hoặc vòng.', 'APPLICATION_NOT_FOUND') }
  return { recruitment, application, roundId }
}

/** Vòng đã có kết quả hoặc đơn không còn ở vòng thì khóa khai báo và phiếu. */
function lockedProblem(target: { recruitment: Parameters<typeof isFinalizedRecruitment>[0]; application: (typeof db.applications)[number]; roundId: string }) {
  if (isFinalizedRecruitment(target.recruitment)) return problem(422, 'Đợt tuyển đã chốt kết quả.', 'RECRUITMENT_FINALIZED')
  if (target.application.roundResults.some((result) => result.roundId === target.roundId)) return problem(422, 'Ban chủ nhiệm đã ghi kết quả vòng này cho đơn nên không sửa phiếu được nữa.', 'ROUND_DECIDED')
  if (currentRoundOf(target.application, target.recruitment) !== target.roundId) return problem(422, 'Đơn không ở vòng này.', 'NOT_IN_ROUND')
  return null
}

const ROUND_PATH = `${API}/clubs/:clubId/recruitments/:recruitmentId/applications/:applicationId/rounds/:roundId`

export const scorecardHandlers = [
  http.get(`${API}/clubs/:clubId/recruitments/:recruitmentId/judging`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const recruitment = findRecruitment(clubId, params.recruitmentId)
    if (recruitment && !isJudgeOf(user.value.id, recruitment)) return notJudge()
    if (!recruitment) return problem(404, 'Không tìm thấy đợt tuyển.', 'RECRUITMENT_NOT_FOUND')
    return HttpResponse.json(judgingBoardOf(recruitment, user.value.id))
  }),

  http.put(`${ROUND_PATH}/conflict-declaration`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const target = judgeTarget(user.value.id, params)
    if ('error' in target) return target.error
    const existing = cardOf(target.application.id, target.roundId, user.value.id)
    const locked = lockedProblem(target)
    if (locked) return locked
    if (existing) return problem(422, existing.related ? 'Bạn đã khai có quan hệ với ứng viên này nên không đổi lại được.' : 'Bạn đã khai cho đơn này ở vòng này.', 'ALREADY_DECLARED')
    const body = (await request.json()) as Partial<ConflictDeclarationRequest>
    const note = typeof body.note === 'string' ? body.note.trim() : ''
    const error = relationNoteError(body.related, note)
    if (error) return problem(400, 'Khai báo chưa hợp lệ.', 'VALIDATION', [error])
    const card: DbScorecard = {
      id: newId('sc'),
      recruitmentId: target.recruitment.id,
      applicationId: target.application.id,
      roundId: target.roundId,
      judgeId: user.value.id,
      related: body.related === true,
      relationNote: note,
      declaredAt: nowIso(),
      scores: [],
      comment: '',
      conclusion: null,
      submittedAt: null,
      version: 1,
    }
    db.scorecards.push(card)
    return HttpResponse.json(toScorecard(card))
  }),

  http.put(`${ROUND_PATH}/my-scorecard`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const target = judgeTarget(user.value.id, params)
    if ('error' in target) return target.error
    const card = cardOf(target.application.id, target.roundId, user.value.id)
    const body = (await request.json()) as Partial<ScorecardRequest>
    if (card?.submittedAt && body.version !== card.version) return problem(409, 'Phiếu vừa được sửa ở nơi khác. Tải lại để xem bản mới nhất.', 'VERSION_CONFLICT')
    const locked = lockedProblem(target)
    if (locked) return locked
    if (!card) return problem(422, 'Khai quan hệ với ứng viên trước khi chấm.', 'DECLARATION_REQUIRED')
    if (card.related) return problem(422, 'Bạn đã khai có quan hệ với ứng viên nên không chấm đơn này.', 'JUDGE_CONFLICT')
    const { value, errors } = parseScorecard(target.recruitment, body)
    if (errors.length > 0) return problem(400, 'Phiếu chấm chưa hợp lệ.', 'VALIDATION', errors)
    Object.assign(card, value, { submittedAt: nowIso() })
    card.version += 1
    return HttpResponse.json(toScorecard(card))
  }),

  http.get(`${API}/clubs/:clubId/recruitments/:recruitmentId/applications/:applicationId/scorecards`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const recruitment = findRecruitment(clubId, params.recruitmentId)
    const board = isBoardMember(user.value.id, clubId)
    if (!board && !(recruitment && isJudgeOf(user.value.id, recruitment))) return problem(403, 'Chỉ ban chủ nhiệm và giám khảo của đợt xem phiếu chấm.', 'FORBIDDEN')
    const application = recruitment && db.applications.find((candidate) => candidate.id === params.applicationId && candidate.recruitmentId === recruitment.id)
    if (!recruitment || !application) return problem(404, 'Không tìm thấy đơn ứng tuyển.', 'APPLICATION_NOT_FOUND')
    return HttpResponse.json(scorecardsOf(application, recruitment, board ? null : user.value.id))
  }),
]
