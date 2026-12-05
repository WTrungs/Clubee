import type { AssetAction, AssetDetail, AssetQuantities, AssetSummary } from '@/features/asset/model/assetTypes'
import { ASSET_CONDITION_KEYS, ASSET_CONDITION_LABELS, quantityTotal } from '@/shared/lib/assetRules'
import { db } from './db'
import type { DbAsset, DbAssetHistory, DbAssetLoan } from './seed/assetSeed'
import { availableBetween, peakUsage } from './assetLoanSchedule'
import { can } from './mockAccess'
import { isActiveMember, personRef } from './mockMembers'
import { nowIso, vnToday } from './mockTime'

/** Quyền Quản lý tài sản theo role của CLB, mặc định ban chủ nhiệm (FR-AST-01, 03, 04). */
export const managesAssets = (userId: string, clubId: string, code: `AST-${string}` = 'AST-01') => can(userId, clubId, code)

export const loansOf = (assetId: string): DbAssetLoan[] => db.assetLoans.filter((loan) => loan.assetId === assetId)

export const heldLoansOf = (assetId: string, exceptId?: string): DbAssetLoan[] => loansOf(assetId).filter((loan) => loan.status === 'ON_LOAN' && loan.id !== exceptId)

export const pendingLoansOf = (assetId: string): DbAssetLoan[] => loansOf(assetId).filter((loan) => loan.status === 'PENDING')

export const onLoanOf = (assetId: string, today = vnToday()) => heldLoansOf(assetId).reduce((sum, loan) => sum + (loan.borrowOn <= today ? loan.quantity : 0), 0)

export const availableIn = (asset: DbAsset, from: string, to: string, exceptId?: string, today = vnToday()) => availableBetween(asset.quantities.good, heldLoansOf(asset.id, exceptId), from, to, today)

export const availableOf = (asset: DbAsset, today = vnToday()) => availableIn(asset, today, today, undefined, today)

export function committedOf(assetId: string, today = vnToday()): number {
  const held = heldLoansOf(assetId)
  const last = held.reduce((max, loan) => (loan.dueOn > max ? loan.dueOn : max), today)
  return peakUsage(held, today, last, today)
}

export const incidentRoomOf = (asset: DbAsset, today = vnToday()) => Math.max(0, asset.quantities.good - committedOf(asset.id, today))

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
  const free = incidentRoomOf(asset)
  return [
    ...(manages ? (['EDIT'] as const) : []),
    ...(isActiveMember(viewerId, asset.clubId) && asset.quantities.good > 0 ? (['REQUEST_LOAN'] as const) : []),
    ...(managesAssets(viewerId, asset.clubId, 'AST-04') && free > 0 ? (['RECORD_INCIDENT'] as const) : []),
  ]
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
