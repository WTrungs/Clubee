import * as SecureStore from 'expo-secure-store'
import { Platform } from 'react-native'

const COOKIE_KEY = 'clubee_session_cookies'
const XSRF_KEY = 'clubee_xsrf_token'
const XSRF_COOKIE = 'XSRF-TOKEN'

interface StoredCookies {
  cookies: Record<string, string>
}

let memoryCookies: Record<string, string> = {}
let hydratePromise: Promise<void> | null = null

async function readStored(): Promise<void> {
  try {
    const raw = await SecureStore.getItemAsync(COOKIE_KEY)
    if (raw) memoryCookies = (JSON.parse(raw) as StoredCookies).cookies ?? {}
  } catch {
    // Fallback trên web preview hoặc môi trường không hỗ trợ SecureStore.
  }
}

/** Mọi request lúc mở app cùng chờ một lần đọc, nếu không request thứ hai sẽ chạy đi khi chưa có cookie. */
function hydrate(): Promise<void> {
  hydratePromise ??= readStored()
  return hydratePromise
}

async function persist(): Promise<void> {
  try {
    if (Object.keys(memoryCookies).length > 0) await SecureStore.setItemAsync(COOKIE_KEY, JSON.stringify({ cookies: memoryCookies }))
    else await SecureStore.deleteItemAsync(COOKIE_KEY)
    // Bản cũ lưu mã CSRF riêng một khóa, nay đọc thẳng từ cookie.
    await SecureStore.deleteItemAsync(XSRF_KEY)
  } catch {
    // Bỏ qua nếu môi trường preview không hỗ trợ SecureStore.
  }
}

function decode(value: string): string {
  try {
    return decodeURIComponent(value)
  } catch {
    return value
  }
}

/** Trên web trình duyệt tự giữ cookie, ứng dụng chỉ đọc được `XSRF-TOKEN` vì nó không phải HttpOnly. */
function readBrowserXsrf(): string | null {
  if (typeof document === 'undefined') return null
  const pair = document.cookie.split('; ').find((item) => item.startsWith(`${XSRF_COOKIE}=`))
  return pair ? pair.slice(XSRF_COOKIE.length + 1) : null
}

/**
 * Máy chủ dùng cookie phiên `SESSION` (Spring Session) và cookie `XSRF-TOKEN`.
 * React Native chỉ giữ cookie trong RAM nên ta lưu bền vào SecureStore để tắt mở app không mất đăng nhập.
 */
export const cookieStore = {
  async getRequestHeaders(method: string): Promise<Record<string, string>> {
    await hydrate()
    const headers: Record<string, string> = {}
    const cookie = cookieStore.cookieHeader()
    if (cookie) headers.Cookie = cookie
    const xsrf = Platform.OS === 'web' ? readBrowserXsrf() : memoryCookies[XSRF_COOKIE]
    if (method !== 'GET' && method !== 'HEAD' && xsrf) headers['X-XSRF-TOKEN'] = decode(xsrf)
    return headers
  },

  /** Header Cookie đang giữ, dùng cho chỗ không chờ được như nguồn ảnh. Trên web trình duyệt tự gửi nên trả null. */
  cookieHeader(): string | null {
    if (Platform.OS === 'web') return null
    const pairs = Object.entries(memoryCookies).map(([name, value]) => `${name}=${value}`)
    return pairs.length > 0 ? pairs.join('; ') : null
  },

  async captureFromResponse(headers: Headers): Promise<void> {
    const headersWithList = headers as Headers & { getSetCookie?: () => string[] }
    const list = headersWithList.getSetCookie?.()
    await cookieStore.captureSetCookie(list && list.length > 0 ? list : headers.get('set-cookie'))
  },

  /** Nhận danh sách `Set-Cookie`, hoặc một chuỗi gộp nhiều cookie bằng dấu phẩy như Android trả về. */
  async captureSetCookie(value: string[] | string | null | undefined): Promise<void> {
    await hydrate()
    const parts = Array.isArray(value) ? value : value?.split(/,(?=\s*[!#$%&'*+\-.^_`|~0-9A-Za-z]+=)/)
    if (!parts || parts.length === 0) return
    let changed = false
    for (const part of parts) {
      const firstSegment = part.split(';')[0]?.trim()
      if (!firstSegment) continue
      const eqIndex = firstSegment.indexOf('=')
      if (eqIndex <= 0) continue
      const name = firstSegment.slice(0, eqIndex).trim()
      const cookieValue = firstSegment.slice(eqIndex + 1).trim()
      if (!cookieValue || /max-age=0\b/i.test(part)) delete memoryCookies[name]
      else memoryCookies[name] = cookieValue
      changed = true
    }
    if (changed) await persist()
  },

  /** Hết phiên hoặc đăng xuất: bỏ cookie phiên nhưng giữ `XSRF-TOKEN`, nếu không lần đăng nhập kế tiếp bị chặn CSRF. */
  async clearSession(): Promise<void> {
    await hydrate()
    const xsrf = memoryCookies[XSRF_COOKIE]
    memoryCookies = xsrf ? { [XSRF_COOKIE]: xsrf } : {}
    await persist()
  },

  /** Bỏ mã CSRF đang giữ để máy chủ cấp mã mới ở request kế tiếp. */
  async forgetXsrf(): Promise<void> {
    await hydrate()
    delete memoryCookies[XSRF_COOKIE]
    await persist()
  },
}
