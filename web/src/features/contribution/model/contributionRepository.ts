import { httpClient } from '@/api/httpClient'
import type { ContributionRulesView, UpdateContributionRulesRequest } from './contributionTypes'

const club = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}`

/** FR-KPI-01..05: điểm đóng góp của CLB. */
export const contributionRepository = {
  rules: (clubId: string) => httpClient.get<ContributionRulesView>(`${club(clubId)}/contribution-rules`),
  updateRules: (clubId: string, request: UpdateContributionRulesRequest) => httpClient.put<ContributionRulesView>(`${club(clubId)}/contribution-rules`, request),
}
