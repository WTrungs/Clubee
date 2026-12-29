import { z } from 'zod'
import { formatMoneyInput, parseMoney } from '@/shared/format/formatMoney'
import { ASSET_CONDITION_KEYS, ASSET_LOCATION_MAX, ASSET_NAME_MAX, ASSET_NAME_MIN, ASSET_NOTE_MAX, ASSET_QUANTITY_MAX, ASSET_VALUE_MAX } from '@/shared/lib/assetRules'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import type { AssetCategory, AssetDetail, AssetQuantities, AssetRequest } from '../model/assetTypes'

/** Ô số chiếc chỉ nhận chữ số liền, tối đa 4 chữ số; còn lại trả null. */
export function parseQuantity(text: string): number | null {
  const compact = text.trim()
  return /^\d{1,4}$/.test(compact) && Number(compact) <= ASSET_QUANTITY_MAX ? Number(compact) : null
}

const quantityField = z.string().refine((text) => parseQuantity(text) !== null, 'Từ 0 đến 9.999.')

export const assetFormSchema = z
  .object({
    name: z.string().trim().min(ASSET_NAME_MIN, `Tên cần ít nhất ${ASSET_NAME_MIN} ký tự.`).max(ASSET_NAME_MAX, `Tên tối đa ${ASSET_NAME_MAX} ký tự.`),
    category: z.string().min(1, 'Chọn loại tài sản.'),
    unitValue: z.string().refine((text) => text.trim() === '' || ((parseMoney(text) ?? -1) >= 0 && (parseMoney(text) ?? 0) <= ASSET_VALUE_MAX), 'Nhập số tiền hợp lệ hoặc để trống.'),
    location: z.string().trim().min(1, 'Nhập vị trí lưu trữ.').max(ASSET_LOCATION_MAX, `Tối đa ${ASSET_LOCATION_MAX} ký tự.`),
    custodianId: z.string(),
    note: z.string().trim().max(ASSET_NOTE_MAX, `Ghi chú tối đa ${ASSET_NOTE_MAX} ký tự.`),
    good: quantityField,
    damaged: quantityField,
    lost: quantityField,
    disposed: quantityField,
    changeNote: z.string(),
    /** Số chiếc lúc mở form; null khi thêm mới. */
    baseline: z.custom<AssetQuantities | null>(),
  })
  .superRefine((values, context) => {
    const counts = quantitiesOf(values)
    if (ASSET_CONDITION_KEYS.every((key) => counts[key] === 0)) context.addIssue({ code: 'custom', path: ['good'], message: 'Tài sản cần ít nhất một chiếc.' })
    const changed = values.baseline !== null && ASSET_CONDITION_KEYS.some((key) => counts[key] !== values.baseline?.[key])
    const note = values.changeNote.trim()
    if (changed && (note.length < REASON_MIN || note.length > REASON_MAX)) {
      context.addIssue({ code: 'custom', path: ['changeNote'], message: `Ghi lý do đổi số chiếc, từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` })
    }
  })

export type AssetFormValues = z.infer<typeof assetFormSchema>

export function quantitiesOf(values: Pick<AssetFormValues, 'good' | 'damaged' | 'lost' | 'disposed'>): AssetQuantities {
  return {
    good: parseQuantity(values.good) ?? 0,
    damaged: parseQuantity(values.damaged) ?? 0,
    lost: parseQuantity(values.lost) ?? 0,
    disposed: parseQuantity(values.disposed) ?? 0,
  }
}

/** Số chiếc đã đổi so với lúc mở form thì cần ghi lý do. */
export const quantitiesChanged = (values: AssetFormValues) => values.baseline !== null && ASSET_CONDITION_KEYS.some((key) => quantitiesOf(values)[key] !== values.baseline?.[key])

export function toAssetFormValues(asset: AssetDetail | null): AssetFormValues {
  return {
    name: asset?.name ?? '',
    category: asset?.category ?? '',
    unitValue: asset?.unitValue !== null && asset?.unitValue !== undefined ? formatMoneyInput(String(asset.unitValue)) : '',
    location: asset?.location ?? '',
    custodianId: asset?.custodian?.id ?? '',
    note: asset?.note ?? '',
    good: String(asset?.quantities.good ?? 1),
    damaged: String(asset?.quantities.damaged ?? 0),
    lost: String(asset?.quantities.lost ?? 0),
    disposed: String(asset?.quantities.disposed ?? 0),
    changeNote: '',
    baseline: asset ? { ...asset.quantities } : null,
  }
}

export function toAssetRequest(values: AssetFormValues): AssetRequest {
  return {
    name: values.name.trim(),
    category: values.category as AssetCategory,
    unitValue: values.unitValue.trim() === '' ? null : parseMoney(values.unitValue),
    location: values.location.trim(),
    custodianId: values.custodianId || null,
    note: values.note.trim(),
    quantities: quantitiesOf(values),
  }
}

/** Lỗi ô của máy chủ (`quantities.good`) về tên ô trong form. */
export const ASSET_SERVER_FIELD_RENAME = { 'quantities.good': 'good', 'quantities.damaged': 'damaged', 'quantities.lost': 'lost', 'quantities.disposed': 'disposed' } as const
