/** Lỗi theo RFC 9457 Problem Details, đồng bộ với web/docs/apiConventions.md. */
export interface FieldError {
  field: string
  message: string
}

export interface ProblemDetail {
  type?: string
  title?: string
  status?: number
  detail?: string
  code?: string
  errors?: FieldError[]
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly detail: string | undefined
  readonly fieldErrors: FieldError[]

  constructor(status: number, problem: ProblemDetail = {}) {
    super(problem.detail ?? problem.title ?? `HTTP ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.code = problem.code ?? (status === 0 ? 'NETWORK_ERROR' : `HTTP_${status}`)
    this.detail = problem.detail
    this.fieldErrors = problem.errors ?? []
  }
}

/** Đọc lỗi máy chủ trả về. Trang lỗi của proxy không phải JSON nên không được để hỏng ở đây. */
export function parseProblem(text: string): ProblemDetail {
  try {
    const parsed: unknown = JSON.parse(text)
    return parsed !== null && typeof parsed === 'object' ? (parsed as ProblemDetail) : {}
  } catch {
    return {}
  }
}

export const isUnauthorized = (error: unknown): boolean => error instanceof ApiError && error.status === 401
/** Chưa hỏi được máy chủ (mất mạng, máy chủ tắt hoặc lỗi), nên chưa biết phiên đăng nhập còn hay hết. */
export const isServerUnreachable = (error: unknown): boolean => error instanceof ApiError && (error.status === 0 || error.status >= 500)

/**
 * Lỗi phải thay cả màn hình. Màn đang có dữ liệu mà lần tải lại hỏng vì mạng chớp thì vẫn giữ nội dung cho người dùng xem và gõ tiếp;
 * còn mất quyền hay dữ liệu đã bị xóa thì phải báo ngay.
 */
export function blockingError(query: { data: unknown; error: Error | null }): Error | null {
  return query.data !== undefined && isServerUnreachable(query.error) ? null : query.error
}
export const isForbidden = (error: unknown): boolean => error instanceof ApiError && error.status === 403
export const isConflict = (error: unknown): boolean => error instanceof ApiError && error.status === 409
/** Bản ghi đã đổi phiên bản. Hẹp hơn isConflict, vì 409 còn dùng cho lỗi khác như email đã có người dùng. */
export const isVersionConflict = (error: unknown): boolean => error instanceof ApiError && error.code === 'VERSION_CONFLICT'

const fallbackMessages: Record<number, string> = {
  0: 'Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại.',
  400: 'Dữ liệu gửi lên chưa hợp lệ.',
  401: 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
  403: 'Bạn không có quyền thực hiện thao tác này.',
  404: 'Không tìm thấy dữ liệu.',
  409: 'Dữ liệu đã được người khác thay đổi. Tải lại rồi thử lại.',
  422: 'Thao tác không hợp lệ với trạng thái hiện tại.',
}

/** Câu thông báo cho người dùng: ưu tiên lý do máy chủ trả về (IF-01), không lộ lỗi kỹ thuật. */
export function getErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.detail) return error.detail
    if (error.status >= 500) return 'Máy chủ đang gặp sự cố. Vui lòng thử lại sau.'
    return fallbackMessages[error.status] ?? 'Đã có lỗi xảy ra. Vui lòng thử lại.'
  }
  return 'Đã có lỗi xảy ra. Vui lòng thử lại.'
}

/** Câu thông báo khi lưu thất bại ở màn hình tự tải lại dữ liệu, nên không bảo người dùng phải tự tải lại. */
export const getSaveErrorMessage = (error: unknown): string =>
  isVersionConflict(error) ? 'Dữ liệu vừa được thay đổi ở nơi khác. Hãy kiểm tra lại rồi thử lần nữa.' : getErrorMessage(error)
