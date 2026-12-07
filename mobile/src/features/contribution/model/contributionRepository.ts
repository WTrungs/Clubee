import type { PersonRef } from '@/api/commonTypes'
import { httpClient } from '@/api/httpClient'
import type { PeriodQuery } from '@/features/report/model/reportTypes'

export type ContributionSource = 'ATTENDANCE' | 'ATTENDANCE_EDIT' | 'TASK' | 'EVENT_ROLE' | 'MANUAL'

export interface ContributionRecord {
  id: string
  person: PersonRef
  source: ContributionSource
  ref: { type: 'SESSION' | 'EVENT' | 'TASK'; id: string } | null
  refLabel: string
  detail: string
  points: number
  at: string
  adjustedBy: PersonRef | null
  reason: string | null
}

export interface ContributionSummary {
  person: PersonRef
  range: { from: string; to: string; label: string }
  total: number
  bySource: Array<{ source: ContributionSource; points: number; count: number }>
  records: ContributionRecord[]
}

export const contributionRepository = {
  mine: (clubId: string, period: PeriodQuery) =>
    httpClient.get<ContributionSummary>('/me/contributions', { query: { clubId, ...period } }),
}
