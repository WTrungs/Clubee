import { Platform } from 'react-native'
import { httpClient } from '@/api/httpClient'
import { USE_MOCK } from '@/api/config'
import type { FileRef, PickedFile } from '@/api/commonTypes'
import type { Page } from '@/api/pagination'
import type { TaskComment, TaskCommentList, TaskDetail, TaskQuery, TaskSummary } from './taskTypes'

const taskPath = (clubId: string, id: string) => `/clubs/${encodeURIComponent(clubId)}/tasks/${encodeURIComponent(id)}`
export const taskRepository = {
  mine: (query: TaskQuery) => httpClient.get<Page<TaskSummary>>('/me/tasks', { query: { ...query } }),
  facets: () => httpClient.get<{ clubs: Array<{ id: string; name: string }>; events: Array<{ id: string; name: string; clubName: string }> }>('/me/tasks/facets'),
  get: (clubId: string, id: string) => httpClient.get<TaskDetail>(taskPath(clubId, id)),
  transition: (clubId: string, id: string, input: { action: 'START' | 'SUBMIT'; version: number; note?: string; attachmentIds?: string[] }) =>
    httpClient.post<TaskDetail>(`${taskPath(clubId, id)}/transitions`, input),
  upload: async (clubId: string, id: string, file: PickedFile) => {
    if (USE_MOCK) return httpClient.post<FileRef>(`${taskPath(clubId, id)}/attachments`, file)
    const form = new FormData()
    if (Platform.OS === 'web') {
      const response = await fetch(file.uri)
      form.append('file', await response.blob(), file.name)
    } else {
      form.append('file', { uri: file.uri, name: file.name, type: file.mimeType } as unknown as Blob)
    }
    return httpClient.post<FileRef>(`${taskPath(clubId, id)}/attachments`, form)
  },
  attachmentPath: (clubId: string, id: string, attachmentId: string) =>
    taskPath(clubId, id) + '/attachments/' + encodeURIComponent(attachmentId) + '/file',
  comments: (clubId: string, id: string) => httpClient.get<TaskCommentList>(`${taskPath(clubId, id)}/comments`),
  comment: (clubId: string, id: string, body: string, attachmentIds: string[]) =>
    httpClient.post<TaskComment>(`${taskPath(clubId, id)}/comments`, { body, attachmentIds }),
  hideComment: (clubId: string, id: string, commentId: string) =>
    httpClient.post<TaskComment>(`${taskPath(clubId, id)}/comments/${encodeURIComponent(commentId)}/hiding`),
}
