import { resolveAllowedMimeType } from './validateUploadFile'
import { utf8Length } from './utf8'

const NAME_MAX_BYTES = 200

/** Số byte đầu tệp cần đọc để nhận ra định dạng. */
export const SIGNATURE_BYTES = 8

const SIGNATURES = {
  png: [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a],
  jpg: [0xff, 0xd8, 0xff],
  pdf: [0x25, 0x50, 0x44, 0x46],
  zip: [0x50, 0x4b, 0x03, 0x04],
} as const

type ContentKind = keyof typeof SIGNATURES

function detectKind(header: ArrayLike<number>): ContentKind | null {
  const kinds = Object.keys(SIGNATURES) as ContentKind[]
  return kinds.find((kind) => SIGNATURES[kind].every((byte, index) => header[index] === byte)) ?? null
}

export function splitFileName(name: string): { base: string; extension: string } {
  const dot = name.lastIndexOf('.')
  return dot > 0 ? { base: name.slice(0, dot), extension: name.slice(dot + 1).toLowerCase() } : { base: name, extension: '' }
}

/** Bỏ ký tự Android không cho đặt tên tệp, giữ nguyên tiếng Việt và phần đuôi. */
export function safeFileName(name: string, fallback = 'tep-dinh-kem'): string {
  // eslint-disable-next-line no-control-regex
  const clean = (text: string) => text.replace(/[:*?"<>|\u0000-\u001f]/g, ' ').replace(/\s+/g, ' ').trim()
  // Tách đuôi trước khi bỏ ký tự cấm, nếu không tên như `???.pdf` sẽ mất đuôi.
  const { base, extension } = splitFileName(name.split(/[\\/]/).pop() ?? '')
  const suffix = clean(extension) ? `.${clean(extension)}` : ''
  let short = clean(base).replace(/^\.+/, '')
  while (utf8Length(short) + suffix.length > NAME_MAX_BYTES) short = [...short].slice(0, -1).join('')
  return `${short.trim() || fallback}${suffix}`
}

/**
 * Đặt lại đuôi và kiểu MIME theo nội dung thật của tệp, vì máy chủ từ chối khi ba thứ này lệch nhau.
 * Trình chọn ảnh của Android hay trả ảnh JPEG mang tên `.png` hoặc `.heic` sau khi cắt. Trả null khi định dạng không được nhận.
 */
export function matchNameToContent(name: string, header: ArrayLike<number>): { name: string; mimeType: string } | null {
  const kind = detectKind(header)
  if (!kind) return null
  const safe = safeFileName(name)
  const { base, extension } = splitFileName(safe)
  if (kind === 'zip') {
    const mimeType = ['docx', 'xlsx', 'pptx'].includes(extension) ? resolveAllowedMimeType(safe) : undefined
    return mimeType ? { name: safe, mimeType } : null
  }
  const keepsExtension = extension === kind || (kind === 'jpg' && extension === 'jpeg')
  const fixed = keepsExtension ? safe : `${base}.${kind}`
  return { name: fixed, mimeType: resolveAllowedMimeType(fixed)! }
}
