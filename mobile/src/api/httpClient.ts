import { ApiError, type ProblemDetail } from './apiError'
import { API_BASE_URL, USE_MOCK } from './config'
import { cookieStore } from './cookieStore'
import { mockDispatch } from './mocks/mockRouter'

export type QueryValue = string | number | boolean | undefined | null
export type QueryParams = Record<string, QueryValue | QueryValue[]>

export interface RequestOptions {
  query?: QueryParams
  signal?: AbortSignal
}

let unauthorizedHandler: (() => void) | null = null

/** Đăng ký callback tự đẩy về màn Đăng nhập khi phiên bị 401 (khi nối Backend thật). */
export function registerUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler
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

async function request<T>(method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE', path: string, body?: unknown, options: RequestOptions = {}): Promise<T> {
  const fullPath = `${path}${buildQuery(options.query)}`

  if (USE_MOCK) {
    return mockDispatch<T>(method, fullPath, body)
  }

  const isFormData = typeof FormData !== 'undefined' && body instanceof FormData
  const cookieHeaders = await cookieStore.getRequestHeaders(method)
  const headers: Record<string, string> = {
    Accept: 'application/json, application/problem+json',
    ...cookieHeaders,
    ...(body !== undefined && !isFormData ? { 'Content-Type': 'application/json' } : {}),
  }

  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}${fullPath}`, {
      method,
      headers,
      credentials: 'include',
      body: body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body),
      signal: options.signal,
    })
  } catch {
    throw new ApiError(0)
  }

  await cookieStore.captureFromResponse(response.headers)

  if (response.status === 401) {
    await cookieStore.clear()
    if (!path.startsWith('/auth/login') && !path.startsWith('/auth/me') && !path.startsWith('/auth/logout')) {
      unauthorizedHandler?.()
    }
  }

  if (response.status === 204) {
    return undefined as T
  }

  const text = await response.text()
  const json = text ? (JSON.parse(text) as unknown) : undefined

  if (!response.ok) {
    throw new ApiError(response.status, (json && typeof json === 'object' ? json : {}) as ProblemDetail)
  }

  return json as T
}

/** Lớp gọi mạng duy nhất của ứng dụng mobile (tự động rẽ mock / BE thật theo EXPO_PUBLIC_USE_MOCK). */
export const httpClient = {
  get: <T>(path: string, options?: RequestOptions) => request<T>('GET', path, undefined, options),
  post: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('POST', path, body, options),
  put: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('PUT', path, body, options),
  patch: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('PATCH', path, body, options),
  delete: <T>(path: string, options?: RequestOptions) => request<T>('DELETE', path, undefined, options),
}
