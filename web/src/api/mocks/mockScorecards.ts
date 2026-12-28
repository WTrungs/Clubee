import type { FieldError } from '@/api/apiError'
import type { ApplicationScorecards, JudgingBoard, JudgingRow, JudgingRowAction, Scorecard, ScoreCriterion, ScorecardRequest } from '@/features/recruitment/model/recruitmentTypes'
import { RELATION_NOTE_MAX, SCORECARD_COMMENT_MAX } from '@/shared/lib/recruitmentRules'
import { REASON_MIN } from '@/shared/lib/reasonRules'
import { db, type DbApplication, type DbRecruitment } from './db'
import { currentRoundOf } from './mockApplications'
import { canAccessClub, personRef } from './mockMembers'
import { recruitmentStatusOf } from './mockRecruitments'
import { can } from './mockAccess'
import type { DbScorecard } from './seed/scorecardSeed'

/** Đợt không khai tiêu chí thì phiếu có một tiêu chí chung tối đa 100. */
export const GENERAL_CRITERION: ScoreCriterion = { id: 'general', name: 'Đánh giá chung', maxScore: 100 }
export const criteriaOf = (recruitment: DbRecruitment): ScoreCriterion[] => (recruitment.criteria.length > 0 ? recruitment.criteria : [GENERAL_CRITERION])

const roundName = (recruitment: DbRecruitment, roundId: string) => recruitment.rounds.find((round) => round.id === roundId)?.name ?? 'Vòng'
const recruitmentOf = (card: DbScorecard) => db.recruitments.find((recruitment) => recruitment.id === card.recruitmentId) as DbRecruitment

/** Giám khảo được phân của đợt chưa đóng, còn tư cách ở CLB. */
export const isJudgeOf = (userId: string, recruitment: DbRecruitment) =>
  recruitment.judgeIds.includes(userId) && recruitmentStatusOf(recruitment) !== 'CLOSED' && canAccessClub(userId, recruitment.clubId) && can(userId, recruitment.clubId, 'REC-01', { type: 'RECRUITMENT', id: recruitment.id })

export const judgesAnyRecruitment = (userId: string, clubId: string) => db.recruitments.some((recruitment) => recruitment.clubId === clubId && isJudgeOf(userId, recruitment))

/** Bộ tiêu chí khóa khi đợt đã có phiếu chấm điểm đầu tiên. */
export const criteriaLocked = (recruitment: DbRecruitment) => db.scorecards.some((card) => card.recruitmentId === recruitment.id && card.submittedAt !== null)

export const cardOf = (applicationId: string, roundId: string, judgeId: string) =>
  db.scorecards.find((card) => card.applicationId === applicationId && card.roundId === roundId && card.judgeId === judgeId)

/** Tổng điểm quy ra 0–100, làm tròn; null khi chưa chấm. */
export function percentOf(card: Pick<DbScorecard, 'scores' | 'submittedAt'>, criteria: ScoreCriterion[]): number | null {
  if (!card.submittedAt) return null
  const max = criteria.reduce((total, criterion) => total + criterion.maxScore, 0)
  const sum = card.scores.reduce((total, score) => total + score.score, 0)
  return max > 0 ? Math.round((sum / max) * 100) : null
}

/** Trung bình các phiếu đã chấm của đơn ở vòng, bỏ phiếu khai có quan hệ; null khi chưa có phiếu. */
export function averageScoreOf(applicationId: string, roundId: string): number | null {
  const cards = db.scorecards.filter((card) => card.applicationId === applicationId && card.roundId === roundId && !card.related && card.submittedAt)
  const recruitment = cards[0] && recruitmentOf(cards[0])
  if (!recruitment) return null
  const percents = cards.map((card) => percentOf(card, criteriaOf(recruitment))).filter((percent): percent is number => percent !== null)
  return percents.length > 0 ? Math.round(percents.reduce((total, percent) => total + percent, 0) / percents.length) : null
}

export function toScorecard(card: DbScorecard): Scorecard {
  const recruitment = recruitmentOf(card)
  const criteria = criteriaOf(recruitment)
  return {
    id: card.id,
    judge: personRef(card.judgeId),
    roundId: card.roundId,
    roundName: roundName(recruitment, card.roundId),
    related: card.related,
    relationNote: card.relationNote,
    scores: criteria.flatMap((criterion) => {
      const score = card.scores.find((candidate) => candidate.criterionId === criterion.id)
      return score ? [{ criterionId: criterion.id, criterionName: criterion.name, score: score.score, maxScore: criterion.maxScore }] : []
    }),
    percent: percentOf(card, criteria),
    comment: card.comment,
    conclusion: card.conclusion,
    submittedAt: card.submittedAt,
    version: card.version,
  }
}

export const isFinalizedRecruitment = (recruitment: DbRecruitment) => ['RESULTS', 'CLOSED'].includes(recruitmentStatusOf(recruitment))

/** Đơn đang ở một vòng của đợt, kèm khai báo và phiếu của giám khảo; không có liên hệ, MSSV. */
export function judgingBoardOf(recruitment: DbRecruitment, judgeId: string): JudgingBoard {
  const finalized = isFinalizedRecruitment(recruitment)
  const rows: JudgingRow[] = db.applications
    .filter((application) => application.recruitmentId === recruitment.id)
    .flatMap((application) => {
      const roundId = currentRoundOf(application, recruitment)
      if (!roundId) return []
      const card = cardOf(application.id, roundId, judgeId)
      const related = card ? card.related : null
      return [
        {
          application: {
            id: application.id,
            applicant: personRef(application.userId),
            choices: application.choices.map((id) => ({ departmentId: id, departmentName: db.departments.find((department) => department.id === id)?.name ?? 'Ban' })),
            answers: recruitment.questions.map((question) => ({ questionId: question.id, question: question.text, text: application.answers.find((answer) => answer.questionId === question.id)?.text ?? '' })),
          },
          roundId,
          roundName: roundName(recruitment, roundId),
          related,
          myScorecard: card ? toScorecard(card) : null,
          allowedActions: (finalized ? [] : related === null ? ['DECLARE'] : related ? [] : ['SCORE']) as JudgingRowAction[],
        },
      ]
    })
    .toSorted((a, b) => recruitment.rounds.findIndex((round) => round.id === b.roundId) - recruitment.rounds.findIndex((round) => round.id === a.roundId) || a.application.applicant.fullName.localeCompare(b.application.applicant.fullName, 'vi'))
  return { criteria: criteriaOf(recruitment), rows }
}

/** Phiếu theo vòng của đơn; `viewerJudgeId` khác null thì chỉ phiếu của giám khảo đó. */
export function scorecardsOf(application: DbApplication, recruitment: DbRecruitment, viewerJudgeId: string | null): ApplicationScorecards {
  return {
    criteria: criteriaOf(recruitment),
    rounds: recruitment.rounds.flatMap((round) => {
      const cards = db.scorecards.filter((card) => card.applicationId === application.id && card.roundId === round.id && (viewerJudgeId === null || card.judgeId === viewerJudgeId))
      if (cards.length === 0) return []
      return [
        {
          roundId: round.id,
          roundName: round.name,
          average: viewerJudgeId === null ? averageScoreOf(application.id, round.id) : null,
          cards: cards.toSorted((a, b) => personRef(a.judgeId).fullName.localeCompare(personRef(b.judgeId).fullName, 'vi')).map(toScorecard),
        },
      ]
    }),
  }
}

/** Kiểm phiếu (400 theo ô): đủ mọi tiêu chí, điểm nguyên 0..tối đa, nhận xét, kết luận. */
export function parseScorecard(recruitment: DbRecruitment, body: Partial<ScorecardRequest>): { value: Pick<DbScorecard, 'scores' | 'comment' | 'conclusion'>; errors: FieldError[] } {
  const errors: FieldError[] = []
  const sent = Array.isArray(body.scores) ? body.scores : []
  const scores = criteriaOf(recruitment).map((criterion, index) => {
    const score = sent.find((candidate) => candidate?.criterionId === criterion.id)?.score
    if (typeof score !== 'number' || !Number.isInteger(score) || score < 0 || score > criterion.maxScore) {
      errors.push({ field: `scores[${index}].score`, message: `Điểm ${criterion.name} là số nguyên từ 0 đến ${criterion.maxScore}.` })
    }
    return { criterionId: criterion.id, score: typeof score === 'number' ? score : 0 }
  })
  const comment = typeof body.comment === 'string' ? body.comment.trim() : ''
  if (comment.length > SCORECARD_COMMENT_MAX) errors.push({ field: 'comment', message: `Nhận xét tối đa ${SCORECARD_COMMENT_MAX} ký tự.` })
  if (body.conclusion !== 'PASS' && body.conclusion !== 'CONSIDER' && body.conclusion !== 'FAIL') errors.push({ field: 'conclusion', message: 'Chọn kết luận.' })
  return { value: { scores, comment, conclusion: body.conclusion ?? null }, errors }
}

/** Khai có quan hệ thì bắt buộc ghi rõ quan hệ. */
export function relationNoteError(related: unknown, note: string): FieldError | null {
  if (typeof related !== 'boolean') return { field: 'related', message: 'Chọn có hoặc không có quan hệ với ứng viên.' }
  if (note.length > RELATION_NOTE_MAX) return { field: 'note', message: `Ghi chú tối đa ${RELATION_NOTE_MAX} ký tự.` }
  if (related && note.length < REASON_MIN) return { field: 'note', message: `Ghi rõ quan hệ, ít nhất ${REASON_MIN} ký tự.` }
  return null
}
