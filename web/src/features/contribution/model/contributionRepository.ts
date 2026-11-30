import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type { ExportFormat } from '@/shared/lib/exportFormat'
import type { ReportPeriodQuery, ReportRange } from '@/features/report/model/reportPeriodTypes'
import type {
  ContributionAdjustmentRequest,
  ContributionMemberRow,
  ContributionQuery,
  ContributionRecord,
  ContributionRulesView,
  ContributionSummary,
  Leaderboard,
  UpdateContributionRulesRequest,
} from './contributionTypes'

const club = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}`

/** FR-KPI-01..05: điểm đóng góp của CLB. */
export const contributionRepository = {
  rules: (clubId: string) => httpClient.get<ContributionRulesView>(`${club(clubId)}/contribution-rules`),
  mine: (clubId: string, period: ReportPeriodQuery) => httpClient.get<ContributionSummary>('/me/contributions', { query: { clubId, ...period } }),
  members: (clubId: string, query: ContributionQuery) => httpClient.get<Page<ContributionMemberRow> & { range: ReportRange }>(`${club(clubId)}/contributions`, { query: { ...query } }),
  member: (clubId: string, userId: string, period: ReportPeriodQuery) => httpClient.get<ContributionSummary>(`${club(clubId)}/contributions/${encodeURIComponent(userId)}`, { query: { ...period } }),
  adjust: (clubId: string, request: ContributionAdjustmentRequest) => httpClient.post<ContributionRecord>(`${club(clubId)}/contribution-adjustments`, request),
  leaderboard: (clubId: string, period: ReportPeriodQuery) => httpClient.get<Leaderboard>(`${club(clubId)}/contribution-leaderboard`, { query: { ...period } }),
  exportReport: (clubId: string, period: ReportPeriodQuery, format: ExportFormat) => httpClient.download(`${club(clubId)}/contribution-report/export`, { query: { ...period, format } }),
  updateRules: (clubId: string, request: UpdateContributionRulesRequest) => httpClient.put<ContributionRulesView>(`${club(clubId)}/contribution-rules`, request),
}
