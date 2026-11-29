import { httpClient } from '@/api/httpClient'
import type { AdmissionResponseRequest, MyApplication } from './recruitmentTypes'

export const recruitmentRepository = {
  /** FR-REC-08 */
  myApplications: () => httpClient.get<MyApplication[]>('/me/applications'),
  respond: (applicationId: string, request: AdmissionResponseRequest) =>
    httpClient.post<MyApplication>(`/me/applications/${encodeURIComponent(applicationId)}/response`, request),
}
