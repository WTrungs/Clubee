import { httpClient } from '@/api/httpClient'
import type { NavCounts } from './navCountTypes'

export const navCountRepository = {
  get: (clubId?: string) => httpClient.get<NavCounts>('/me/nav-counts', { query: clubId ? { clubId } : {} }),
}
