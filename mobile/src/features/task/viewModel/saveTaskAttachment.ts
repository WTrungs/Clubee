import { Directory, File, Paths } from 'expo-file-system'
import { downloadAsync, StorageAccessFramework } from 'expo-file-system/legacy'
import { Platform, Share } from 'react-native'
import { ApiError } from '@/api/apiError'
import type { FileRef } from '@/api/commonTypes'
import { API_BASE_URL } from '@/api/config'
import { cookieStore } from '@/api/cookieStore'
import { taskRepository } from '../model/taskRepository'

export async function saveTaskAttachment(clubId: string, taskId: string, file: FileRef): Promise<boolean> {
  const url = API_BASE_URL + taskRepository.attachmentPath(clubId, taskId, file.id)
  const name = file.name.split(/[\\/]/).pop() || 'tep-dinh-kem'

  if (Platform.OS === 'web') {
    let response: Response
    try {
      response = await fetch(url, { credentials: 'include' })
    } catch {
      throw new ApiError(0)
    }
    if (!response.ok) throw new ApiError(response.status)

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
  const cachedFile = new File(temporary, name === '.' || name === '..' ? 'tep-dinh-kem' : name)
  try {
    const headers = await cookieStore.getRequestHeaders('GET')
    const response = await downloadAsync(url, cachedFile.uri, { headers }).catch(() => {
      throw new ApiError(0)
    })
    if (response.status < 200 || response.status >= 300) throw new ApiError(response.status)

    if (directoryUri) {
      const data = await cachedFile.base64()
      const destination = await StorageAccessFramework.createFileAsync(directoryUri, cachedFile.name, file.contentType || 'application/octet-stream')
      await StorageAccessFramework.writeAsStringAsync(destination, data, { encoding: 'base64' })
      return true
    }

    const result = await Share.share({ url: cachedFile.uri, title: cachedFile.name })
    return result.action === Share.sharedAction
  } finally {
    if (temporary.exists) temporary.delete()
  }
}
