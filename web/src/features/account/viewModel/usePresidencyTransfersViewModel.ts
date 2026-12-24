import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { isConflict } from '@/api/apiError'
import { useClampPage } from '@/shared/hooks/useClampPage'
import { presidencyTransferRepository } from '../model/presidencyTransferRepository'
import type { PresidencyTransferRequest } from '../model/presidencyTransferTypes'
import { presidencyTransferQueryKeys as keys } from './presidencyTransferSchema'

export function usePresidencyTransfersViewModel() {
  const client = useQueryClient()
  const [keyword, setKeyword] = useState('')
  const [page, setPage] = useState(0)
  const [request, setRequest] = useState<PresidencyTransferRequest | null>(null)
  const [candidateId, setCandidateId] = useState('')
  const [confirming, setConfirming] = useState(false)
  const [conflict, setConflict] = useState(false)
  const list = useQuery({ queryKey: keys.list, queryFn: presidencyTransferRepository.list })
  const candidates = useQuery({ queryKey: keys.candidates(request?.id ?? ''), queryFn: () => presidencyTransferRepository.candidates(request?.id ?? ''), enabled: request !== null, staleTime: 0 })
  const rows = (list.data ?? []).filter((item) => [item.id, item.clubId, item.requestedBy, item.reason].some((value) => value.toLowerCase().includes(keyword.trim().toLowerCase())))
  const size = rows.length > 50 ? 20 : 50
  const totalPages = Math.ceil(rows.length / size)
  useClampPage(page, totalPages, setPage)
  const refresh = () => client.invalidateQueries({ queryKey: keys.list })
  const complete = useMutation({
    mutationFn: ({ id, accountId }: { id: string; accountId: string }) => presidencyTransferRepository.complete(id, accountId),
    meta: { silentError: true },
    onSuccess: async () => {
      setRequest(null)
      setConfirming(false)
      setCandidateId('')
      await refresh()
      toast.success('Đã chuyển quyền chủ nhiệm và thông báo tới toàn CLB.')
    },
    onError: (error) => { setConfirming(false); setConflict(isConflict(error)) },
  })
  const candidate = candidates.data?.find((item) => item.accountId === candidateId)
  return {
    rows: rows.slice(page * size, (page + 1) * size), loading: list.isPending, error: list.error,
    refetch: () => void list.refetch(), keyword, setKeyword: (value: string) => { setKeyword(value); setPage(0) }, page, totalPages, setPage,
    request, open: (value: PresidencyTransferRequest) => { setRequest(value); setCandidateId(''); setConflict(false); complete.reset() },
    close: () => { if (!complete.isPending) { setRequest(null); setConfirming(false) } },
    candidates: candidates.data ?? [], candidatesLoading: candidates.isPending, candidatesError: candidates.error,
    retryCandidates: () => void candidates.refetch(), candidateId, setCandidateId, candidate,
    confirming, setConfirming, pending: complete.isPending, processingError: complete.error, conflict,
    reload: () => { setConflict(false); setCandidateId(''); complete.reset(); void refresh(); if (request) void candidates.refetch() },
    submit: () => { if (request && candidate && !complete.isPending && !conflict) complete.mutate({ id: request.id, accountId: candidate.accountId }) },
  }
}
