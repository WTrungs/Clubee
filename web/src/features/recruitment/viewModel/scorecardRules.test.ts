import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { clubRepository } from '@/features/club/model/clubRepository'
import { signInAs } from '@/testUtils'
import { recruitmentRepository } from '../model/recruitmentRepository'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const SCREEN = 'rr-k1-screen'
const INTERVIEW = 'rr-k1-interview'
const scores = (music: number, attitude: number, team: number) => [
  { criterionId: 'rc-k1-music', score: music },
  { criterionId: 'rc-k1-attitude', score: attitude },
  { criterionId: 'rc-k1-team', score: team },
]

describe('quyền giám khảo (FR-REC-06)', () => {
  it('giám khảo mở được đợt mình chấm, chỉ có JUDGE; thành viên khác 403', async () => {
    signInAs('u-linh')
    expect((await clubRepository.getClub('c-guitar')).allowedActions).toContain('VIEW_JUDGING')
    expect((await recruitmentRepository.list('c-guitar')).content.map((row) => row.id)).toEqual(['rec-guitar-k1'])
    expect((await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')).allowedActions).toEqual(['JUDGE'])
    expect(await fail(recruitmentRepository.applications('c-guitar', 'rec-guitar-k1', {}))).toMatchObject({ status: 403 })
    signInAs('u-vy')
    expect((await clubRepository.getClub('c-guitar')).allowedActions).not.toContain('VIEW_JUDGING')
    expect(await fail(recruitmentRepository.judging('c-guitar', 'rec-guitar-k1'))).toMatchObject({ status: 403, code: 'NOT_A_JUDGE' })
  })

  it('giám khảo thấy đơn ở vòng hiện tại, không thấy liên hệ và MSSV', async () => {
    signInAs('u-linh')
    const board = await recruitmentRepository.judging('c-guitar', 'rec-guitar-k1')
    expect(board.criteria.map((criterion) => criterion.maxScore)).toEqual([40, 30, 30])
    expect(board.rows.map((row) => [row.application.id, row.roundId, row.related, row.myScorecard?.percent ?? null, row.allowedActions])).toEqual([
      ['ap-tu', INTERVIEW, false, 76, ['SCORE']],
      ['ap-dat', SCREEN, null, null, ['DECLARE']],
    ])
    expect(JSON.stringify(board)).not.toMatch(/studentId|21520099|@demo\.test/)
  })
})

describe('khai quan hệ và chấm phiếu (FR-REC-06)', () => {
  it('phải khai trước khi chấm; khai có quan hệ thì không chấm và không đổi lại được', async () => {
    signInAs('u-ha')
    expect(await fail(recruitmentRepository.submitScorecard('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { scores: scores(30, 20, 20), comment: '', conclusion: 'PASS', version: null }))).toMatchObject({
      status: 422,
      code: 'DECLARATION_REQUIRED',
    })
    expect((await fail(recruitmentRepository.declareConflict('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { related: true, note: '' })))?.fieldErrors[0]?.field).toBe('note')
    const declared = await recruitmentRepository.declareConflict('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { related: true, note: 'Anh em họ.' })
    expect(declared).toMatchObject({ related: true, percent: null })
    expect(await fail(recruitmentRepository.declareConflict('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { related: false, note: '' }))).toMatchObject({ status: 422, code: 'ALREADY_DECLARED' })
    expect(await fail(recruitmentRepository.submitScorecard('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { scores: scores(30, 20, 20), comment: '', conclusion: 'PASS', version: null }))).toMatchObject({
      status: 422,
      code: 'JUDGE_CONFLICT',
    })
    expect(await fail(recruitmentRepository.submitScorecard('c-guitar', 'rec-guitar-k1', 'ap-tu', INTERVIEW, { scores: scores(30, 20, 20), comment: '', conclusion: 'PASS', version: null }))).toMatchObject({
      code: 'JUDGE_CONFLICT',
    })
  })

  it('chấm kiểm điểm tối đa, quy ra 0–100; sửa cần version; khóa khi ban chủ nhiệm ghi kết quả vòng', async () => {
    signInAs('u-linh')
    await recruitmentRepository.declareConflict('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { related: false, note: '' })
    const invalid = await fail(recruitmentRepository.submitScorecard('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { scores: scores(41, 20, 20), comment: '', conclusion: 'PASS', version: null }))
    expect(invalid?.fieldErrors.map((error) => error.field)).toEqual(['scores[0].score'])
    const saved = await recruitmentRepository.submitScorecard('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { scores: scores(36, 27, 27), comment: 'Rất chắc nhịp.', conclusion: 'PASS', version: null })
    expect(saved).toMatchObject({ percent: 90, conclusion: 'PASS', version: 2 })
    expect(await fail(recruitmentRepository.submitScorecard('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { scores: scores(30, 27, 27), comment: '', conclusion: 'PASS', version: 1 }))).toMatchObject({ status: 409 })

    signInAs('u-anh')
    const detail = await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')
    expect(detail.criteriaLocked).toBe(true)
    expect(await fail(recruitmentRepository.update('c-guitar', 'rec-guitar-k1', { criteria: [], version: detail.version }))).toMatchObject({ status: 422, code: 'CRITERIA_IN_USE' })
    const cards = await recruitmentRepository.scorecards('c-guitar', 'rec-guitar-k1', 'ap-dat')
    expect(cards.rounds).toMatchObject([{ roundId: SCREEN, average: 90, cards: [{ judge: { id: 'u-linh' }, percent: 90 }] }])
    const dat = db.applications.find((application) => application.id === 'ap-dat')
    await recruitmentRepository.reviewRound('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { result: 'PASS', score: 90, note: '', version: dat?.version ?? 0 })

    signInAs('u-linh')
    expect(await fail(recruitmentRepository.submitScorecard('c-guitar', 'rec-guitar-k1', 'ap-dat', SCREEN, { scores: scores(30, 27, 27), comment: '', conclusion: 'PASS', version: saved.version }))).toMatchObject({
      status: 422,
      code: 'ROUND_DECIDED',
    })
  })

  it('trung bình bỏ phiếu có quan hệ; giám khảo chỉ thấy phiếu của mình', async () => {
    signInAs('u-anh')
    const board = await recruitmentRepository.scorecards('c-guitar', 'rec-guitar-k1', 'ap-tu')
    expect(board.rounds).toMatchObject([{ roundId: INTERVIEW, average: 76 }])
    expect(board.rounds[0]?.cards.map((card) => [card.judge.id, card.related, card.percent])).toEqual([
      ['u-linh', false, 76],
      ['u-ha', true, null],
    ])
    signInAs('u-ha')
    const own = await recruitmentRepository.scorecards('c-guitar', 'rec-guitar-k1', 'ap-tu')
    expect(own.rounds[0]?.cards.map((card) => card.judge.id)).toEqual(['u-ha'])
    expect(own.rounds[0]?.average).toBeNull()
  })

  it('đợt không khai tiêu chí thì chấm một mục Đánh giá chung tối đa 100; tiêu chí sửa được khi chưa có phiếu', async () => {
    const recruitment = db.recruitments.find((candidate) => candidate.id === 'rec-guitar-k1')
    if (!recruitment) throw new Error('Thiếu đợt')
    db.scorecards = []
    signInAs('u-anh')
    const detail = await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')
    expect(detail.criteriaLocked).toBe(false)
    const cleared = await recruitmentRepository.update('c-guitar', 'rec-guitar-k1', { criteria: [], version: detail.version })
    expect(cleared.criteria).toEqual([])
    signInAs('u-linh')
    expect((await recruitmentRepository.judging('c-guitar', 'rec-guitar-k1')).criteria).toEqual([{ id: 'general', name: 'Đánh giá chung', maxScore: 100 }])
    await recruitmentRepository.declareConflict('c-guitar', 'rec-guitar-k1', 'ap-tu', INTERVIEW, { related: false, note: '' })
    expect(await recruitmentRepository.submitScorecard('c-guitar', 'rec-guitar-k1', 'ap-tu', INTERVIEW, { scores: [{ criterionId: 'general', score: 68 }], comment: '', conclusion: 'CONSIDER', version: null })).toMatchObject({ percent: 68 })
  })
})
