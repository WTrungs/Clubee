import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { presidencyTransferRepository } from '../model/presidencyTransferRepository'
import { presidencyTransferSchema } from './presidencyTransferSchema'

export function useRequestPresidencyTransferViewModel() {
  const { clubId, club } = useCurrentClub()
  const [open, setOpen] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: (reason: string) => presidencyTransferRepository.create(clubId, presidencyTransferSchema.parse({ reason }).reason),
    meta: { silentError: true },
    onSuccess: () => {
      setOpen(false)
      setError(null)
      toast.success('Đã gửi yêu cầu chuyển quyền chủ nhiệm. Chờ admin xử lý.')
    },
    onError: (failure) => setError(getErrorMessage(failure)),
  })
  return {
    clubName: club.name,
    allowed: club.allowedActions.includes('REQUEST_PRESIDENCY_TRANSFER'),
    open,
    setOpen: (value: boolean) => { if (!mutation.isPending) { setOpen(value); setError(null) } },
    pending: mutation.isPending,
    error,
    submit: (reason: string) => { if (!mutation.isPending) mutation.mutate(reason) },
  }
}
