import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { ApiError, getErrorMessage } from '@/api/apiError'
import { taskRepository } from '../model/taskRepository'
import type { TimelineTask } from '../model/taskTypes'
import { taskQueryKeys } from './taskQueryKeys'
import { scheduleChanges, type ScheduleDraft } from './timelineDrag'

export interface PendingReschedule {
  task: TimelineTask
  draft: ScheduleDraft
}

export function useTimelineRescheduleViewModel() {
  const queryClient = useQueryClient()
  const [pending, setPending] = useState<PendingReschedule | null>(null)
  const [error, setError] = useState<string | null>(null)

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: taskQueryKeys.lists })
    void queryClient.invalidateQueries({ queryKey: taskQueryKeys.details })
  }

  const mutation = useMutation({
    mutationFn: ({ task, draft, reason }: PendingReschedule & { reason: string }) =>
      taskRepository.update(task.clubId, task.id, { ...scheduleChanges(task, draft), reason, version: task.version }),
    meta: { silentError: true },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: taskQueryKeys.lists })
      void queryClient.invalidateQueries({ queryKey: taskQueryKeys.details, refetchType: 'none' })
      toast.success('Đã đổi thời gian công việc.')
      setPending(null)
    },
    onError: (cause) => {
      if (cause instanceof ApiError && (cause.status === 400 || cause.status === 0)) {
        setError(cause.fieldErrors.map((item) => item.message).join(' ') || getErrorMessage(cause))
        return
      }
      toast.error(getErrorMessage(cause))
      setPending(null)
      if (cause instanceof ApiError) refresh()
    },
  })

  return {
    pending,
    error,
    saving: mutation.isPending,
    request: (task: TimelineTask, draft: ScheduleDraft) => {
      if (mutation.isPending || scheduleChanges(task, draft) === null) return
      setError(null)
      setPending({ task, draft })
    },
    cancel: () => {
      if (!mutation.isPending) setPending(null)
    },
    confirm: (reason: string) => {
      if (pending) mutation.mutate({ ...pending, reason })
    },
  }
}

export type TimelineRescheduleViewModel = ReturnType<typeof useTimelineRescheduleViewModel>
