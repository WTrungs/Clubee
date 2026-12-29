import { http, HttpResponse } from 'msw'
import type { FieldError } from '@/api/apiError'
import type { AssetCategory, AssetQuantities, AssetRequest, UpdateAssetRequest } from '@/features/asset/model/assetTypes'
import {
  ASSET_CONDITION_KEYS,
  ASSET_LOCATION_MAX,
  ASSET_NAME_MAX,
  ASSET_NAME_MIN,
  ASSET_NOTE_MAX,
  ASSET_VALUE_MAX,
  isValidCount,
  quantityTotal,
} from '@/shared/lib/assetRules'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { db } from '../db'
import type { DbAsset } from '../seed/assetSeed'
import { forbidden } from '../mockAccess'
import { committedOf, managesAssets, pushAssetHistory, quantityChangeSummary, toAssetDetail, toAssetSummary } from '../mockAssets'
import { API, currentUser, matchesKeyword, networkDelay, newId, paginate, problem, writer } from '../mockHttp'
import { canAccessClub, eligibleMembers, isActiveMember, personRef } from '../mockMembers'
import { nowIso } from '../mockTime'

export const ASSET_CATEGORIES: AssetCategory[] = ['INSTRUMENT', 'AUDIO_LIGHTING', 'ELECTRONICS', 'FURNITURE', 'COSTUME', 'SPORTS', 'STATIONERY', 'OTHER']

export const notMember = () => problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
export const assetNotFound = () => problem(404, 'Không tìm thấy tài sản.', 'ASSET_NOT_FOUND')
export const notAssetManager = (clubId: string, code: `AST-${string}` = 'AST-01') => forbidden(clubId, code, 'quản lý tài sản')
const conflict = () => problem(409, 'Tài sản vừa được người khác cập nhật. Tải lại để xem số liệu mới nhất.', 'VERSION_CONFLICT')

export const assetOf = (clubId: string, assetId: unknown) => db.assets.find((asset) => asset.id === assetId && asset.clubId === clubId)

const byName = (a: DbAsset, b: DbAsset) => a.name.localeCompare(b.name, 'vi')

interface ParsedAsset {
  value: Omit<AssetRequest, 'quantities'> & { quantities: AssetQuantities }
  errors: FieldError[]
}

function parseAsset(clubId: string, body: Partial<AssetRequest>): ParsedAsset {
  const name = (body.name ?? '').trim()
  const location = (body.location ?? '').trim()
  const note = (body.note ?? '').trim()
  const quantities = (body.quantities ?? {}) as Partial<AssetQuantities>
  const custodianId = body.custodianId ?? null
  const errors: FieldError[] = [
    ...(name.length < ASSET_NAME_MIN || name.length > ASSET_NAME_MAX ? [{ field: 'name', message: `Tên cần từ ${ASSET_NAME_MIN} đến ${ASSET_NAME_MAX} ký tự.` }] : []),
    ...(!ASSET_CATEGORIES.includes(body.category as AssetCategory) ? [{ field: 'category', message: 'Chọn loại tài sản.' }] : []),
    ...(location.length === 0 || location.length > ASSET_LOCATION_MAX ? [{ field: 'location', message: `Nhập vị trí lưu trữ, tối đa ${ASSET_LOCATION_MAX} ký tự.` }] : []),
    ...(note.length > ASSET_NOTE_MAX ? [{ field: 'note', message: `Ghi chú tối đa ${ASSET_NOTE_MAX} ký tự.` }] : []),
    ...(body.unitValue !== null && body.unitValue !== undefined && !isValidCount(body.unitValue, ASSET_VALUE_MAX) ? [{ field: 'unitValue', message: 'Giá trị là số tiền nguyên, không âm.' }] : []),
    ...ASSET_CONDITION_KEYS.filter((key) => !isValidCount(quantities[key])).map((key) => ({ field: `quantities.${key}`, message: 'Số chiếc từ 0 đến 9.999.' })),
    ...(custodianId !== null && !isActiveMember(custodianId, clubId) ? [{ field: 'custodianId', message: 'Người giữ phải là thành viên Thử việc hoặc Chính thức.' }] : []),
  ]
  const counts = Object.fromEntries(ASSET_CONDITION_KEYS.map((key) => [key, isValidCount(quantities[key]) ? quantities[key] : 0])) as AssetQuantities
  if (errors.length === 0 && quantityTotal(counts) === 0) errors.push({ field: 'quantities.good', message: 'Tài sản cần ít nhất một chiếc.' })
  return {
    value: { name, category: body.category as AssetCategory, unitValue: body.unitValue ?? null, location, custodianId, note, quantities: counts },
    errors,
  }
}

const sameQuantities = (a: AssetQuantities, b: AssetQuantities) => ASSET_CONDITION_KEYS.every((key) => a[key] === b[key])

const custodianLabel = (userId: string | null) => (userId ? personRef(userId).fullName : 'cất ở kho')

export const assetHandlers = [
  http.get(`${API}/clubs/:clubId/assets`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const url = new URL(request.url)
    const category = ASSET_CATEGORIES.find((candidate) => candidate === url.searchParams.get('category'))
    const q = url.searchParams.get('q')
    const rows = db.assets
      .filter((asset) => asset.clubId === clubId && (!category || asset.category === category))
      .filter((asset) => matchesKeyword(`${asset.name} ${asset.location}`, q))
      .toSorted(byName)
      .map((asset) => toAssetSummary(asset, user.value.id))
    return HttpResponse.json(paginate(rows, url, 20))
  }),

  http.get(`${API}/clubs/:clubId/assets/:assetId`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const asset = assetOf(clubId, params.assetId)
    if (!asset) return assetNotFound()
    return HttpResponse.json(toAssetDetail(asset, user.value.id))
  }),

  http.post(`${API}/clubs/:clubId/assets`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!managesAssets(user.value.id, clubId)) return notAssetManager(clubId)
    const { value, errors } = parseAsset(clubId, (await request.json()) as Partial<AssetRequest>)
    if (errors.length > 0) return problem(400, 'Thông tin tài sản chưa hợp lệ.', 'VALIDATION', errors)
    const at = nowIso()
    const asset: DbAsset = { id: newId('ast'), clubId, ...value, createdBy: user.value.id, createdAt: at, updatedAt: at, history: [], version: 1 }
    pushAssetHistory(asset, user.value.id, { kind: 'CREATED', summary: `Nhập tài sản, ${quantityTotal(value.quantities)} chiếc`, note: null }, at)
    db.assets.push(asset)
    return HttpResponse.json(toAssetDetail(asset, user.value.id), { status: 201 })
  }),

  http.patch(`${API}/clubs/:clubId/assets/:assetId`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    const asset = assetOf(clubId, params.assetId)
    if (!asset) return assetNotFound()
    if (!managesAssets(user.value.id, clubId)) return notAssetManager(clubId)
    const body = (await request.json()) as Partial<UpdateAssetRequest>
    if (body.version !== asset.version) return conflict()
    const { value, errors } = parseAsset(clubId, body)
    const committed = committedOf(asset.id)
    if (errors.length === 0 && value.quantities.good < committed) {
      return problem(422, `Đang cho mượn hoặc đã giữ ${committed} chiếc cho lượt đã duyệt nên số chiếc Tốt không thể ít hơn ${committed}.`, 'QUANTITY_BELOW_ON_LOAN')
    }
    const quantitiesChanged = !sameQuantities(asset.quantities, value.quantities)
    const changeNote = (body.changeNote ?? '').trim()
    if (quantitiesChanged && (changeNote.length < REASON_MIN || changeNote.length > REASON_MAX)) {
      errors.push({ field: 'changeNote', message: `Ghi lý do đổi số chiếc, từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` })
    }
    if (errors.length > 0) return problem(400, 'Thông tin tài sản chưa hợp lệ.', 'VALIDATION', errors)
    const at = nowIso()
    if (quantitiesChanged) pushAssetHistory(asset, user.value.id, { kind: 'CONDITION', summary: quantityChangeSummary(asset.quantities, value.quantities), note: changeNote }, at)
    if (asset.custodianId !== value.custodianId) {
      pushAssetHistory(asset, user.value.id, { kind: 'CUSTODIAN', summary: `Người giữ: ${custodianLabel(asset.custodianId)} → ${custodianLabel(value.custodianId)}`, note: null }, at)
    }
    const edited = (['name', 'category', 'unitValue', 'location', 'note'] as const).some((key) => asset[key] !== value[key])
    if (edited) pushAssetHistory(asset, user.value.id, { kind: 'EDITED', summary: 'Sửa thông tin tài sản', note: null }, at)
    Object.assign(asset, value, { updatedAt: at, version: asset.version + 1 })
    return HttpResponse.json(toAssetDetail(asset, user.value.id))
  }),

  http.get(`${API}/clubs/:clubId/asset-custodian-candidates`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!managesAssets(user.value.id, clubId)) return notAssetManager(clubId)
    return HttpResponse.json(eligibleMembers(clubId, { keyword: new URL(request.url).searchParams.get('q') }))
  }),
]
