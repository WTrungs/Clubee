/** Giới hạn của tài sản, lượt mượn, sự cố (FR-AST-01..04), dùng chung cho form và mock. */
export const ASSET_NAME_MIN = 2
export const ASSET_NAME_MAX = 120
export const ASSET_LOCATION_MAX = 120
export const ASSET_NOTE_MAX = 500
export const ASSET_QUANTITY_MAX = 9999
export const ASSET_VALUE_MAX = 1_000_000_000
export const LOAN_MAX_DAYS = 90
export const INCIDENT_PHOTOS_MAX = 3

export type AssetConditionKey = 'good' | 'damaged' | 'lost' | 'disposed'

export const ASSET_CONDITION_KEYS: AssetConditionKey[] = ['good', 'damaged', 'lost', 'disposed']

export const ASSET_CONDITION_LABELS: Record<AssetConditionKey, string> = {
  good: 'Tốt',
  damaged: 'Hỏng',
  lost: 'Mất',
  disposed: 'Đã thanh lý',
}

export const quantityTotal = (quantities: Record<AssetConditionKey, number>) => ASSET_CONDITION_KEYS.reduce((sum, key) => sum + quantities[key], 0)

export const isValidCount = (value: unknown, max = ASSET_QUANTITY_MAX): value is number => typeof value === 'number' && Number.isInteger(value) && value >= 0 && value <= max
