import type { AssetQuery } from '../model/assetTypes'

export const assetQueryKeys = {
  all: (clubId: string) => ['assets', clubId] as const,
  list: (clubId: string, query: AssetQuery) => ['assets', clubId, 'list', query] as const,
  detail: (clubId: string, assetId: string) => ['assets', clubId, 'detail', assetId] as const,
  custodians: (clubId: string) => ['assets', clubId, 'custodians'] as const,
}
