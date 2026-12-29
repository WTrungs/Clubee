import { ApiError } from '@/api/apiError'
import { httpClient } from '@/api/httpClient'
import type { AdmissionResponseRequest, MyApplication } from './recruitmentTypes'

export const recruitmentRepository = {
  /** FR-REC-08. Máy chủ chưa có phần đơn ứng tuyển thì trả 404: coi như chưa có đơn nào, có API là tự hiện. */
  myApplications: () =>
    httpClient.get<MyApplication[]>('/me/applications').catch((error: unknown): MyApplication[] => {
      if (error instanceof ApiError && error.status === 404) return []
      throw error
    }),
  respond: (applicationId: string, request: AdmissionResponseRequest) =>
    httpClient.post<MyApplication>(`/me/applications/${encodeURIComponent(applicationId)}/response`, request),
}
