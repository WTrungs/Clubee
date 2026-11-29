import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type { ClubDetail, ClubDirectoryEntry, ClubDirectoryQuery } from './clubTypes'

export const clubRepository = {
  getClub: (clubId: string) => httpClient.get<ClubDetail>(`/clubs/${encodeURIComponent(clubId)}`),
  directory: (query: ClubDirectoryQuery) =>
    httpClient.get<Page<ClubDirectoryEntry>>('/clubs', { query: { q: query.q, page: query.page, size: query.size } }),
}
