import { zodResolver } from '@hookform/resolvers/zod'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { toast } from 'sonner'
import { z } from 'zod'
import { getErrorMessage, isConflict } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { formatDate, parseVnDate } from '@/shared/format/formatDate'
import { LOAN_MAX_DAYS } from '@/shared/lib/assetRules'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { assetRepository } from '../model/assetRepository'
import type { AssetDetail, AssetLoan, AssetLoanStatus, IncidentResolution, LoanQuery } from '../model/assetTypes'
import { parseQuantity } from './assetFormSchema'
import { assetQueryKeys } from './assetQueryKeys'
import { uploadPhotos } from './useAssetIncidentViewModels'
import { useUrlParam } from './useAssetViewModels'

const DAY_MS = 86_400_000
const reasonText = z.string().trim().min(REASON_MIN, `Cần ít nhất ${REASON_MIN} ký tự.`).max(REASON_MAX, `Tối đa ${REASON_MAX} ký tự.`)

export const loanRequestSchema = z
  .object({
    quantity: z.string(),
    purpose: reasonText,
    borrowDate: z.string(),
    dueDate: z.string(),
    available: z.number(),
  })
  .superRefine((values, context) => {
    const quantity = parseQuantity(values.quantity)
    if (quantity === null || quantity < 1) context.addIssue({ code: 'custom', path: ['quantity'], message: 'Số chiếc mượn ít nhất là 1.' })
    else if (quantity > values.available) context.addIssue({ code: 'custom', path: ['quantity'], message: `Chỉ còn ${values.available} chiếc mượn được.` })
    const borrowOn = parseVnDate(values.borrowDate)
    const dueOn = parseVnDate(values.dueDate)
    const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' })
    if (!borrowOn || borrowOn < today) context.addIssue({ code: 'custom', path: ['borrowDate'], message: 'Nhập ngày dd/mm/yyyy, từ hôm nay trở đi.' })
    if (!dueOn) context.addIssue({ code: 'custom', path: ['dueDate'], message: 'Nhập ngày dd/mm/yyyy.' })
    else if (borrowOn && (dueOn < borrowOn || Date.parse(dueOn) - Date.parse(borrowOn) > LOAN_MAX_DAYS * DAY_MS)) {
      context.addIssue({ code: 'custom', path: ['dueDate'], message: `Hạn trả không trước ngày mượn và không quá ${LOAN_MAX_DAYS} ngày.` })
    }
  })

export type LoanRequestValues = z.infer<typeof loanRequestSchema>

export const defaultLoanRequest = (available: number, now = Date.now()): LoanRequestValues => ({
  quantity: '1',
  purpose: '',
  borrowDate: formatDate(new Date(now)),
  dueDate: formatDate(new Date(now + 7 * DAY_MS)),
  available,
})

/** FR-AST-02: thành viên xin mượn; số chiếc không vượt số mượn được (BR-AST-01). */
export function useLoanRequestViewModel(asset: AssetDetail | null, open: boolean, onDone: () => void) {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const form = useForm<LoanRequestValues>({ resolver: zodResolver(loanRequestSchema), defaultValues: defaultLoanRequest(0) })
  const [wasOpen, setWasOpen] = useState(open)
  const mutation = useMutation({
    mutationFn: (values: LoanRequestValues) =>
      assetRepository.requestLoan(clubId, asset?.id ?? '', {
        quantity: parseQuantity(values.quantity) ?? 0,
        purpose: values.purpose.trim(),
        borrowOn: parseVnDate(values.borrowDate) ?? '',
        dueOn: parseVnDate(values.dueDate) ?? '',
      }),
    meta: { silentError: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
      toast.success('Đã gửi yêu cầu mượn. Người quản lý tài sản sẽ duyệt và giao.')
      onDone()
    },
    onError: (error) => {
      applyServerFieldErrors(error, form.setError, ['quantity', 'purpose'], { borrowOn: 'borrowDate', dueOn: 'dueDate' })
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
    },
  })
  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) {
      form.reset(defaultLoanRequest(asset?.available ?? 0))
      mutation.reset()
    }
  }
  return {
    form,
    submit: form.handleSubmit((values) => mutation.mutate(values)),
    pending: mutation.isPending,
    errorMessage: mutation.error ? getErrorMessage(mutation.error) : null,
  }
}

/** FR-AST-03: lượt mượn; người quản lý thấy mọi lượt, người khác chỉ lượt của mình. */
export function useAssetLoansViewModel(active: boolean) {
  const { clubId, club } = useCurrentClub()
  const canManage = club.allowedActions.includes('MANAGE_ASSETS')
  const [status, setStatus] = useState<AssetLoanStatus | null>(null)
  const [overdue, setOverdue] = useState(false)
  const [mine, setMine] = useState(false)
  const [page, setPage] = useState(0)
  const [openedId, setOpenedId] = useUrlParam('loan')
  const query: LoanQuery = { status: status ?? undefined, overdue, mine: canManage ? mine : true, page }
  const list = useQuery({ queryKey: assetQueryKeys.loans(clubId, query), queryFn: () => assetRepository.loans(clubId, query), placeholderData: keepPreviousData, enabled: active })
  const reset = <T,>(setter: (value: T) => void) => (value: T) => {
    setter(value)
    setPage(0)
  }
  return {
    canManage,
    status,
    toggleStatus: (value: AssetLoanStatus) => reset(setStatus)(status === value ? null : value),
    overdue,
    toggleOverdue: () => reset(setOverdue)(!overdue),
    mine,
    toggleMine: () => reset(setMine)(!mine),
    filtered: status !== null || overdue || mine,
    rows: list.data?.content ?? [],
    loading: list.isPending,
    error: list.error,
    retry: () => void list.refetch(),
    page: list.data?.page ?? 0,
    totalPages: list.data?.totalPages ?? 0,
    totalElements: list.data?.totalElements ?? 0,
    pageSize: list.data?.size ?? 20,
    setPage,
    openedId,
    open: (loanId: string) => setOpenedId(loanId),
    close: () => setOpenedId(null),
  }
}

/** Duyệt và giao, từ chối kèm lý do; lệch `version` hoặc hết chỗ thì tải lại. */
export function useLoanDetailViewModel(loanId: string | null) {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const [rejecting, setRejecting] = useState(false)
  const [returning, setReturning] = useState(false)
  const detail = useQuery({ queryKey: assetQueryKeys.loan(clubId, loanId ?? ''), queryFn: () => assetRepository.getLoan(clubId, loanId ?? ''), enabled: loanId !== null })
  const applied = (saved: AssetLoan, message: string) => {
    queryClient.setQueryData(assetQueryKeys.loan(clubId, saved.id), saved)
    void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
    toast.success(message)
  }
  const failed = (error: unknown) => {
    toast.error(getErrorMessage(error))
    void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
  }
  const approve = useMutation({
    mutationFn: (loan: AssetLoan) => assetRepository.approveLoan(clubId, loan.id, loan.version),
    meta: { silentError: true },
    onSuccess: (saved) => applied(saved, `Đã giao ${saved.quantity} ${saved.asset.name} cho ${saved.borrower.fullName}.`),
    onError: failed,
  })
  const reject = useMutation({
    mutationFn: ({ loan, reason }: { loan: AssetLoan; reason: string }) => assetRepository.rejectLoan(clubId, loan.id, reason, loan.version),
    meta: { silentError: true },
    onSuccess: (saved) => {
      setRejecting(false)
      applied(saved, 'Đã từ chối yêu cầu mượn.')
    },
    onError: failed,
  })
  const loan = detail.data ?? null
  return {
    loan,
    loading: detail.isPending && loanId !== null,
    error: detail.error,
    retry: () => void detail.refetch(),
    canApprove: loan?.allowedActions.includes('APPROVE') ?? false,
    canReject: loan?.allowedActions.includes('REJECT') ?? false,
    canReceive: loan?.allowedActions.includes('RECEIVE_RETURN') ?? false,
    approve: () => loan && approve.mutate(loan),
    approving: approve.isPending,
    rejecting,
    setRejecting,
    reject: (reason: string) => loan && reject.mutate({ loan, reason }),
    rejectPending: reject.isPending,
    returning,
    setReturning,
    applied,
  }
}

export const returnLoanSchema = z
  .object({ good: z.string(), damaged: z.string(), lost: z.string(), note: z.string(), resolution: z.string(), resolutionNote: z.string().max(REASON_MAX, `Tối đa ${REASON_MAX} ký tự.`), quantity: z.number() })
  .superRefine((values, context) => {
    const counts = [values.good, values.damaged, values.lost].map(parseQuantity)
    if (counts.some((count) => count === null) || counts.reduce<number>((sum, count) => sum + (count ?? 0), 0) !== values.quantity) {
      context.addIssue({ code: 'custom', path: ['good'], message: `Tổng số chiếc trả phải bằng ${values.quantity}.` })
    }
    const broken = (parseQuantity(values.damaged) ?? 0) + (parseQuantity(values.lost) ?? 0)
    const note = values.note.trim()
    if (broken > 0 && (note.length < REASON_MIN || note.length > REASON_MAX)) {
      context.addIssue({ code: 'custom', path: ['note'], message: `Mô tả chiếc hỏng, mất từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` })
    }
    if (broken > 0 && values.resolution === '') context.addIssue({ code: 'custom', path: ['resolution'], message: 'Chọn hướng xử lý.' })
  })

export type ReturnLoanValues = z.infer<typeof returnLoanSchema>

const EMPTY_RETURN = { good: '0', damaged: '0', lost: '0', note: '', resolution: '', resolutionNote: '', quantity: 0 }

/** FR-AST-03, 04: nhận trả, ghi số chiếc theo tình trạng; có chiếc hỏng, mất thì thành sự cố kèm hướng xử lý, ảnh. */
export function useReturnLoanViewModel(loan: AssetLoan | null, open: boolean, onDone: (saved: AssetLoan) => void) {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const form = useForm<ReturnLoanValues>({ resolver: zodResolver(returnLoanSchema), defaultValues: EMPTY_RETURN })
  const [photos, setPhotos] = useState<File[]>([])
  const [wasOpen, setWasOpen] = useState(open)
  const mutation = useMutation({
    mutationFn: async (values: ReturnLoanValues) => {
      const damaged = parseQuantity(values.damaged) ?? 0
      const lost = parseQuantity(values.lost) ?? 0
      const broken = damaged + lost > 0
      const photoIds = broken ? await uploadPhotos(clubId, photos) : []
      return assetRepository.returnLoan(clubId, loan?.id ?? '', {
        good: parseQuantity(values.good) ?? 0,
        damaged,
        lost,
        note: values.note.trim() || null,
        incident: broken ? { resolution: values.resolution as IncidentResolution, resolutionNote: values.resolutionNote.trim() || null, photoIds } : null,
        version: loan?.version ?? 0,
      })
    },
    meta: { silentError: true },
    onSuccess: (saved) => {
      queryClient.setQueryData(assetQueryKeys.loan(clubId, saved.id), saved)
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
      toast.success('Đã nhận trả tài sản.')
      onDone(saved)
    },
    onError: (error) => {
      applyServerFieldErrors(error, form.setError, ['good', 'note'], { 'incident.resolution': 'resolution', 'incident.resolutionNote': 'resolutionNote' })
      if (isConflict(error)) void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
    },
  })
  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) {
      form.reset({ ...EMPTY_RETURN, good: String(loan?.quantity ?? 0), quantity: loan?.quantity ?? 0 })
      setPhotos([])
      mutation.reset()
    }
  }
  const [damaged, lost] = useWatch({ control: form.control, name: ['damaged', 'lost'] })
  return {
    form,
    broken: (parseQuantity(damaged ?? '0') ?? 0) + (parseQuantity(lost ?? '0') ?? 0),
    photos,
    setPhotos,
    submit: form.handleSubmit((values) => mutation.mutate(values)),
    pending: mutation.isPending,
    errorMessage: mutation.error ? getErrorMessage(mutation.error) : null,
  }
}
