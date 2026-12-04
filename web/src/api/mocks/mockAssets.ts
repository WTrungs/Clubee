import type { AssetAction, AssetDetail, AssetQuantities, AssetSummary } from '@/features/asset/model/assetTypes'
import { ASSET_CONDITION_KEYS, ASSET_CONDITION_LABELS, quantityTotal } from '@/shared/lib/assetRules'
import { db } from './db'
import type { DbAsset, DbAssetHistory, DbAssetLoan } from './seed/assetSeed'
import { can } from './mockAccess'
import { isActiveMember, personRef } from './mockMembers'
import { nowIso, vnToday } from './mockTime'

/** Quyền Quản lý tài sản theo role của CLB, mặc định ban chủ nhiệm (FR-AST-01, 03, 04). */
export const managesAssets = (userId: string, clubId: string, code: `AST-${string}` = 'AST-01') => can(userId, clubId, code)

export const loansOf = (assetId: string): DbAssetLoan[] => db.assetLoans.filter((loan) => loan.assetId === assetId)

export const onLoanOf = (assetId: string) => loansOf(assetId).reduce((sum, loan) => sum + (loan.status === 'ON_LOAN' ? loan.quantity : 0), 0)

/** Số chiếc Tốt chưa cho mượn (BR-AST-01). */
export const availableOf = (asset: DbAsset) => Math.max(0, asset.quantities.good - onLoanOf(asset.id))

export const isLoanOverdue = (loan: DbAssetLoan, today = vnToday()) => loan.status === 'ON_LOAN' && loan.dueOn < today

export function pushAssetHistory(asset: DbAsset, userId: string, entry: Omit<DbAssetHistory, 'at' | 'by' | 'byName'>, at = nowIso()): void {
  asset.history.push({ at, by: userId, byName: personRef(userId).fullName, ...entry })
  asset.updatedAt = at
}

/** Ví dụ "Tốt 5 → 4, Hỏng 1 → 2". */
export function quantityChangeSummary(from: AssetQuantities, to: AssetQuantities): string {
  return ASSET_CONDITION_KEYS.filter((key) => from[key] !== to[key])
    .map((key) => `${ASSET_CONDITION_LABELS[key]} ${from[key]} → ${to[key]}`)
    .join(', ')
}

function assetActions(asset: DbAsset, viewerId: string): AssetAction[] {
  const manages = managesAssets(viewerId, asset.clubId)
  const free = availableOf(asset)
  return [...(manages ? (['EDIT'] as const) : []), ...(isActiveMember(viewerId, asset.clubId) && free > 0 ? (['REQUEST_LOAN'] as const) : []), ...(managesAssets(viewerId, asset.clubId, 'AST-04') && free > 0 ? (['RECORD_INCIDENT'] as const) : [])]
}

export function toAssetSummary(asset: DbAsset, viewerId: string): AssetSummary {
  return {
    id: asset.id,
    name: asset.name,
    category: asset.category,
    quantities: { ...asset.quantities },
    total: quantityTotal(asset.quantities),
    onLoan: onLoanOf(asset.id),
    available: availableOf(asset),
    location: asset.location,
    custodian: asset.custodianId ? personRef(asset.custodianId) : null,
    allowedActions: assetActions(asset, viewerId),
  }
}

/** Giá trị và lịch sử chỉ cho người quản lý tài sản. */
export function toAssetDetail(asset: DbAsset, viewerId: string): AssetDetail {
  const manages = managesAssets(viewerId, asset.clubId)
  const held = asset.quantities.good + asset.quantities.damaged
  return {
    ...toAssetSummary(asset, viewerId),
    unitValue: manages ? asset.unitValue : null,
    totalValue: manages && asset.unitValue !== null ? asset.unitValue * held : null,
    note: asset.note,
    createdAt: asset.createdAt,
    updatedAt: asset.updatedAt,
    history: manages ? asset.history.toSorted((a, b) => b.at.localeCompare(a.at)).map((entry) => ({ at: entry.at, by: { id: entry.by, fullName: entry.byName }, kind: entry.kind, summary: entry.summary, note: entry.note })) : [],
    version: asset.version,
  }
}
