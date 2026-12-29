/** Lấy mã từ liên kết trong email hoặc liên kết mời của bản web. Người dùng cũng có thể chỉ dán phần mã. */
export function extractToken(text: string): string {
  const trimmed = text.trim()
  const found = /[?&]token=([^&#\s]+)/.exec(trimmed)?.[1] ?? /\/invite\/([^/?#\s]+)/.exec(trimmed)?.[1]
  if (found === undefined) return trimmed
  try {
    return decodeURIComponent(found)
  } catch {
    return found
  }
}
