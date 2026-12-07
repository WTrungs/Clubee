import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { ApiError, getErrorMessage, isConflict } from '@/api/apiError'
import { REASON_MIN } from '@/shared/lib/reasonRules'
import { RELATION_NOTE_MAX, SCORECARD_COMMENT_MAX } from '@/shared/lib/recruitmentRules'
import type { Tone } from '@/shared/ui/tone'
import { recruitmentRepository } from '../model/recruitmentRepository'
import type { JudgeConclusion, JudgingRow, RecruitmentDetail, ScoreCriterion } from '../model/recruitmentTypes'
import { recruitmentQueryKeys } from './recruitmentQueryKeys'

export const CONCLUSION_DISPLAY: Record<JudgeConclusion, { label: string; tone: Tone }> = {
  PASS: { label: 'Đạt', tone: 'success' },
  CONSIDER: { label: 'Cân nhắc', tone: 'warning' },
  FAIL: { label: 'Loại', tone: 'danger' },
}

/** Điểm một tiêu chí dạng chữ; null là chưa hợp lệ. */
export function parseCriterionScore(text: string, maxScore: number): number | null {
  if (!/^\d{1,3}$/.test(text.trim())) return null
  const score = Number(text.trim())
  return score <= maxScore ? score : null
}

/** Tổng quy ra thang 0–100 như máy chủ tính; null khi còn ô chưa hợp lệ. */
export function scorePercent(scores: Array<number | null>, criteria: ScoreCriterion[]): number | null {
  if (scores.some((score) => score === null) || scores.length !== criteria.length) return null
  const max = criteria.reduce((total, criterion) => total + criterion.maxScore, 0)
  const sum = scores.reduce<number>((total, score) => total + (score ?? 0), 0)
  return max > 0 ? Math.round((sum / max) * 100) : null
}

/** Nhãn trạng thái của một đơn phía giám khảo. */
export function judgingStatus(row: Pick<JudgingRow, 'related' | 'myScorecard'>): { label: string; tone: Tone } {
  if (row.related === null) return { label: 'Chưa khai quan hệ', tone: 'neutral' }
  if (row.related) return { label: 'Có quan hệ, không chấm', tone: 'warning' }
  if (row.myScorecard?.percent !== null && row.myScorecard?.percent !== undefined) return { label: `Đã chấm ${row.myScorecard.percent}/100`, tone: 'success' }
  return { label: 'Chưa chấm', tone: 'info' }
}

/** FR-REC-06: danh sách đơn giám khảo cần chấm ở vòng hiện tại của từng đơn. */
export function useJudgingViewModel(clubId: string, recruitment: RecruitmentDetail, active: boolean) {
  const [targetId, setTargetId] = useState<string | null>(null)
  const board = useQuery({ queryKey: recruitmentQueryKeys.judging(clubId, recruitment.id), queryFn: () => recruitmentRepository.judging(clubId, recruitment.id), enabled: active })
  const rows = board.data?.rows ?? []
  return {
    criteria: board.data?.criteria ?? [],
    rows,
    loading: board.isPending,
    error: board.error,
    refetch: () => void board.refetch(),
    // Giữ mã đơn thay vì cả dòng để sheet luôn đọc dòng mới nhất sau khi khai hoặc chấm.
    target: rows.find((row) => row.application.id === targetId) ?? null,
    open: (row: JudgingRow) => setTargetId(row.application.id),
    close: () => setTargetId(null),
  }
}

/** FR-REC-06: bước 1 khai quan hệ, bước 2 chấm từng tiêu chí, nhận xét, kết luận. */
export function useScorecardFormViewModel(clubId: string, recruitmentId: string, row: JudgingRow, criteria: ScoreCriterion[], onDone: () => void) {
  const queryClient = useQueryClient()
  const card = row.myScorecard
  const [related, setRelated] = useState<boolean | null>(null)
  const [note, setNote] = useState('')
  const [scores, setScores] = useState<string[]>(() => criteria.map((criterion) => String(card?.scores.find((score) => score.criterionId === criterion.id)?.score ?? '')))
  const [comment, setComment] = useState(card?.comment ?? '')
  const [conclusion, setConclusion] = useState<JudgeConclusion | null>(card?.conclusion ?? null)
  const [touched, setTouched] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.judging(clubId, recruitmentId) })
  const onFailure = (failure: unknown) => {
    // Đơn đã có kết quả vòng (422), phiếu vừa đổi ở nơi khác (409): báo, đóng và tải lại.
    if (isConflict(failure) || (failure instanceof ApiError && failure.status === 422)) {
      toast.error(getErrorMessage(failure))
      void refresh()
      onDone()
      return
    }
    setError(failure instanceof ApiError && failure.fieldErrors.length > 0 ? failure.fieldErrors.map((fieldError) => fieldError.message).join(' ') : getErrorMessage(failure))
  }
  const declare = useMutation({
    mutationFn: () => recruitmentRepository.declareConflict(clubId, recruitmentId, row.application.id, row.roundId, { related: related === true, note: note.trim() }),
    meta: { silentError: true },
    onMutate: () => setError(null),
    onSuccess: async (saved) => {
      await refresh()
      setTouched(false)
      toast.success(saved.related ? 'Đã khai có quan hệ; bạn không chấm đơn này.' : 'Đã khai không có quan hệ. Mời chấm phiếu.')
      if (saved.related) onDone()
    },
    onError: onFailure,
  })
  const parsed = criteria.map((criterion, index) => parseCriterionScore(scores[index] ?? '', criterion.maxScore))
  const submit = useMutation({
    mutationFn: () =>
      recruitmentRepository.submitScorecard(clubId, recruitmentId, row.application.id, row.roundId, {
        scores: criteria.map((criterion, index) => ({ criterionId: criterion.id, score: parsed[index] ?? 0 })),
        comment: comment.trim(),
        conclusion: conclusion ?? 'CONSIDER',
        version: card?.submittedAt ? card.version : null,
      }),
    meta: { silentError: true },
    onMutate: () => setError(null),
    onSuccess: async (saved) => {
      await refresh()
      toast.success(`Đã lưu phiếu chấm ${row.application.applicant.fullName}: ${saved.percent ?? 0}/100.`)
      onDone()
    },
    onError: onFailure,
  })
  const noteText = note.trim()
  const declarationErrors = {
    related: touched && related === null ? 'Chọn có hoặc không có quan hệ.' : undefined,
    note: touched && related === true && noteText.length < REASON_MIN ? `Ghi rõ quan hệ, ít nhất ${REASON_MIN} ký tự.` : touched && noteText.length > RELATION_NOTE_MAX ? `Tối đa ${RELATION_NOTE_MAX} ký tự.` : undefined,
  }
  const scoreErrors = criteria.map((criterion, index) => (touched && parsed[index] === null ? `Nhập điểm nguyên từ 0 đến ${criterion.maxScore}.` : undefined))
  return {
    step: row.related === null ? ('declare' as const) : ('score' as const),
    related,
    setRelated,
    note,
    setNote,
    declarationErrors,
    submitDeclaration: () => {
      setTouched(true)
      if (related === null || (related && noteText.length < REASON_MIN) || noteText.length > RELATION_NOTE_MAX) return
      declare.mutate()
    },
    scores,
    setScore: (index: number, value: string) => setScores((current) => current.map((item, position) => (position === index ? value : item))),
    scoreErrors,
    percent: scorePercent(parsed, criteria),
    comment,
    setComment,
    commentError: comment.trim().length > SCORECARD_COMMENT_MAX ? `Tối đa ${SCORECARD_COMMENT_MAX} ký tự.` : undefined,
    conclusion,
    setConclusion,
    conclusionError: touched && conclusion === null ? 'Chọn kết luận.' : undefined,
    submitScorecard: () => {
      setTouched(true)
      if (parsed.some((score) => score === null) || conclusion === null || comment.trim().length > SCORECARD_COMMENT_MAX) return
      submit.mutate()
    },
    editing: card?.submittedAt !== null && card?.submittedAt !== undefined,
    pending: declare.isPending || submit.isPending,
    error,
  }
}

export type ScorecardFormViewModel = ReturnType<typeof useScorecardFormViewModel>

/** FR-REC-06: phiếu của một đơn ở vòng đang xét, để ban chủ nhiệm xem và điền sẵn điểm trung bình. */
export function useRoundScorecardsViewModel(clubId: string, recruitmentId: string, applicationId: string, roundId: string) {
  const query = useQuery({ queryKey: recruitmentQueryKeys.scorecards(clubId, applicationId), queryFn: () => recruitmentRepository.scorecards(clubId, recruitmentId, applicationId) })
  const round = query.data?.rounds.find((candidate) => candidate.roundId === roundId) ?? null
  return {
    loading: query.isPending,
    error: query.error,
    cards: round?.cards ?? [],
    average: round?.average ?? null,
  }
}
