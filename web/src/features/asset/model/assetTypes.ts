import type { PersonRef } from '@/api/commonTypes'
import type { AssetConditionKey } from '@/shared/lib/assetRules'

export type AssetCategory = 'INSTRUMENT' | 'AUDIO_LIGHTING' | 'ELECTRONICS' | 'FURNITURE' | 'COSTUME' | 'SPORTS' | 'STATIONERY' | 'OTHER'

/** Số chiếc theo từng tình trạng; số mượn được = Tốt − đang cho mượn (BR-AST-01). */
export type AssetQuantities = Record<AssetConditionKey, number>

export type AssetAction = 'EDIT' | 'REQUEST_LOAN' | 'RECORD_INCIDENT'

export interface AssetSummary {
  id: string
  name: string
  category: AssetCategory
  quantities: AssetQuantities
  total: number
  onLoan: number
  available: number
  location: string
  custodian: PersonRef | null
  allowedActions: AssetAction[]
}

export type AssetHistoryKind = 'CREATED' | 'EDITED' | 'CONDITION' | 'CUSTODIAN' | 'LOAN_OUT' | 'RETURN' | 'INCIDENT'

/** FR-AST-01: lịch sử tình trạng và người giữ, họ tên chụp lúc ghi (BR-DATA-02). */
export interface AssetHistoryEntry {
  at: string
  by: PersonRef
  kind: AssetHistoryKind
  summary: string
  note: string | null
}

export interface AssetDetail extends AssetSummary {
  /** Chỉ người quản lý tài sản thấy giá trị và lịch sử; người khác nhận null, mảng rỗng. */
  unitValue: number | null
  totalValue: number | null
  note: string
  createdAt: string
  updatedAt: string
  history: AssetHistoryEntry[]
  version: number
}

export interface AssetQuery {
  q?: string
  category?: AssetCategory
  page?: number
}

export interface AssetRequest {
  name: string
  category: AssetCategory
  unitValue: number | null
  location: string
  custodianId: string | null
  note: string
  quantities: AssetQuantities
}

export interface UpdateAssetRequest extends AssetRequest {
  /** Bắt buộc khi đổi số chiếc theo tình trạng. */
  changeNote: string | null
  version: number
}

export interface CustodianCandidate {
  id: string
  fullName: string
  departmentName: string | null
}

/** ST-LOAN: Chờ duyệt → Đang mượn → Đã trả; Chờ duyệt → Bị từ chối. Quá hạn là cờ. */
export type AssetLoanStatus = 'PENDING' | 'ON_LOAN' | 'RETURNED' | 'REJECTED'
