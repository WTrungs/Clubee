import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import { collectPageContent } from '@/api/pagination'
import type { PeriodQuery } from '@/features/report/model/reportTypes'
/** Hợp đồng đề xuất trong HANDOFF_PERSON2; chưa có trong OpenAPI web. */
export interface ContributionEntry { id: string; source: 'SESSION' | 'EVENT' | 'TASK' | 'MANUAL'; title: string; points: number; at: string; reason: string | null }
export interface MyContributions extends Page<ContributionEntry> { totalPoints: number; classification: string | null }
export const contributionRepository = {
  mine: (clubId: string, period: PeriodQuery, page: number) => httpClient.get<MyContributions>(`/clubs/${encodeURIComponent(clubId)}/my-contributions`, { query: { ...period, page, size: 10 } }),
  inPeriod: async (clubId: string, period: PeriodQuery) => {
    const url = `/clubs/${encodeURIComponent(clubId)}/my-contributions`
    const first = await httpClient.get<MyContributions>(url, { query: { ...period, page: 0, size: 50 } })
    const content = await collectPageContent(first, (page) => httpClient.get<MyContributions>(url, { query: { ...period, page, size: 50 } }))
    return { content, totalPoints: first.totalPoints, classification: first.classification }
  },
}
