import { Platform } from 'react-native'
import { ApiError, parseProblem } from './apiError'
import { API_BASE_URL, USE_MOCK } from './config'
import { cookieStore } from './cookieStore'
import { mockDispatch } from './mocks/mockRouter'

export type QueryValue = string | number | boolean | undefined | null
export type QueryParams = Record<string, QueryValue | QueryValue[]>

export interface RequestOptions {
  query?: QueryParams
  signal?: AbortSignal
}

export type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'

/** Phần của phản hồi mà mọi đường gọi mạng (fetch, tải tệp lên) đều có. */
export interface RawResponse {
  status: number
  body: string
}

export const ACCEPT_HEADER = 'application/json, application/problem+json'

/** Android không tự ngắt khi server không trả lời (sai địa chỉ IP, tường lửa chặn), app sẽ đứng mãi ở màn chờ. */
const REQUEST_TIMEOUT_MS = 20_000

let unauthorizedHandler: (() => void) | null = null

/** Đăng ký callback tự đẩy về màn Đăng nhập khi phiên bị 401 (khi nối Backend thật). */
export function registerUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler
}

/** Phiên không còn dùng được: dọn cookie phiên rồi báo cho ứng dụng. 401 của `/auth/...` là sai mật khẩu, không phải hết phiên. */
export async function handleUnauthorized(path: string): Promise<void> {
  await cookieStore.clearSession()
  if (!path.startsWith('/auth/')) unauthorizedHandler?.()
}

function buildQuery(query?: QueryParams): string {
  if (!query) return ''
  const parts: string[] = []
  for (const [key, raw] of Object.entries(query)) {
    const values = Array.isArray(raw) ? raw : [raw]
    for (const value of values) {
      if (value === undefined || value === null || value === '') continue
      parts.push(`${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`)
    }
  }
  return parts.length > 0 ? `?${parts.join('&')}` : ''
}

export async function sendRequest(method: Method, fullPath: string, body: unknown, signal?: AbortSignal): Promise<RawResponse> {
  const isFormData = typeof FormData !== 'undefined' && body instanceof FormData
  const headers: Record<string, string> = {
    Accept: ACCEPT_HEADER,
    ...(await cookieStore.getRequestHeaders(method)),
    ...(body !== undefined && !isFormData ? { 'Content-Type': 'application/json' } : {}),
  }
  const controller = new AbortController()
  const abort = () => controller.abort()
  const timer = setTimeout(abort, REQUEST_TIMEOUT_MS)
  if (signal?.aborted) abort()
  signal?.addEventListener('abort', abort)
  try {
    const response = await fetch(`${API_BASE_URL}${fullPath}`, {
      method,
      headers,
      // Trên điện thoại, kho cookie của hệ điều hành sẽ ghi đè header Cookie của ta. Tắt đi để chỉ còn cookieStore giữ phiên.
      credentials: Platform.OS === 'web' ? 'include' : 'omit',
      body: body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body),
      signal: controller.signal,
    })
    await cookieStore.captureFromResponse(response.headers)
    return { status: response.status, body: response.status === 204 ? '' : await response.text() }
  } catch (error) {
    // Người dùng rời màn hình nên request bị hủy, không phải mất mạng.
    if (signal?.aborted) throw error
    throw new ApiError(0)
  } finally {
    clearTimeout(timer)
    signal?.removeEventListener('abort', abort)
  }
}

/**
 * Gửi một request ghi dữ liệu. Mã CSRF có thể đã đổi (đăng nhập ở nơi khác, máy chủ khởi động lại),
 * nên khi bị chặn thì xin mã mới bằng một lượt GET rồi gửi lại đúng một lần.
 */
export async function withCsrfRetry(attempt: () => Promise<RawResponse>): Promise<RawResponse> {
  const first = await attempt()
  if (first.status !== 403 || parseProblem(first.body).code !== 'CSRF') return first
  await cookieStore.forgetXsrf()
  await sendRequest('GET', '/me', undefined)
  return attempt()
}

/** Đổi phản hồi thô thành dữ liệu, hoặc ném ApiError kèm lý do máy chủ trả về. */
export async function readResponse<T>(path: string, response: RawResponse): Promise<T> {
  if (response.status === 401) await handleUnauthorized(path)
  if (response.status < 200 || response.status >= 300) throw new ApiError(response.status, parseProblem(response.body))
  if (!response.body) return undefined as T
  try {
    return JSON.parse(response.body) as T
  } catch {
    // Mã 200 mà không phải JSON thường là trang đăng nhập của Wi-Fi công cộng, tức là chưa tới được máy chủ.
    throw new ApiError(0)
  }
}

async function request<T>(method: Method, path: string, body?: unknown, options: RequestOptions = {}): Promise<T> {
  const fullPath = `${path}${buildQuery(options.query)}`
  if (USE_MOCK) return mockDispatch<T>(method, fullPath, body)
  const attempt = () => sendRequest(method, fullPath, body, options.signal)
  return readResponse<T>(path, method === 'GET' ? await attempt() : await withCsrfRetry(attempt))
}

/** Lớp gọi mạng duy nhất của ứng dụng mobile (tự động rẽ mock / BE thật theo EXPO_PUBLIC_USE_MOCK). */
export const httpClient = {
  get: <T>(path: string, options?: RequestOptions) => request<T>('GET', path, undefined, options),
  post: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('POST', path, body, options),
  put: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('PUT', path, body, options),
  patch: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('PATCH', path, body, options),
  delete: <T>(path: string, options?: RequestOptions) => request<T>('DELETE', path, undefined, options),
}
