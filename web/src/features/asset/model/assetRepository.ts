import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type { AssetDetail, AssetQuery, AssetRequest, AssetSummary, CustodianCandidate, UpdateAssetRequest } from './assetTypes'

const club = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}`
const one = (clubId: string, assetId: string) => `${club(clubId)}/assets/${encodeURIComponent(assetId)}`

/** FR-AST-01..04: tài sản, lượt mượn, sự cố của CLB. */
export const assetRepository = {
  list: (clubId: string, query: AssetQuery) => httpClient.get<Page<AssetSummary>>(`${club(clubId)}/assets`, { query: { q: query.q, category: query.category, page: query.page } }),
  get: (clubId: string, assetId: string) => httpClient.get<AssetDetail>(one(clubId, assetId)),
  create: (clubId: string, request: AssetRequest) => httpClient.post<AssetDetail>(`${club(clubId)}/assets`, request),
  update: (clubId: string, assetId: string, request: UpdateAssetRequest) => httpClient.patch<AssetDetail>(one(clubId, assetId), request),
  custodianCandidates: (clubId: string) => httpClient.get<CustodianCandidate[]>(`${club(clubId)}/asset-custodian-candidates`),
}
