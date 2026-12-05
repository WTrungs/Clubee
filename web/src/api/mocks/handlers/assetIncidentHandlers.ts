import { http, HttpResponse } from 'msw'
import type { IncidentKind, IncidentRequest } from '@/features/asset/model/assetTypes'
import { isValidCount } from '@/shared/lib/assetRules'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { imageContentType, validateImageFile } from '@/shared/lib/validateImageFile'
import { db } from '../db'
import { incidentRoomOf, managesAssets } from '../mockAssets'
import { descriptionOk, incidentExtrasErrors, recordIncident, toAssetIncident } from '../mockAssetIncidents'
import { API, currentUser, fileToDataUrl, networkDelay, newId, paginate, problem, writer } from '../mockHttp'
import { canAccessClub } from '../mockMembers'
import { nowIso } from '../mockTime'
import { assetNotFound, assetOf, notAssetManager, notMember } from './assetHandlers'

const KINDS: IncidentKind[] = ['DAMAGED', 'LOST']

export const assetIncidentHandlers = [
  http.post(`${API}/clubs/:clubId/asset-incident-photos`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    // Kiểm quyền trước khi đọc tệp.
    if (!managesAssets(user.value.id, clubId, 'AST-04')) return notAssetManager(clubId, 'AST-04')
    const file = (await request.formData()).get('file')
    if (!(file instanceof File)) return problem(400, 'Thiếu tệp ảnh.', 'VALIDATION')
    const invalid = validateImageFile(file, 'Ảnh sự cố')
    if (invalid) return problem(400, invalid, 'INVALID_FILE')
    const photo = { id: newId('incp'), clubId, uploadedBy: user.value.id, name: file.name, dataUrl: await fileToDataUrl(file, imageContentType(file.name) ?? file.type), used: false }
    db.incidentPhotos.push(photo)
    return HttpResponse.json({ id: photo.id, name: photo.name }, { status: 201 })
  }),

  http.post(`${API}/clubs/:clubId/assets/:assetId/incidents`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const asset = assetOf(clubId, params.assetId)
    if (!asset) return assetNotFound()
    if (!managesAssets(user.value.id, clubId, 'AST-04')) return notAssetManager(clubId, 'AST-04')
    const body = (await request.json()) as Partial<IncidentRequest>
    const description = (body.description ?? '').trim()
    const errors = [
      ...(!KINDS.includes(body.kind as IncidentKind) ? [{ field: 'kind', message: 'Chọn hỏng hoặc mất.' }] : []),
      ...(!isValidCount(body.quantity) || body.quantity < 1 ? [{ field: 'quantity', message: 'Số chiếc ít nhất là 1.' }] : []),
      ...(!descriptionOk(description) ? [{ field: 'description', message: `Mô tả từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }] : []),
      ...incidentExtrasErrors(clubId, user.value.id, body),
    ]
    const free = incidentRoomOf(asset)
    if (!errors.some((error) => error.field === 'quantity') && (body.quantity ?? 0) > free) {
      return problem(
        422,
        free === 0 ? 'Không còn chiếc Tốt nào ngoài số đang cho mượn hoặc đã giữ cho lượt đã duyệt.' : `Chỉ còn ${free} chiếc Tốt ngoài số đang cho mượn hoặc đã giữ cho lượt đã duyệt; chiếc đang cho mượn ghi sự cố lúc nhận trả.`,
        'NOT_ENOUGH_AVAILABLE',
      )
    }
    if (errors.length > 0) return problem(400, 'Sự cố chưa hợp lệ.', 'VALIDATION', errors)
    const kind = body.kind as IncidentKind
    const quantity = body.quantity as number
    const at = nowIso()
    asset.quantities = { ...asset.quantities, good: asset.quantities.good - quantity, ...(kind === 'DAMAGED' ? { damaged: asset.quantities.damaged + quantity } : { lost: asset.quantities.lost + quantity }) }
    asset.version += 1
    const incident = recordIncident(asset, { kind, quantity, description, resolution: body.resolution as IncidentRequest['resolution'], resolutionNote: body.resolutionNote?.trim() || null, photoIds: body.photoIds ?? [] }, user.value.id, at)
    return HttpResponse.json(toAssetIncident(incident), { status: 201 })
  }),

  http.get(`${API}/clubs/:clubId/asset-incidents`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!managesAssets(user.value.id, clubId, 'AST-04')) return notAssetManager(clubId, 'AST-04')
    const url = new URL(request.url)
    const assetId = url.searchParams.get('assetId')
    const rows = db.assetIncidents
      .filter((incident) => incident.clubId === clubId && (!assetId || incident.assetId === assetId))
      .toSorted((a, b) => b.reportedAt.localeCompare(a.reportedAt))
      .map(toAssetIncident)
    return HttpResponse.json(paginate(rows, url, 20))
  }),
]
