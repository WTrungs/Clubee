import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { ApiError, getErrorMessage } from '@/api/apiError'
import { validateImageFile } from '@/shared/lib/validateImageFile'
import { eventRepository } from '../model/eventRepository'
import { eventQueryKeys } from './eventQueryKeys'

interface CoverUpload {
  eventId: string
  file: File
}

export function useEventCoverUpload(clubId: string, eventId: string) {
  const queryClient = useQueryClient()
  const [fileError, setFileError] = useState<{ eventId: string; message: string } | null>(null)
  const mutation = useMutation({
    mutationFn: ({ eventId: target, file }: CoverUpload) => eventRepository.uploadCover(clubId, target, file),
    meta: { silentError: true },
    onSuccess: async (saved) => {
      queryClient.setQueryData(eventQueryKeys.detail(saved.clubId, saved.id), saved)
      toast.success('Đã cập nhật ảnh bìa sự kiện.')
      await queryClient.invalidateQueries({ queryKey: eventQueryKeys.lists })
    },
    onError: async (error, { eventId: target }) => {
      if (error instanceof ApiError && (error.status === 403 || error.status === 422)) {
        await queryClient.invalidateQueries({ queryKey: eventQueryKeys.detail(clubId, target) })
      }
    },
  })
  const current = mutation.variables?.eventId === eventId
  return {
    upload: (file: File | undefined) => {
      if (!file) return
      const problem = validateImageFile(file, 'Ảnh bìa sự kiện')
      setFileError(problem ? { eventId, message: problem } : null)
      if (problem) return
      mutation.reset()
      mutation.mutate({ eventId, file })
    },
    pending: current && mutation.isPending,
    errorMessage: (fileError?.eventId === eventId ? fileError.message : null) ?? (current && mutation.error ? getErrorMessage(mutation.error) : null),
  }
}
