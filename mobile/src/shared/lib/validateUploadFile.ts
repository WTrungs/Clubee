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

export function validateUploadFile(file: FileCheckInput): UploadValidationResult {
  const extension = file.name.includes('.') ? (file.name.split('.').pop() ?? '').toLowerCase() : ''
  const expectedType = resolveAllowedMimeType(file.name)
  const mime = (file.mimeType ?? '').toLowerCase()
  if (!expectedType || (mime !== '' && mime !== expectedType && !(extension === 'jpg' && mime === 'image/jpg'))) {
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
  const mime = (file.mimeType ?? '').toLowerCase()
  if (!expected || (mime !== '' && mime !== expected && !(extension === 'jpg' && mime === 'image/jpg'))) {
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
