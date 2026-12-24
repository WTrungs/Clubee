import { httpClient } from '@/api/httpClient'
import type { PresidencyCandidate, PresidencyTransferRequest } from './presidencyTransferTypes'

const base = '/admin/presidency-transfer-requests'
const requestPath = (id: string) => `${base}/${encodeURIComponent(id)}`

export const presidencyTransferRepository = {
  create: (clubId: string, reason: string) => httpClient.post<PresidencyTransferRequest>(`/clubs/${encodeURIComponent(clubId)}/presidency-transfer-requests`, { reason }),
  list: () => httpClient.get<PresidencyTransferRequest[]>(base),
  candidates: (id: string) => httpClient.get<PresidencyCandidate[]>(`${requestPath(id)}/candidates`),
  complete: (id: string, accountId: string) => httpClient.post<PresidencyTransferRequest>(`${requestPath(id)}/completion`, { accountId }),
}
