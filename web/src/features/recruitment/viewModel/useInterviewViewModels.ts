import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { toast } from 'sonner'
import { ApiError, getErrorMessage, isConflict } from '@/api/apiError'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { formatTimeRange } from '@/shared/format/formatDate'
import { recruitmentRepository } from '../model/recruitmentRepository'
import type { InterviewSlot, MyApplication, RecruitmentDetail } from '../model/recruitmentTypes'
import {
  INTERVIEW_SERVER_FIELD_RENAME,
  INTERVIEW_SERVER_FIELDS,
  interviewSlotFormSchema,
  toInterviewSlotFormValues,
  toInterviewSlotRequest,
  type InterviewSlotFormValues,
} from './interviewSlotFormSchema'
import { recruitmentQueryKeys } from './recruitmentQueryKeys'

/** Nhãn chỗ của một ca phía ban chủ nhiệm. */
export function slotSeatsText(slot: Pick<InterviewSlot, 'booked' | 'capacity' | 'status'>): string {
  if (slot.status === 'CANCELLED') return 'Đã hủy'
  return slot.booked >= slot.capacity ? `Đủ chỗ (${slot.booked}/${slot.capacity})` : `Đã chọn ${slot.booked}/${slot.capacity}`
}

/** Vòng mở sẵn: vòng đầu tiên có ca, không có thì vòng đầu. */
export function defaultInterviewRound(recruitment: Pick<RecruitmentDetail, 'rounds'>, slots: Array<Pick<InterviewSlot, 'roundId'>>): string {
  return recruitment.rounds.find((round) => slots.some((slot) => slot.roundId === round.id))?.id ?? recruitment.rounds[0]?.id ?? ''
}

/** FR-REC-05: ca phỏng vấn theo vòng phía ban chủ nhiệm; tạo, sửa, hủy khi đợt chưa chốt. */
export function useInterviewSlotsViewModel(clubId: string, recruitment: RecruitmentDetail, active: boolean) {
  const queryClient = useQueryClient()
  const [selectedRound, setSelectedRound] = useState<string | null>(null)
  const [formTarget, setFormTarget] = useState<InterviewSlot | 'new' | null>(null)
  const [cancelTarget, setCancelTarget] = useState<InterviewSlot | null>(null)
  const list = useQuery({ queryKey: recruitmentQueryKeys.interviewSlots(clubId, recruitment.id), queryFn: () => recruitmentRepository.interviewSlots(clubId, recruitment.id), enabled: active })
  const slots = list.data ?? []
  const roundId = selectedRound ?? defaultInterviewRound(recruitment, slots)
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.interviewSlots(clubId, recruitment.id) }),
      queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.applications(clubId, recruitment.id) }),
    ])
  const cancel = useMutation({
    mutationFn: (slot: InterviewSlot) => recruitmentRepository.cancelInterviewSlot(clubId, recruitment.id, slot.id, slot.version),
    meta: { silentError: true },
    onSuccess: async (saved) => {
      await refresh()
      toast.success(saved.bookings.length > 0 ? 'Đã hủy ca và báo ứng viên đã chọn.' : 'Đã hủy ca.')
      setCancelTarget(null)
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      setCancelTarget(null)
      void refresh()
    },
  })
  return {
    canManage: recruitment.allowedActions.includes('MANAGE_INTERVIEWS'),
    rounds: recruitment.rounds.map((round, index) => ({ ...round, label: `Vòng ${index + 1}: ${round.name}`, count: slots.filter((slot) => slot.roundId === round.id && slot.status === 'ACTIVE').length })),
    roundId,
    roundName: recruitment.rounds.find((round) => round.id === roundId)?.name ?? '',
    setRoundId: setSelectedRound,
    rows: slots.filter((slot) => slot.roundId === roundId),
    judges: recruitment.judges,
    loading: list.isPending,
    error: list.error,
    refetch: () => void list.refetch(),
    formTarget,
    openCreate: () => setFormTarget('new'),
    openEdit: (slot: InterviewSlot) => setFormTarget(slot),
    closeForm: () => setFormTarget(null),
    cancelTarget,
    askCancel: setCancelTarget,
    closeCancel: () => !cancel.isPending && setCancelTarget(null),
    confirmCancel: () => cancelTarget && cancel.mutate(cancelTarget),
    cancelPending: cancel.isPending,
    timeText: (slot: InterviewSlot) => formatTimeRange(slot.startsAt, slot.endsAt),
  }
}

export type InterviewSlotsViewModel = ReturnType<typeof useInterviewSlotsViewModel>

/** FR-REC-05: tạo hoặc sửa một ca; lỗi 422 (đủ người, đã bắt đầu, đã hủy) và 409 báo rồi đóng để tải lại. */
export function useInterviewSlotFormViewModel(clubId: string, recruitment: RecruitmentDetail, roundId: string, open: boolean, editing: InterviewSlot | null, onDone: () => void) {
  const queryClient = useQueryClient()
  const form = useForm<InterviewSlotFormValues>({ resolver: zodResolver(interviewSlotFormSchema), defaultValues: toInterviewSlotFormValues(editing) })
  const [wasOpen, setWasOpen] = useState(false)
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.interviewSlots(clubId, recruitment.id) }),
      queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.applications(clubId, recruitment.id) }),
    ])
  const mutation = useMutation({
    mutationFn: (values: InterviewSlotFormValues) => {
      const request = toInterviewSlotRequest(values)
      return editing
        ? recruitmentRepository.updateInterviewSlot(clubId, recruitment.id, editing.id, { ...request, version: editing.version })
        : recruitmentRepository.createInterviewSlot(clubId, recruitment.id, { ...request, roundId })
    },
    meta: { silentError: true },
    onSuccess: async () => {
      await refresh()
      toast.success(editing ? 'Đã lưu ca phỏng vấn.' : 'Đã thêm ca và báo ứng viên đang ở vòng này.')
      onDone()
    },
    onError: (error) => {
      if (isConflict(error) || (error instanceof ApiError && (error.status === 422 || error.status === 404))) {
        toast.error(getErrorMessage(error))
        void refresh()
        onDone()
        return
      }
      applyServerFieldErrors(error, form.setError, INTERVIEW_SERVER_FIELDS, INTERVIEW_SERVER_FIELD_RENAME)
    },
  })
  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) {
      form.reset(toInterviewSlotFormValues(editing))
      mutation.reset()
    }
  }
  const error = mutation.error
  return {
    form,
    editing: editing !== null,
    submit: form.handleSubmit((values) => mutation.mutate(values)),
    pending: mutation.isPending,
    errorMessage: error instanceof ApiError && error.fieldErrors.length > 0 ? null : error ? getErrorMessage(error) : null,
  }
}

/** FR-REC-05: ứng viên chọn, đổi hoặc bỏ ca của vòng đơn đang xét. */
export function useMyInterviewViewModel(recruitmentId: string, application: MyApplication) {
  const queryClient = useQueryClient()
  const shown = application.allowedActions.includes('BOOK_INTERVIEW') || application.interview !== null
  const query = useQuery({ queryKey: recruitmentQueryKeys.myInterview(recruitmentId), queryFn: () => recruitmentRepository.myInterview(recruitmentId), enabled: shown })
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.myInterview(recruitmentId) }),
      queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.public(recruitmentId) }),
      queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.mine }),
    ])
  const book = useMutation({
    mutationFn: (slotId: string) => recruitmentRepository.bookInterview(application.id, slotId),
    meta: { silentError: true },
    onSuccess: async (saved) => {
      queryClient.setQueryData(recruitmentQueryKeys.myInterview(recruitmentId), saved)
      await refresh()
      toast.success(saved.booking ? `Đã chọn ca ${formatTimeRange(saved.booking.startsAt, saved.booking.endsAt)}.` : 'Đã chọn ca.')
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      void refresh()
    },
  })
  const cancel = useMutation({
    mutationFn: () => recruitmentRepository.cancelInterviewBooking(application.id),
    meta: { silentError: true },
    onSuccess: async (saved) => {
      queryClient.setQueryData(recruitmentQueryKeys.myInterview(recruitmentId), saved)
      await refresh()
      toast.success('Đã bỏ chọn ca.')
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      void refresh()
    },
  })
  return {
    shown,
    interview: query.data ?? null,
    loading: shown && query.isPending,
    error: query.error,
    refetch: () => void query.refetch(),
    book: (slotId: string) => book.mutate(slotId),
    bookingSlotId: book.isPending ? (book.variables ?? null) : null,
    cancel: () => cancel.mutate(),
    pending: book.isPending || cancel.isPending,
    cancelPending: cancel.isPending,
  }
}
