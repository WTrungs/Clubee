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
import type { AssetDetail, AssetLoan, AssetLoanStatus, IncidentResolution, LoanKind, LoanProgramOption, LoanQuery } from '../model/assetTypes'
import { parseQuantity } from './assetFormSchema'
import { assetQueryKeys } from './assetQueryKeys'
import { uploadPhotos } from './useAssetIncidentViewModels'
import { useUrlParam } from './useAssetViewModels'

const DAY_MS = 86_400_000
const ASSET_OPTIONS_QUERY = { size: 200 }
const vnToday = () => new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' })
const reasonText = z.string().trim().min(REASON_MIN, `Cần ít nhất ${REASON_MIN} ký tự.`).max(REASON_MAX, `Tối đa ${REASON_MAX} ký tự.`)

export const loanRequestSchema = z
  .object({
    quantity: z.string(),
    purpose: reasonText,
    borrowDate: z.string(),
    dueDate: z.string(),
    programKey: z.string(),
    good: z.number(),
  })
  .superRefine((values, context) => {
    const quantity = parseQuantity(values.quantity)
    if (quantity === null || quantity < 1) context.addIssue({ code: 'custom', path: ['quantity'], message: 'Số chiếc mượn ít nhất là 1.' })
    else if (quantity > values.good) context.addIssue({ code: 'custom', path: ['quantity'], message: `CLB chỉ có ${values.good} chiếc Tốt.` })
    const borrowOn = parseVnDate(values.borrowDate)
    const dueOn = parseVnDate(values.dueDate)
    const today = vnToday()
    if (!borrowOn || borrowOn < today) context.addIssue({ code: 'custom', path: ['borrowDate'], message: 'Nhập ngày dd/mm/yyyy, từ hôm nay trở đi.' })
    if (!dueOn) context.addIssue({ code: 'custom', path: ['dueDate'], message: 'Nhập ngày dd/mm/yyyy.' })
    else if (borrowOn && (dueOn < borrowOn || Date.parse(dueOn) - Date.parse(borrowOn) > LOAN_MAX_DAYS * DAY_MS)) {
      context.addIssue({ code: 'custom', path: ['dueDate'], message: `Hạn trả không trước ngày mượn và không quá ${LOAN_MAX_DAYS} ngày.` })
    }
  })

export type LoanRequestValues = z.infer<typeof loanRequestSchema>

export const defaultLoanRequest = (good: number, now = Date.now()): LoanRequestValues => ({
  quantity: '1',
  purpose: '',
  borrowDate: formatDate(new Date(now)),
  dueDate: formatDate(new Date(now + 7 * DAY_MS)),
  programKey: '',
  good,
})

export const programKeyOf = (program: Pick<LoanProgramOption, 'type' | 'id'>) => `${program.type}:${program.id}`

const dayToVn = (day: string) => day.split('-').toReversed().join('/')

export function programDates(program: Pick<LoanProgramOption, 'startOn' | 'endOn'>, today = vnToday()): { borrowDate: string; dueDate: string } {
  const borrowOn = program.startOn < today ? today : program.startOn
  return { borrowDate: dayToVn(borrowOn), dueDate: dayToVn(program.endOn < borrowOn ? borrowOn : program.endOn) }
}

/** FR-AST-02: thành viên xin mượn cho một chương trình của CLB hoặc việc riêng; số chiếc không vượt số chiếc Tốt (BR-AST-01). */
export function useLoanRequestViewModel(asset: AssetDetail | null, open: boolean, onDone: () => void) {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const form = useForm<LoanRequestValues>({ resolver: zodResolver(loanRequestSchema), defaultValues: defaultLoanRequest(0) })
  const [wasOpen, setWasOpen] = useState(open)
  const programs = useQuery({ queryKey: assetQueryKeys.loanPrograms(clubId), queryFn: () => assetRepository.loanPrograms(clubId), enabled: open })
  const options = programs.data ?? []
  const mutation = useMutation({
    mutationFn: (values: LoanRequestValues) => {
      const program = options.find((option) => programKeyOf(option) === values.programKey)
      return assetRepository.requestLoan(clubId, asset?.id ?? '', {
        quantity: parseQuantity(values.quantity) ?? 0,
        purpose: values.purpose.trim(),
        borrowOn: parseVnDate(values.borrowDate) ?? '',
        dueOn: parseVnDate(values.dueDate) ?? '',
        programType: program?.type ?? null,
        programId: program?.id ?? null,
      })
    },
    meta: { silentError: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
      toast.success('Đã gửi yêu cầu mượn. Người quản lý tài sản sẽ duyệt và giao.')
      onDone()
    },
    onError: (error) => {
      applyServerFieldErrors(error, form.setError, ['quantity', 'purpose'], { borrowOn: 'borrowDate', dueOn: 'dueDate', programId: 'programKey' })
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
    },
  })
  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) {
      form.reset(defaultLoanRequest(asset?.quantities.good ?? 0))
      mutation.reset()
    }
  }
  const setProgram = (key: string) => {
    form.setValue('programKey', key)
    const program = options.find((option) => programKeyOf(option) === key)
    if (!program) return
    const dates = programDates(program)
    form.setValue('borrowDate', dates.borrowDate, { shouldValidate: form.formState.isSubmitted })
    form.setValue('dueDate', dates.dueDate, { shouldValidate: form.formState.isSubmitted })
  }
  return {
    form,
    programs: options,
    programsLoading: programs.isPending && open,
    programsError: programs.error,
    retryPrograms: () => void programs.refetch(),
    programKey: useWatch({ control: form.control, name: 'programKey' }),
    setProgram,
    submit: form.handleSubmit((values) => mutation.mutate(values)),
    pending: mutation.isPending,
    errorMessage: mutation.error ? getErrorMessage(mutation.error) : null,
  }
}

/** FR-AST-03: lượt mượn; người quản lý thấy mọi lượt, người khác chỉ lượt của mình; `?loan=` tô nổi một lượt. */
export function useAssetLoansViewModel(active: boolean) {
  const { clubId, club } = useCurrentClub()
  const canManage = club.allowedActions.includes('MANAGE_ASSETS')
  const [status, setStatus] = useState<AssetLoanStatus | null>(null)
  const [overdue, setOverdue] = useState(false)
  const [mine, setMine] = useState(false)
  const [assetId, setAssetId] = useState('')
  const [kind, setKind] = useState<LoanKind | null>(null)
  const [page, setPage] = useState(0)
  const [focusedId, setFocusedId] = useUrlParam('loan')
  const query: LoanQuery = { status: status ?? undefined, overdue, mine: canManage ? mine : true, assetId: assetId || undefined, kind: kind ?? undefined, page }
  const list = useQuery({ queryKey: assetQueryKeys.loans(clubId, query), queryFn: () => assetRepository.loans(clubId, query), placeholderData: keepPreviousData, enabled: active })
  const assets = useQuery({ queryKey: assetQueryKeys.list(clubId, ASSET_OPTIONS_QUERY), queryFn: () => assetRepository.list(clubId, ASSET_OPTIONS_QUERY), enabled: active })
  const rows = list.data?.content ?? []
  const focusedInRows = focusedId !== null && rows.some((loan) => loan.id === focusedId)
  const focused = useQuery({
    queryKey: assetQueryKeys.loan(clubId, focusedId ?? ''),
    queryFn: () => assetRepository.getLoan(clubId, focusedId ?? ''),
    enabled: active && focusedId !== null && list.isSuccess && !focusedInRows,
  })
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
    assetId,
    setAssetId: reset(setAssetId),
    assetOptions: (assets.data?.content ?? []).map((asset) => ({ value: asset.id, label: asset.name })),
    kind,
    toggleKind: (value: LoanKind) => reset(setKind)(kind === value ? null : value),
    filtered: status !== null || overdue || mine || assetId !== '' || kind !== null,
    clearFilters: () => {
      setStatus(null)
      setOverdue(false)
      setMine(false)
      setAssetId('')
      setKind(null)
      setPage(0)
    },
    rows,
    loading: list.isPending,
    error: list.error,
    retry: () => void list.refetch(),
    page: list.data?.page ?? 0,
    totalPages: list.data?.totalPages ?? 0,
    totalElements: list.data?.totalElements ?? 0,
    pageSize: list.data?.size ?? 20,
    setPage,
    focusedId,
    pinned: focusedId !== null && !focusedInRows ? (focused.data ?? null) : null,
    pinnedError: focusedId !== null && !focusedInRows ? focused.error : null,
    clearFocus: () => setFocusedId(null),
  }
}

/** Duyệt và giao, từ chối, nhận trả, rút yêu cầu ngay trên thẻ; lệch `version` hoặc hết chỗ thì tải lại. */
export function useLoanActionsViewModel() {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const [rejecting, setRejecting] = useState<AssetLoan | null>(null)
  const [returning, setReturning] = useState<AssetLoan | null>(null)
  const [confirming, setConfirming] = useState<AssetLoan | null>(null)
  const [withdrawing, setWithdrawing] = useState<AssetLoan | null>(null)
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
    mutationFn: ({ loan, acknowledge }: { loan: AssetLoan; acknowledge: boolean }) => assetRepository.approveLoan(clubId, loan.id, loan.version, acknowledge),
    meta: { silentError: true },
    onSuccess: (saved) => {
      setConfirming(null)
      applied(saved, saved.awaitingPickup ? `Đã duyệt, giữ ${saved.quantity} ${saved.asset.name} cho ${saved.borrower.fullName} từ ${formatDate(saved.borrowOn)}.` : `Đã giao ${saved.quantity} ${saved.asset.name} cho ${saved.borrower.fullName}.`)
    },
    onError: (error) => {
      setConfirming(null)
      failed(error)
    },
  })
  const reject = useMutation({
    mutationFn: ({ loan, reason }: { loan: AssetLoan; reason: string }) => assetRepository.rejectLoan(clubId, loan.id, reason, loan.version),
    meta: { silentError: true },
    onSuccess: (saved) => {
      setRejecting(null)
      applied(saved, 'Đã từ chối yêu cầu mượn.')
    },
    onError: failed,
  })
  const withdraw = useMutation({
    mutationFn: (loan: AssetLoan) => assetRepository.withdrawLoan(clubId, loan.id, loan.version),
    meta: { silentError: true },
    onSuccess: (saved) => {
      setWithdrawing(null)
      applied(saved, 'Đã rút yêu cầu mượn.')
    },
    onError: (error) => {
      setWithdrawing(null)
      failed(error)
    },
  })
  return {
    approve: (loan: AssetLoan) => (loan.approveConflicts.length > 0 ? setConfirming(loan) : approve.mutate({ loan, acknowledge: false })),
    approvingId: approve.isPending ? (approve.variables?.loan.id ?? null) : null,
    confirming,
    closeConfirm: () => setConfirming(null),
    confirmApprove: () => confirming && approve.mutate({ loan: confirming, acknowledge: true }),
    confirmPending: approve.isPending && confirming !== null,
    rejecting,
    setRejecting,
    reject: (reason: string) => rejecting && reject.mutate({ loan: rejecting, reason }),
    rejectPending: reject.isPending,
    returning,
    setReturning,
    withdrawing,
    setWithdrawing,
    confirmWithdraw: () => withdrawing && withdraw.mutate(withdrawing),
    withdrawPending: withdraw.isPending,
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
