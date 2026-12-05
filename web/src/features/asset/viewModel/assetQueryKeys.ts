import type { AssetQuery, LoanQuery } from '../model/assetTypes'

export const assetQueryKeys = {
  all: (clubId: string) => ['assets', clubId] as const,
  list: (clubId: string, query: AssetQuery) => ['assets', clubId, 'list', query] as const,
  detail: (clubId: string, assetId: string) => ['assets', clubId, 'detail', assetId] as const,
  loans: (clubId: string, query: LoanQuery) => ['assets', clubId, 'loans', query] as const,
  loan: (clubId: string, loanId: string) => ['assets', clubId, 'loan', loanId] as const,
  loanPrograms: (clubId: string) => ['assets', clubId, 'loanPrograms'] as const,
  incidents: (clubId: string, query: { assetId?: string; page?: number }) => ['assets', clubId, 'incidents', query] as const,
  custodians: (clubId: string) => ['assets', clubId, 'custodians'] as const,
}
