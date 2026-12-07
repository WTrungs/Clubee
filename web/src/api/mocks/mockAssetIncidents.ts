import type { FieldError } from '@/api/apiError'
import type { AssetIncident, IncidentKind, IncidentResolution } from '@/features/asset/model/assetTypes'
import { INCIDENT_PHOTOS_MAX } from '@/shared/lib/assetRules'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { db } from './db'
import type { DbAsset, DbAssetIncident, DbAssetLoan } from './seed/assetSeed'
import { pushAssetHistory } from './mockAssets'
import { newId } from './mockHttp'
import { personRef } from './mockMembers'
import { nowIso } from './mockTime'

export const INCIDENT_RESOLUTIONS: IncidentResolution[] = ['REPAIR', 'COMPENSATE', 'DISPOSE', 'RECORD']
const RESOLUTION_LABELS: Record<IncidentResolution, string> = { REPAIR: 'Sửa chữa', COMPENSATE: 'Người mượn đền bù', DISPOSE: 'Thanh lý', RECORD: 'Ghi nhận' }

export function toAssetIncident(incident: DbAssetIncident): AssetIncident {
  return {
    id: incident.id,
    asset: { id: incident.assetId, name: incident.assetName },
    loanId: incident.loanId,
    borrower: incident.borrowerId && incident.borrowerName ? { id: incident.borrowerId, fullName: incident.borrowerName } : null,
    kind: incident.kind,
    quantity: incident.quantity,
    description: incident.description,
    photoUrls: incident.photoUrls,
    resolution: incident.resolution,
    resolutionNote: incident.resolutionNote,
    reportedBy: { id: incident.reportedBy, fullName: incident.reportedByName },
    reportedAt: incident.reportedAt,
  }
}

/** Kiểm hướng xử lý, ghi chú và ảnh (ảnh của chính người ghi, cùng CLB, chưa dùng). */
export function incidentExtrasErrors(clubId: string, userId: string, body: { resolution?: unknown; resolutionNote?: unknown; photoIds?: unknown }, prefix = ''): FieldError[] {
  const note = typeof body.resolutionNote === 'string' ? body.resolutionNote.trim() : ''
  const photoIds = Array.isArray(body.photoIds) ? body.photoIds : []
  const photosOk = photoIds.length <= INCIDENT_PHOTOS_MAX && photoIds.every((id) => db.incidentPhotos.some((photo) => photo.id === id && photo.clubId === clubId && photo.uploadedBy === userId && !photo.used))
  return [
    ...(!INCIDENT_RESOLUTIONS.includes(body.resolution as IncidentResolution) ? [{ field: `${prefix}resolution`, message: 'Chọn hướng xử lý.' }] : []),
    ...(note.length > REASON_MAX ? [{ field: `${prefix}resolutionNote`, message: `Ghi chú tối đa ${REASON_MAX} ký tự.` }] : []),
    ...(!photosOk ? [{ field: `${prefix}photoIds`, message: `Tối đa ${INCIDENT_PHOTOS_MAX} ảnh đã tải lên của bạn.` }] : []),
  ]
}

export const descriptionOk = (text: string) => text.length >= REASON_MIN && text.length <= REASON_MAX

interface RecordIncidentInput {
  kind: IncidentKind
  quantity: number
  description: string
  resolution: IncidentResolution
  resolutionNote: string | null
  photoIds: string[]
  loan?: DbAssetLoan
}

/** Ghi sự cố, dùng ảnh đã tải; không đổi số chiếc (nơi gọi tự chuyển chiếc Tốt sang Hỏng, Mất). */
export function recordIncident(asset: DbAsset, input: RecordIncidentInput, userId: string, at = nowIso()): DbAssetIncident {
  const photos = db.incidentPhotos.filter((photo) => input.photoIds.includes(photo.id))
  for (const photo of photos) photo.used = true
  const incident: DbAssetIncident = {
    id: newId('inc'),
    clubId: asset.clubId,
    assetId: asset.id,
    assetName: asset.name,
    loanId: input.loan?.id ?? null,
    borrowerId: input.loan?.borrowerId ?? null,
    borrowerName: input.loan?.borrowerName ?? null,
    kind: input.kind,
    quantity: input.quantity,
    description: input.description,
    photoUrls: photos.map((photo) => photo.dataUrl),
    resolution: input.resolution,
    resolutionNote: input.resolutionNote,
    reportedBy: userId,
    reportedByName: personRef(userId).fullName,
    reportedAt: at,
  }
  db.assetIncidents.push(incident)
  const whose = input.loan ? ` khi ${input.loan.borrowerName} mượn` : ''
  pushAssetHistory(asset, userId, { kind: 'INCIDENT', summary: `${input.kind === 'DAMAGED' ? 'Hỏng' : 'Mất'} ${input.quantity} chiếc${whose}. Hướng xử lý: ${RESOLUTION_LABELS[input.resolution]}`, note: input.description }, at)
  return incident
}
