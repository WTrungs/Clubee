import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { createTestWrapper, signInAs } from '@/testUtils'
import { recruitmentRepository } from '../model/recruitmentRepository'
import { judgingStatus, parseCriterionScore, scorePercent, useJudgingViewModel, useRoundScorecardsViewModel, useScorecardFormViewModel } from './useScorecardViewModels'

const criteria = [
  { id: 'a', name: 'A', maxScore: 40 },
  { id: 'b', name: 'B', maxScore: 60 },
]

describe('tính phiếu chấm (FR-REC-06)', () => {
  it('kiểm điểm từng tiêu chí và quy tổng ra thang 100', () => {
    expect(parseCriterionScore('40', 40)).toBe(40)
    expect(parseCriterionScore('41', 40)).toBeNull()
    expect(parseCriterionScore('-1', 40)).toBeNull()
    expect(parseCriterionScore('', 40)).toBeNull()
    expect(scorePercent([30, 45], criteria)).toBe(75)
    expect(scorePercent([30, null], criteria)).toBeNull()
  })

  it('nhãn trạng thái đơn phía giám khảo', () => {
    expect(judgingStatus({ related: null, myScorecard: null }).label).toBe('Chưa khai quan hệ')
    expect(judgingStatus({ related: true, myScorecard: null }).label).toBe('Có quan hệ, không chấm')
    expect(judgingStatus({ related: false, myScorecard: null }).label).toBe('Chưa chấm')
  })
})

describe('useJudgingViewModel, useScorecardFormViewModel, useRoundScorecardsViewModel', () => {
  it('khai không quan hệ rồi chấm; sheet đọc dòng mới nhất sau khi khai', async () => {
    signInAs('u-linh')
    const detail = await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')
    const { wrapper } = createTestWrapper()
    const list = renderHook(() => useJudgingViewModel('c-guitar', detail, true), { wrapper })
    await waitFor(() => expect(list.result.current.loading).toBe(false))
    const dat = list.result.current.rows.find((row) => row.application.id === 'ap-dat')
    if (!dat) throw new Error('Thiếu đơn')
    act(() => list.result.current.open(dat))
    expect(list.result.current.target?.application.id).toBe('ap-dat')

    const form = renderHook(() => useScorecardFormViewModel('c-guitar', 'rec-guitar-k1', dat, list.result.current.criteria, () => undefined), { wrapper })
    expect(form.result.current.step).toBe('declare')
    act(() => form.result.current.submitDeclaration())
    expect(form.result.current.declarationErrors.related).toBe('Chọn có hoặc không có quan hệ.')
    act(() => form.result.current.setRelated(false))
    act(() => form.result.current.submitDeclaration())
    await waitFor(() => expect(list.result.current.target?.related).toBe(false))

    const target = list.result.current.target
    if (!target) throw new Error('Thiếu dòng')
    const scoring = renderHook(() => useScorecardFormViewModel('c-guitar', 'rec-guitar-k1', target, list.result.current.criteria, () => undefined), { wrapper })
    expect(scoring.result.current.step).toBe('score')
    act(() => {
      scoring.result.current.setScore(0, '36')
      scoring.result.current.setScore(1, '27')
      scoring.result.current.setScore(2, '27')
    })
    expect(scoring.result.current.percent).toBe(90)
    act(() => scoring.result.current.submitScorecard())
    expect(scoring.result.current.conclusionError).toBe('Chọn kết luận.')
    act(() => scoring.result.current.setConclusion('PASS'))
    act(() => scoring.result.current.submitScorecard())
    await waitFor(() => expect(list.result.current.rows.find((row) => row.application.id === 'ap-dat')?.myScorecard?.percent).toBe(90))
  })

  it('ban chủ nhiệm đọc phiếu và điểm trung bình của vòng', async () => {
    signInAs('u-anh')
    const { wrapper } = createTestWrapper()
    const { result } = renderHook(() => useRoundScorecardsViewModel('c-guitar', 'rec-guitar-k1', 'ap-tu', 'rr-k1-interview'), { wrapper })
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(result.current.average).toBe(76)
    expect(result.current.cards).toHaveLength(2)
  })
})
