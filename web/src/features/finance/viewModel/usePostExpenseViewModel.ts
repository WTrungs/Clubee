import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useRef, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { toast } from 'sonner'
import { ApiError, getErrorMessage, isConflict, isForbidden } from '@/api/apiError'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { formatDate, parseVnDate, toVnDateKey } from '@/shared/format/formatDate'
import { formatMoney, formatMoneyInput, parseMoney } from '@/shared/format/formatMoney'
import { financeRepository } from '../model/financeRepository'
import type { TransactionDetail } from '../model/financeTypes'
import { financeQueryKeys } from './financeQueryKeys'
import { missingReceipt, postExpenseSchema, postingOutcome, type PostExpenseValues } from './financeSchemas'
import { uploadVouchers } from './uploadVouchers'

const SERVER_FIELDS = ['actualAmount', 'note'] as const
const SERVER_RENAME = { spentOn: 'spentDate' } as const

export function usePostExpenseViewModel(clubId: string, transaction: TransactionDetail, onDone: () => void, onConflict: () => void) {
  const queryClient = useQueryClient()
  const [openedAt] = useState(() => new Date())
  const schema = useMemo(() => postExpenseSchema(toVnDateKey(openedAt), toVnDateKey(new Date(transaction.createdAt))), [openedAt, transaction.createdAt])
  const form = useForm<PostExpenseValues>({
    resolver: zodResolver(schema),
    defaultValues: { actualAmount: formatMoneyInput(String(transaction.amount)), spentDate: formatDate(openedAt), note: '' },
  })
  const [files, setFiles] = useState<File[]>([])
  const uploaded = useRef(new Map<File, string>())
  const [attempted, setAttempted] = useState(false)
  const fund = useQuery({
    queryKey: financeQueryKeys.fund(clubId, transaction.fundId),
    queryFn: () => financeRepository.fund(clubId, transaction.fundId),
    staleTime: 0,
  })
  const threshold = fund.data?.receiptThreshold ?? null
  const actualText = useWatch({ control: form.control, name: 'actualAmount' }) ?? ''
  const actual = parseMoney(actualText)
  const outcome = actual !== null && actual > 0 ? postingOutcome(transaction.amount, actual) : null
  const existingReceipts = transaction.receipts.length
  const receiptMissing = (text: string) => transaction.supplementOf === null && threshold !== null && missingReceipt(text, threshold, files.length + existingReceipts)

  const mutation = useMutation({
    mutationFn: async (values: PostExpenseValues) => {
      const receiptIds = await uploadVouchers(clubId, files, uploaded.current)
      return financeRepository.transition(clubId, transaction.id, {
        action: 'POST',
        version: transaction.version,
        actualAmount: parseMoney(values.actualAmount) ?? 0,
        spentOn: parseVnDate(values.spentDate) ?? '',
        receiptIds,
        note: values.note.trim() || null,
      })
    },
    meta: { silentError: true },
    onSuccess: async (updated) => {
      queryClient.setQueriesData({ queryKey: financeQueryKeys.transactionAll(clubId, updated.id) }, updated)
      await queryClient.invalidateQueries({ queryKey: financeQueryKeys.all })
      const excess = updated.actualAmount !== null && updated.approvedAmount !== null ? updated.actualAmount - updated.approvedAmount : 0
      toast.success(excess > 0 ? `Đã ghi sổ ${formatMoney(updated.amount)}; phần vượt ${formatMoney(excess)} chờ duyệt bổ sung.` : 'Đã ghi sổ khoản chi.')
      onDone()
    },
    onError: (error) => {
      if (isConflict(error)) {
        onDone()
        onConflict()
        return
      }
      applyServerFieldErrors(error, form.setError, SERVER_FIELDS, SERVER_RENAME)
      if (isForbidden(error) || (error instanceof ApiError && error.status === 422)) void queryClient.invalidateQueries({ queryKey: financeQueryKeys.fund(clubId, transaction.fundId) })
    },
  })

  const error = mutation.error
  const serverFilesError = error instanceof ApiError ? (error.fieldErrors.find((fieldError) => fieldError.field === 'receiptIds')?.message ?? null) : null
  const fieldErrorShown = error instanceof ApiError && error.fieldErrors.some((fieldError) => ['actualAmount', 'spentOn', 'note', 'receiptIds'].includes(fieldError.field))
  return {
    form,
    approved: transaction.amount,
    proposer: transaction.proposer.fullName,
    threshold,
    receiptOnOriginal: transaction.supplementOf !== null,
    outcome,
    balance: fund.isSuccess && !fund.isFetching ? fund.data.balance : null,
    balanceError: fund.isError && !fund.isFetching ? getErrorMessage(fund.error) : null,
    retryBalance: () => void fund.refetch(),
    files,
    setFiles,
    existingReceipts: transaction.receipts,
    filesError: attempted && receiptMissing(actualText) && threshold !== null ? `Số thực chi trên ${formatMoney(threshold)} phải có hóa đơn, chứng từ.` : serverFilesError,
    submit: form.handleSubmit(
      async (values) => {
        setAttempted(true)
        if (receiptMissing(values.actualAmount)) return
        await mutation.mutateAsync(values).catch(() => undefined)
      },
      () => setAttempted(true),
    ),
    pending: form.formState.isSubmitting || mutation.isPending,
    errorMessage: error && !fieldErrorShown && !isConflict(error) ? getErrorMessage(error) : null,
  }
}

export type PostExpenseViewModel = ReturnType<typeof usePostExpenseViewModel>
