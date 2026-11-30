import type { JudgeConclusion } from '@/features/recruitment/model/recruitmentTypes'
import { vnDayAt } from '../mockTime'

/** FR-REC-06: phiếu của một giám khảo cho một đơn ở một vòng; khai quan hệ trước, rồi mới chấm. Dữ liệu tổng hợp. */
export interface DbScorecard {
  id: string
  recruitmentId: string
  applicationId: string
  roundId: string
  judgeId: string
  related: boolean
  relationNote: string
  declaredAt: string
  scores: Array<{ criterionId: string; score: number }>
  comment: string
  conclusion: JudgeConclusion | null
  submittedAt: string | null
  version: number
}

export function createScorecardSeed(): DbScorecard[] {
  return [
    {
      id: 'sc-linh-tu',
      recruitmentId: 'rec-guitar-k1',
      applicationId: 'ap-tu',
      roundId: 'rr-k1-interview',
      judgeId: 'u-linh',
      related: false,
      relationNote: '',
      declaredAt: vnDayAt(0, 9),
      scores: [
        { criterionId: 'rc-k1-music', score: 32 },
        { criterionId: 'rc-k1-attitude', score: 24 },
        { criterionId: 'rc-k1-team', score: 20 },
      ],
      comment: 'Giữ nhịp tốt, cần luyện thêm đệm hát.',
      conclusion: 'PASS',
      submittedAt: vnDayAt(0, 9),
      version: 1,
    },
    {
      id: 'sc-ha-tu',
      recruitmentId: 'rec-guitar-k1',
      applicationId: 'ap-tu',
      roundId: 'rr-k1-interview',
      judgeId: 'u-ha',
      related: true,
      relationNote: 'Bạn cùng phòng ký túc xá.',
      declaredAt: vnDayAt(0, 10),
      scores: [],
      comment: '',
      conclusion: null,
      submittedAt: null,
      version: 1,
    },
  ]
}
