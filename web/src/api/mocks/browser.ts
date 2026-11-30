import { getResponse } from 'msw'
import { API_BASE_URL } from '../httpClient'
import { handlers } from './handlers'
import { problem } from './mockHttp'

const LEGACY_WORKER = '/mockServiceWorker.js'

function isApiRequest(url: URL): boolean {
  const base = new URL(API_BASE_URL, window.location.origin)
  return url.origin === base.origin && url.pathname.startsWith(base.pathname)
}

/** Bản cũ mock qua Service Worker; worker còn đăng ký trong trình duyệt thì gỡ đi cho sạch. */
async function unregisterLegacyWorker(): Promise<void> {
  const registrations = (await navigator.serviceWorker?.getRegistrations()) ?? []
  const legacy = registrations.filter((registration) => (registration.active ?? registration.waiting ?? registration.installing)?.scriptURL.endsWith(LEGACY_WORKER))
  await Promise.all(legacy.map((registration) => registration.unregister()))
}

/** Mock trả lời ngay trong trang: Service Worker bị dừng khi rảnh thì quên tab và để request lọt ra máy chủ thật qua proxy. */
export function startMockApi(): () => void {
  const networkFetch = window.fetch.bind(window)
  window.fetch = async (input, init) => {
    const request = new Request(input instanceof Request ? input : new URL(String(input), window.location.href), init)
    const url = new URL(request.url)
    if (!isApiRequest(url)) return networkFetch(input, init)
    const response = await getResponse(handlers, request)
    if (response) return response
    console.warn(`Mock chưa có route ${request.method} ${url.pathname}`)
    return problem(404, 'Không tìm thấy dữ liệu.', 'NOT_FOUND')
  }
  void unregisterLegacyWorker().catch(() => undefined)
  return () => {
    window.fetch = networkFetch
  }
}
