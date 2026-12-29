/** IF-05 & NFR-PERF-03: chỉ nhận JPG, PNG, PDF, DOCX, XLSX, PPTX; tối đa 15 MB mỗi tệp. */
export const MAX_UPLOAD_BYTES = 15 * 1024 * 1024

const ALLOWED_TYPES: Record<string, string> = {
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  png: 'image/png',
  pdf: 'application/pdf',
  docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
}

const IMAGE_TYPES: Record<string, string> = {
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  png: 'image/png',
}

export const UPLOAD_HINT = 'JPG, PNG, PDF, DOCX, XLSX, PPTX; tối đa 15 MB mỗi tệp'

export interface FileCheckInput {
  name: string
  size?: number | null
  mimeType?: string | null
}

export type UploadValidationResult = { ok: true } | { ok: false; message: string }

export function resolveAllowedMimeType(fileName: string): string | undefined {
  const extension = fileName.includes('.') ? fileName.split('.').pop()?.toLowerCase() : undefined
  return extension && Object.hasOwn(ALLOWED_TYPES, extension) ? ALLOWED_TYPES[extension] : undefined
}

const VAGUE_TYPES = new Set(['', 'application/octet-stream', 'application/zip', 'application/x-zip-compressed'])

/** Kiểu MIME chuẩn của tệp. Một số máy báo `image/jpg`, hoặc báo tệp Office là tệp zip. */
export function normalizeMimeType(fileName: string, mimeType: string | null | undefined): string {
  const mime = (mimeType ?? '').trim().toLowerCase()
  if (mime === 'image/jpg') return 'image/jpeg'
  return VAGUE_TYPES.has(mime) ? (resolveAllowedMimeType(fileName) ?? mime) : mime
}

export function validateUploadFile(file: FileCheckInput): UploadValidationResult {
  const expectedType = resolveAllowedMimeType(file.name)
  if (!expectedType || normalizeMimeType(file.name, file.mimeType) !== expectedType) {
    return { ok: false, message: `Tệp "${file.name}" không đúng định dạng. Chỉ nhận ${UPLOAD_HINT.split(';')[0]}.` }
  }
  if (typeof file.size === 'number' && file.size > MAX_UPLOAD_BYTES) {
    return { ok: false, message: `Tệp "${file.name}" vượt quá 15 MB.` }
  }
  if (file.size === 0) {
    return { ok: false, message: `Tệp "${file.name}" rỗng.` }
  }
  return { ok: true }
}

export function validateImageFile(file: FileCheckInput, subject = 'Ảnh'): string | null {
  const extension = file.name.includes('.') ? (file.name.split('.').pop() ?? '').toLowerCase() : ''
  const expected = IMAGE_TYPES[extension]
  if (!expected || normalizeMimeType(file.name, file.mimeType) !== expected) {
    return `${subject} chỉ nhận tệp JPG hoặc PNG.`
  }
  if (file.size === 0) return 'Tệp ảnh rỗng.'
  if (typeof file.size === 'number' && file.size > MAX_UPLOAD_BYTES) return 'Ảnh vượt quá 15 MB.'
  return null
}

export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`
}
