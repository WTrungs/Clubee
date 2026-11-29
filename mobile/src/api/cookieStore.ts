import * as SecureStore from 'expo-secure-store'

const COOKIE_KEY = 'clubee_session_cookies'
const XSRF_KEY = 'clubee_xsrf_token'

interface StoredCookies {
  cookies: Record<string, string>
}

let memoryCookies: Record<string, string> = {}
let memoryXsrf: string | null = null
let hydrated = false

async function hydrate(): Promise<void> {
  if (hydrated) return
  hydrated = true
  try {
    const raw = await SecureStore.getItemAsync(COOKIE_KEY)
    if (raw) {
      const parsed = JSON.parse(raw) as StoredCookies
      memoryCookies = parsed.cookies ?? {}
    }
    memoryXsrf = await SecureStore.getItemAsync(XSRF_KEY)
  } catch {
    // Fallback trên web preview hoặc môi trường không hỗ trợ SecureStore.
  }
}

async function persist(): Promise<void> {
  try {
    await SecureStore.setItemAsync(COOKIE_KEY, JSON.stringify({ cookies: memoryCookies }))
    if (memoryXsrf) await SecureStore.setItemAsync(XSRF_KEY, memoryXsrf)
    else await SecureStore.deleteItemAsync(XSRF_KEY)
  } catch {
    // Bỏ qua nếu môi trường preview không hỗ trợ SecureStore.
  }
}

/**
 * BE chung 1 server (Cookie chứa JWT + tùy chọn XSRF-TOKEN).
 * React Native lưu cookie trong RAM theo mặc định nên ta lưu bền vào SecureStore để tắt mở app không mất đăng nhập.
 */
export const cookieStore = {
  async getRequestHeaders(method: string): Promise<Record<string, string>> {
    await hydrate()
    const headers: Record<string, string> = {}
    const pairs = Object.entries(memoryCookies).map(([k, v]) => `${k}=${v}`)
    if (pairs.length > 0) headers.Cookie = pairs.join('; ')
    if (method !== 'GET' && method !== 'HEAD' && memoryXsrf) {
      headers['X-XSRF-TOKEN'] = memoryXsrf
    }
    return headers
  },

  async captureFromResponse(headers: Headers): Promise<void> {
    await hydrate()
    const headersWithList = headers as Headers & { getSetCookie?: () => string[] }
    const list = headersWithList.getSetCookie?.()
    const raw = list && list.length > 0 ? list : headers.get('set-cookie')?.split(/,(?=\s*[!#$%&'*+\-.^_`|~0-9A-Za-z]+=)/)
    if (!raw || raw.length === 0) return
    let changed = false
    for (const part of raw) {
      const firstSegment = part.split(';')[0]?.trim()
      if (!firstSegment) continue
      const eqIndex = firstSegment.indexOf('=')
      if (eqIndex <= 0) continue
      const name = firstSegment.slice(0, eqIndex).trim()
      const value = firstSegment.slice(eqIndex + 1).trim()
      if (!value || /max-age=0/i.test(part)) {
        delete memoryCookies[name]
        if (name === 'XSRF-TOKEN') memoryXsrf = null
      } else {
        memoryCookies[name] = value
        if (name === 'XSRF-TOKEN') memoryXsrf = decodeURIComponent(value)
      }
      changed = true
    }
    if (changed) await persist()
  },

  async clear(): Promise<void> {
    memoryCookies = {}
    memoryXsrf = null
    hydrated = true
    try {
      await SecureStore.deleteItemAsync(COOKIE_KEY)
      await SecureStore.deleteItemAsync(XSRF_KEY)
    } catch {
      // ignore
    }
  },
}
