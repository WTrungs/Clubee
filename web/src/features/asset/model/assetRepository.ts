import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type { AssetDetail, AssetIncident, AssetLoan, AssetQuery, AssetRequest, AssetSummary, CustodianCandidate, IncidentPhotoRef, IncidentRequest, LoanProgramOption, LoanQuery, LoanRequest, ReturnLoanRequest, UpdateAssetRequest } from './assetTypes'

const club = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}`
const one = (clubId: string, assetId: string) => `${club(clubId)}/assets/${encodeURIComponent(assetId)}`
const loan = (clubId: string, loanId: string) => `${club(clubId)}/asset-loans/${encodeURIComponent(loanId)}`

/** FR-AST-01..04: tài sản, lượt mượn, sự cố của CLB. */
export const assetRepository = {
  list: (clubId: string, query: AssetQuery) => httpClient.get<Page<AssetSummary>>(`${club(clubId)}/assets`, { query: { q: query.q, category: query.category, page: query.page, size: query.size } }),
  get: (clubId: string, assetId: string) => httpClient.get<AssetDetail>(one(clubId, assetId)),
  create: (clubId: string, request: AssetRequest) => httpClient.post<AssetDetail>(`${club(clubId)}/assets`, request),
  update: (clubId: string, assetId: string, request: UpdateAssetRequest) => httpClient.patch<AssetDetail>(one(clubId, assetId), request),
  requestLoan: (clubId: string, assetId: string, request: LoanRequest) => httpClient.post<AssetLoan>(`${one(clubId, assetId)}/loans`, request),
  loans: (clubId: string, query: LoanQuery) =>
    httpClient.get<Page<AssetLoan>>(`${club(clubId)}/asset-loans`, {
      query: { status: query.status, mine: query.mine || undefined, overdue: query.overdue || undefined, assetId: query.assetId, kind: query.kind, page: query.page },
    }),
  loanPrograms: (clubId: string) => httpClient.get<LoanProgramOption[]>(`${club(clubId)}/asset-loan-programs`),
  getLoan: (clubId: string, loanId: string) => httpClient.get<AssetLoan>(loan(clubId, loanId)),
  approveLoan: (clubId: string, loanId: string, version: number, acknowledgeConflicts = false) =>
    httpClient.post<AssetLoan>(`${loan(clubId, loanId)}/approval`, { version, ...(acknowledgeConflicts ? { acknowledgeConflicts: true } : {}) }),
  withdrawLoan: (clubId: string, loanId: string, version: number) => httpClient.post<AssetLoan>(`${loan(clubId, loanId)}/withdrawal`, { version }),
  rejectLoan: (clubId: string, loanId: string, reason: string, version: number) => httpClient.post<AssetLoan>(`${loan(clubId, loanId)}/rejection`, { reason, version }),
  returnLoan: (clubId: string, loanId: string, request: ReturnLoanRequest) => httpClient.post<AssetLoan>(`${loan(clubId, loanId)}/return`, request),
  uploadIncidentPhoto: (clubId: string, file: File) => {
    const form = new FormData()
    form.append('file', file)
    return httpClient.post<IncidentPhotoRef>(`${club(clubId)}/asset-incident-photos`, form)
  },
  recordIncident: (clubId: string, assetId: string, request: IncidentRequest) => httpClient.post<AssetIncident>(`${one(clubId, assetId)}/incidents`, request),
  incidents: (clubId: string, query: { assetId?: string; page?: number }) => httpClient.get<Page<AssetIncident>>(`${club(clubId)}/asset-incidents`, { query: { assetId: query.assetId, page: query.page } }),
  custodianCandidates: (clubId: string) => httpClient.get<CustodianCandidate[]>(`${club(clubId)}/asset-custodian-candidates`),
}
