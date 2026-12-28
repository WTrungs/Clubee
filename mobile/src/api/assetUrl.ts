import { API_BASE_URL } from './config'
import { cookieStore } from './cookieStore'

export interface AssetSource {
  uri: string
  headers?: Record<string, string>
}

const originOf = (url: string): string => /^https?:\/\/[^/]+/i.exec(url)?.[0] ?? ''

/** Máy chủ trả đường dẫn ảnh dạng `/api/v1/...`. Ghép thêm địa chỉ máy chủ thì điện thoại mới tải được. */
export function resolveAssetUrl(uri: string, apiBaseUrl: string = API_BASE_URL): string {
  return uri.startsWith('/') && !uri.startsWith('//') ? `${originOf(apiBaseUrl)}${uri}` : uri
}

/** Ảnh đại diện và logo của CLB ngừng hoạt động cần phiên đăng nhập. Chỉ gửi cookie cho đúng máy chủ của mình. */
export function assetSource(uri: string, apiBaseUrl: string = API_BASE_URL): AssetSource {
  const resolved = resolveAssetUrl(uri, apiBaseUrl)
  const cookie = resolved.startsWith(`${originOf(apiBaseUrl)}/`) ? cookieStore.cookieHeader() : null
  return cookie ? { uri: resolved, headers: { Cookie: cookie } } : { uri: resolved }
}
