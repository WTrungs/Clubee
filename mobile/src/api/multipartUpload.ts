import { Directory, File, FileMode, Paths } from 'expo-file-system'
import { FileSystemUploadType, uploadAsync } from 'expo-file-system/legacy'
import { Platform } from 'react-native'
import { matchNameToContent, SIGNATURE_BYTES } from '@/shared/lib/fileContent'
import { MAX_UPLOAD_BYTES } from '@/shared/lib/validateUploadFile'
import { ApiError } from './apiError'
import type { PickedFile } from './commonTypes'
import { API_BASE_URL } from './config'
import { cookieStore } from './cookieStore'
import { ACCEPT_HEADER, readResponse, sendRequest, withCsrfRetry, type RawResponse } from './httpClient'

export type UploadKind = 'IMAGE' | 'DOCUMENT'

const invalidFile = (detail: string) => new ApiError(422, { code: 'INVALID_FILE', detail })

let uploadCount = 0

function checkFile(file: PickedFile, header: ArrayLike<number>, size: number | null, kind: UploadKind) {
  if (size === 0) throw invalidFile('Tệp rỗng. Hãy chọn tệp khác.')
  if (size !== null && size > MAX_UPLOAD_BYTES) throw invalidFile('Tệp vượt quá 15 MB.')
  const matched = matchNameToContent(file.name, header)
  if (!matched || (kind === 'IMAGE' && !matched.mimeType.startsWith('image/'))) {
    throw invalidFile(kind === 'IMAGE' ? 'Ảnh chỉ nhận tệp JPG hoặc PNG.' : `Tệp "${file.name}" không đúng định dạng.`)
  }
  return matched
}

async function uploadFromBrowser(path: string, file: PickedFile, kind: UploadKind): Promise<RawResponse> {
  const blob = await (await fetch(file.uri)).blob()
  const header = new Uint8Array(await blob.slice(0, SIGNATURE_BYTES).arrayBuffer())
  const matched = checkFile(file, header, blob.size, kind)
  const form = new FormData()
  form.append('file', new Blob([blob], { type: matched.mimeType }), matched.name)
  return withCsrfRetry(() => sendRequest('POST', path, form))
}

function readHeader(source: File): Uint8Array {
  const handle = source.open(FileMode.ReadOnly)
  try {
    return handle.readBytesSync(SIGNATURE_BYTES)
  } finally {
    handle.close()
  }
}

async function uploadFromDevice(path: string, file: PickedFile, kind: UploadKind): Promise<RawResponse> {
  uploadCount += 1
  const folder = new Directory(Paths.cache, `upload-${Date.now()}-${uploadCount}`)
  try {
    let copy: File
    let mimeType: string
    try {
      const source = new File(file.uri)
      const matched = checkFile(file, readHeader(source), source.size, kind)
      mimeType = matched.mimeType
      // Thư viện tải lên lấy tên tệp trên đĩa làm tên gửi đi, nên phải chép ra đúng tên trước.
      folder.create()
      copy = new File(folder, matched.name)
      await source.copy(copy)
    } catch (error) {
      if (error instanceof ApiError) throw error
      throw invalidFile('Không đọc được tệp đã chọn. Hãy chọn lại.')
    }
    return await withCsrfRetry(async () => {
      const headers = { Accept: ACCEPT_HEADER, ...(await cookieStore.getRequestHeaders('POST')) }
      const result = await uploadAsync(`${API_BASE_URL}${path}`, copy.uri, {
        uploadType: FileSystemUploadType.MULTIPART,
        fieldName: 'file',
        mimeType,
        headers,
      }).catch(() => {
        throw new ApiError(0)
      })
      const setCookie = Object.entries(result.headers).find(([name]) => name.toLowerCase() === 'set-cookie')
      await cookieStore.captureSetCookie(setCookie?.[1])
      return { status: result.status, body: result.body ?? '' }
    })
  } finally {
    if (folder.exists) folder.delete()
  }
}

/** Tải một tệp lên máy chủ. `fetch` của Expo trên điện thoại không gửi được tệp kiểu `{ uri, name, type }` nên phải đi đường riêng. */
export async function uploadFile<T>(path: string, file: PickedFile, kind: UploadKind = 'DOCUMENT'): Promise<T> {
  const response = Platform.OS === 'web' ? await uploadFromBrowser(path, file, kind) : await uploadFromDevice(path, file, kind)
  return readResponse<T>(path, response)
}
