import type { FieldValues, Path, UseFormSetError } from 'react-hook-form'
import { ApiError } from '@/api/apiError'

/** Gắn lỗi theo trường của máy chủ vào đúng ô nhập. Trả về true khi mọi lỗi đều đã có chỗ hiện, không cần báo thêm. */
export function applyServerFieldErrors<T extends FieldValues>(
  error: unknown,
  setError: UseFormSetError<T>,
  fields: readonly Path<T>[],
): boolean {
  if (!(error instanceof ApiError) || error.fieldErrors.length === 0) return false
  let unplaced = 0
  for (const fieldError of error.fieldErrors) {
    const field = fields.find((candidate) => candidate === fieldError.field)
    if (field) setError(field, { type: 'server', message: fieldError.message })
    else unplaced += 1
  }
  return unplaced === 0
}
