import { useCallback } from 'react'
import { getSaveErrorMessage, isConflict } from '@/api/apiError'
import { useToast } from '@/shared/ui/ToastProvider'

/**
 * Xử lý lỗi của một lần lưu. Gặp 409 thì tải lại trước rồi mới báo,
 * nếu không lần bấm sau vẫn gửi phiên bản cũ và lỗi mãi.
 */
export function useSaveError(reload: () => Promise<unknown>): (error: unknown) => Promise<void> {
  const toast = useToast()
  return useCallback(
    async (error) => {
      if (isConflict(error)) await reload()
      toast.error(getSaveErrorMessage(error))
    },
    [reload, toast],
  )
}
