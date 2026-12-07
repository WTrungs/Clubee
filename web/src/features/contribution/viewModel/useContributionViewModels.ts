import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { ApiError, getErrorMessage } from '@/api/apiError'
import type { PersonRef } from '@/api/commonTypes'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { myReportRepository } from '@/features/report/model/myReportRepository'
import type { ReportPeriodQuery } from '@/features/report/model/reportPeriodTypes'
import { useReportPeriodParams } from '@/features/report/viewModel/useReportPeriodParams'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { useFileDownload } from '@/shared/hooks/useFileDownload'
import type { ExportFormat } from '@/shared/lib/exportFormat'
import { parsePoints } from '@/shared/lib/contributionRules'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { contributionRepository } from '../model/contributionRepository'
import { contributionQueryKeys } from './contributionQueryKeys'

/** Kỳ báo cáo dùng chung cho các tab điểm; danh sách kỳ lấy theo CLB của người xem. */
export function useContributionPeriod() {
  const { clubId } = useCurrentClub()
  const periods = useQuery({ queryKey: contributionQueryKeys.periods(clubId), queryFn: () => myReportRepository.periods(clubId) })
  const params = useReportPeriodParams(periods.data)
  return { params, query: params.query, ready: params.ready, loading: periods.isPending }
}

/** FR-KPI-04: điểm của tôi trong kỳ và nguồn từng điểm. */
export function useMyContributionsViewModel(active: boolean) {
  const { clubId } = useCurrentClub()
  const period = useContributionPeriod()
  const summary = useQuery({
    queryKey: contributionQueryKeys.mine(clubId, period.query),
    queryFn: () => contributionRepository.mine(clubId, period.query),
    enabled: active && period.ready,
    placeholderData: keepPreviousData,
  })
  return { clubId, period, summary: summary.data ?? null, loading: summary.isPending, error: summary.error, retry: () => void summary.refetch() }
}

/** FR-KPI-04: ban chủ nhiệm xem tổng điểm theo người, mở từng người để xem bản ghi và điều chỉnh. */
export function useClubContributionsViewModel(active: boolean) {
  const { clubId } = useCurrentClub()
  const period = useContributionPeriod()
  const [keyword, setKeyword] = useState('')
  const [page, setPage] = useState(0)
  const [opened, setOpened] = useState<PersonRef | null>(null)
  const q = useDebouncedValue(keyword.trim())
  const query = { ...period.query, q: q || undefined, page }
  const list = useQuery({
    queryKey: contributionQueryKeys.members(clubId, query),
    queryFn: () => contributionRepository.members(clubId, query),
    enabled: active && period.ready,
    placeholderData: keepPreviousData,
  })
  const exporter = useFileDownload('diem-dong-gop')
  return {
    clubId,
    period,
    exportReport: (format: ExportFormat) => exporter.download(() => contributionRepository.exportReport(clubId, period.query, format)),
    exporting: exporter.pending,
    keyword,
    setKeyword: (value: string) => {
      setKeyword(value)
      setPage(0)
    },
    rows: list.data?.content ?? [],
    range: list.data?.range ?? null,
    loading: list.isPending,
    error: list.error,
    retry: () => void list.refetch(),
    page: list.data?.page ?? 0,
    totalPages: list.data?.totalPages ?? 0,
    totalElements: list.data?.totalElements ?? 0,
    pageSize: list.data?.size ?? 20,
    setPage,
    opened,
    open: setOpened,
    close: () => setOpened(null),
  }
}

/** FR-KPI-05: bảng xếp hạng toàn CLB theo kỳ; ban chủ nhiệm thấy nút bật, tắt khi đang tắt. */
export function useLeaderboardViewModel(active: boolean) {
  const { clubId, club } = useCurrentClub()
  const period = useContributionPeriod()
  const board = useQuery({
    queryKey: contributionQueryKeys.leaderboard(clubId, period.query),
    queryFn: () => contributionRepository.leaderboard(clubId, period.query),
    enabled: active && period.ready,
    placeholderData: keepPreviousData,
  })
  return {
    clubId,
    period,
    board: board.data ?? null,
    error: board.error,
    retry: () => void board.refetch(),
    canConfigure: club.allowedActions.includes('EDIT_CLUB'),
  }
}

export function useMemberContributionViewModel(person: PersonRef | null, period: ReportPeriodQuery) {
  const { clubId } = useCurrentClub()
  const summary = useQuery({
    queryKey: contributionQueryKeys.member(clubId, person?.id ?? '', period),
    queryFn: () => contributionRepository.member(clubId, person?.id ?? '', period),
    enabled: person !== null,
  })
  return { summary: summary.data ?? null, loading: summary.isPending && person !== null, error: summary.error, retry: () => void summary.refetch() }
}

export interface AdjustDraft {
  sign: 'PLUS' | 'MINUS'
  points: string
  reason: string
}

/** Số điểm có dấu từ nút cộng/trừ và ô số; null khi chưa hợp lệ. */
export function adjustPoints(draft: AdjustDraft): number | null {
  const value = parsePoints(draft.points)
  if (value === null || value <= 0) return null
  return draft.sign === 'PLUS' ? value : -value
}

export function adjustErrors(draft: AdjustDraft): { points?: string; reason?: string } {
  const reason = draft.reason.trim()
  return {
    ...(adjustPoints(draft) === null ? { points: 'Nhập số điểm từ 1 đến 100.' } : {}),
    ...(reason.length < REASON_MIN || reason.length > REASON_MAX ? { reason: `Lý do từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` } : {}),
  }
}

const EMPTY_DRAFT: AdjustDraft = { sign: 'PLUS', points: '', reason: '' }

/** FR-KPI-03: cộng hoặc trừ điểm, bắt buộc lý do; máy chủ ghi nhật ký. */
export function useAdjustPointsViewModel(person: PersonRef | null, open: boolean, onDone: () => void) {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const [draft, setDraft] = useState<AdjustDraft>(EMPTY_DRAFT)
  const [errors, setErrors] = useState<{ points?: string; reason?: string }>({})
  const [wasOpen, setWasOpen] = useState(open)
  const mutation = useMutation({
    mutationFn: (points: number) => contributionRepository.adjust(clubId, { userId: person?.id ?? '', points, reason: draft.reason.trim() }),
    meta: { silentError: true },
    onSuccess: (record) => {
      void queryClient.invalidateQueries({ queryKey: contributionQueryKeys.all(clubId) })
      toast.success(`Đã ${record.points > 0 ? 'cộng' : 'trừ'} ${Math.abs(record.points)} điểm cho ${record.person.fullName}.`)
      onDone()
    },
    onError: (error) => {
      if (error instanceof ApiError) setErrors(Object.fromEntries(error.fieldErrors.filter((field) => field.field === 'points' || field.field === 'reason').map((field) => [field.field, field.message])))
    },
  })
  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) {
      setDraft(EMPTY_DRAFT)
      setErrors({})
      mutation.reset()
    }
  }
  return {
    draft,
    update: (patch: Partial<AdjustDraft>) => setDraft((current) => ({ ...current, ...patch })),
    errors,
    submit: () => {
      const found = adjustErrors(draft)
      setErrors(found)
      const points = adjustPoints(draft)
      if (Object.keys(found).length === 0 && points !== null) mutation.mutate(points)
    },
    pending: mutation.isPending,
    errorMessage: mutation.error ? getErrorMessage(mutation.error) : null,
  }
}
