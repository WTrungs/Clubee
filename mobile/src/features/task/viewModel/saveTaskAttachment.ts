import { Directory, File, Paths } from 'expo-file-system'
import { downloadAsync, StorageAccessFramework } from 'expo-file-system/legacy'
import { Platform, Share } from 'react-native'
import { ApiError, parseProblem } from '@/api/apiError'
import type { FileRef } from '@/api/commonTypes'
import { API_BASE_URL } from '@/api/config'
import { cookieStore } from '@/api/cookieStore'
import { handleUnauthorized } from '@/api/httpClient'
import { safeFileName, splitFileName } from '@/shared/lib/fileContent'
import { resolveAllowedMimeType } from '@/shared/lib/validateUploadFile'
import { taskRepository } from '../model/taskRepository'

async function requireSuccess(path: string, status: number, readBody: () => Promise<string>): Promise<void> {
  if (status === 401) await handleUnauthorized(path)
  if (status < 200 || status >= 300) throw new ApiError(status, parseProblem(await readBody().catch(() => '')))
}

export async function saveTaskAttachment(clubId: string, taskId: string, file: FileRef): Promise<boolean> {
  const path = taskRepository.attachmentPath(clubId, taskId, file.id)
  const url = API_BASE_URL + path
  const name = safeFileName(file.name)

  if (Platform.OS === 'web') {
    let response: Response
    try {
      response = await fetch(url, { credentials: 'include' })
    } catch {
      throw new ApiError(0)
    }
    await requireSuccess(path, response.status, () => response.text())

    const objectUrl = URL.createObjectURL(await response.blob())
    const link = document.createElement('a')
    link.href = objectUrl
    link.download = name
    link.click()
    setTimeout(() => URL.revokeObjectURL(objectUrl), 1000)
    return true
  }

  let directoryUri: string | undefined
  if (Platform.OS === 'android') {
    const permission = await StorageAccessFramework.requestDirectoryPermissionsAsync()
    if (!permission.granted) return false
    directoryUri = permission.directoryUri
  }

  const temporary = new Directory(Paths.cache, 'task-attachment-' + Date.now())
  temporary.create()
  const cachedFile = new File(temporary, name)
  try {
    const headers = await cookieStore.getRequestHeaders('GET')
    const response = await downloadAsync(url, cachedFile.uri, { headers }).catch(() => {
      throw new ApiError(0)
    })
    await requireSuccess(path, response.status, () => cachedFile.text())

    if (directoryUri) {
      const data = await cachedFile.base64()
      // Android tự thêm đuôi theo kiểu MIME, đưa cả đuôi vào sẽ thành "bao-cao.docx.docx".
      const knownType = resolveAllowedMimeType(name)
      const destination = await StorageAccessFramework.createFileAsync(
        directoryUri,
        knownType ? splitFileName(name).base : name,
        knownType ?? 'application/octet-stream',
      )
      await StorageAccessFramework.writeAsStringAsync(destination, data, { encoding: 'base64' })
      return true
    }

    const result = await Share.share({ url: cachedFile.uri, title: cachedFile.name })
    return result.action === Share.sharedAction
  } finally {
    if (temporary.exists) temporary.delete()
  }
}
