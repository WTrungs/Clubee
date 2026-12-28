import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type { ClubDirectoryEntry, ClubDirectoryQuery } from './clubTypes'

export const clubRepository = {
  directory: (query: ClubDirectoryQuery) =>
    httpClient.get<Page<ClubDirectoryEntry>>('/clubs', { query: { q: query.q, page: query.page, size: query.size } }),
}
