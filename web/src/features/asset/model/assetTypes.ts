import type { PersonRef } from '@/api/commonTypes'
import type { AssetConditionKey } from '@/shared/lib/assetRules'

export type AssetCategory = 'INSTRUMENT' | 'AUDIO_LIGHTING' | 'ELECTRONICS' | 'FURNITURE' | 'COSTUME' | 'SPORTS' | 'STATIONERY' | 'OTHER'

/** Số chiếc theo từng tình trạng; số mượn được trong một khoảng ngày = Tốt − số lớn nhất bị giữ trong khoảng đó (BR-AST-01). */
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
  size?: number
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

/** ST-LOAN: Chờ duyệt → Đang mượn → Đã trả; Chờ duyệt → Bị từ chối hoặc Đã rút. Quá hạn là cờ. */
export type AssetLoanStatus = 'PENDING' | 'ON_LOAN' | 'RETURNED' | 'REJECTED' | 'WITHDRAWN'

export type LoanAction = 'APPROVE' | 'REJECT' | 'RECEIVE_RETURN' | 'WITHDRAW'

export type LoanProgramType = 'EVENT' | 'SESSION'

export type LoanKind = 'PROGRAM' | 'PERSONAL'

export interface LoanProgram {
  type: LoanProgramType
  id: string
  name: string
}

export interface LoanProgramOption extends LoanProgram {
  startOn: string
  endOn: string
}

export interface LoanBlocker {
  id: string
  borrower: PersonRef
  quantity: number
  borrowOn: string
  dueOn: string
  status: AssetLoanStatus
  program: LoanProgram | null
}

export interface LoanPriority {
  rank: number
  total: number
  enough: boolean
  blockers: LoanBlocker[]
}

export interface ReturnedCounts {
  good: number
  damaged: number
  lost: number
}

/** FR-AST-02, 03: một lượt mượn; tên tài sản, người mượn chụp lúc gửi yêu cầu (BR-DATA-02). */
export interface AssetLoan {
  id: string
  asset: { id: string; name: string }
  borrower: PersonRef
  borrowerDepartment: string | null
  program: LoanProgram | null
  quantity: number
  purpose: string
  borrowOn: string
  dueOn: string
  status: AssetLoanStatus
  overdue: boolean
  awaitingPickup: boolean
  requestedAt: string
  decidedBy: PersonRef | null
  decidedAt: string | null
  rejectReason: string | null
  returnedAt: string | null
  returnedBy: PersonRef | null
  returned: ReturnedCounts | null
  returnNote: string | null
  withdrawnAt: string | null
  priority: LoanPriority | null
  approveConflicts: LoanBlocker[]
  incidentCount: number
  allowedActions: LoanAction[]
  version: number
  actionRequired: boolean
}

export interface LoanQuery {
  status?: AssetLoanStatus
  /** Chỉ lượt của chính mình; người không quản lý tài sản luôn chỉ thấy lượt của mình. */
  mine?: boolean
  overdue?: boolean
  assetId?: string
  kind?: LoanKind
  page?: number
}

export interface LoanRequest {
  quantity: number
  purpose: string
  borrowOn: string
  dueOn: string
  programType?: LoanProgramType | null
  programId?: string | null
}

export interface ReturnLoanRequest extends ReturnedCounts {
  note: string | null
  /** Bắt buộc khi có chiếc hỏng, mất (FR-AST-04). */
  incident?: ReturnIncidentInput | null
  version: number
}

export type IncidentKind = 'DAMAGED' | 'LOST'

/** Hướng xử lý chọn lúc ghi sự cố; mức đền bù do CLB tự quyết theo nội quy. */
export type IncidentResolution = 'REPAIR' | 'COMPENSATE' | 'DISPOSE' | 'RECORD'

/** FR-AST-04: sự cố chỉ ghi thêm, không sửa, không xóa. */
export interface AssetIncident {
  id: string
  asset: { id: string; name: string }
  loanId: string | null
  borrower: PersonRef | null
  kind: IncidentKind
  quantity: number
  description: string
  photoUrls: string[]
  resolution: IncidentResolution
  resolutionNote: string | null
  reportedBy: PersonRef
  reportedAt: string
}

export interface IncidentRequest {
  kind: IncidentKind
  quantity: number
  description: string
  resolution: IncidentResolution
  resolutionNote: string | null
  photoIds: string[]
}

/** Phần sự cố gửi kèm khi nhận trả có chiếc hỏng, mất; mô tả lấy từ `note` của lượt trả. */
export interface ReturnIncidentInput {
  resolution: IncidentResolution
  resolutionNote: string | null
  photoIds: string[]
}

export interface IncidentPhotoRef {
  id: string
  name: string
}
