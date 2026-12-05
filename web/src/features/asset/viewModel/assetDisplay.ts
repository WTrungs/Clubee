import { ASSET_CONDITION_KEYS, ASSET_CONDITION_LABELS, type AssetConditionKey } from '@/shared/lib/assetRules'
import type { Tone } from '@/shared/ui/tone'
import { formatDate } from '@/shared/format/formatDate'
import type { AssetCategory, AssetHistoryKind, AssetLoan, AssetLoanStatus, AssetQuantities, IncidentKind, IncidentResolution, LoanBlocker, LoanKind, LoanProgram } from '../model/assetTypes'

export const ASSET_CATEGORY_OPTIONS: Array<{ value: AssetCategory; label: string }> = [
  { value: 'INSTRUMENT', label: 'Nhạc cụ' },
  { value: 'AUDIO_LIGHTING', label: 'Âm thanh - ánh sáng' },
  { value: 'ELECTRONICS', label: 'Thiết bị điện tử' },
  { value: 'FURNITURE', label: 'Bàn ghế - dụng cụ' },
  { value: 'COSTUME', label: 'Trang phục - đạo cụ' },
  { value: 'SPORTS', label: 'Dụng cụ thể thao' },
  { value: 'STATIONERY', label: 'Văn phòng phẩm' },
  { value: 'OTHER', label: 'Khác' },
]

export const assetCategoryLabel = (category: AssetCategory) => ASSET_CATEGORY_OPTIONS.find((option) => option.value === category)?.label ?? category

export const CONDITION_TONES: Record<AssetConditionKey, Tone> = { good: 'success', damaged: 'warning', lost: 'danger', disposed: 'neutral' }

/** Các tình trạng có ít nhất một chiếc, theo thứ tự Tốt, Hỏng, Mất, Đã thanh lý. */
export function conditionParts(quantities: AssetQuantities): Array<{ key: AssetConditionKey; label: string; count: number; tone: Tone }> {
  return ASSET_CONDITION_KEYS.filter((key) => quantities[key] > 0).map((key) => ({ key, label: ASSET_CONDITION_LABELS[key], count: quantities[key], tone: CONDITION_TONES[key] }))
}

/** Câu số chiếc mượn được, ví dụ "Còn 3/5 chiếc mượn được". */
export function availabilityText(available: number, good: number, onLoan: number): string {
  if (good === 0) return 'Không còn chiếc nào dùng được'
  if (available === 0) return onLoan > 0 ? `Đã cho mượn hết ${onLoan} chiếc` : 'Không còn chiếc mượn được'
  return onLoan > 0 ? `Còn ${available}/${good} chiếc mượn được, ${onLoan} đang cho mượn` : `Còn ${available} chiếc mượn được`
}

export const HISTORY_KIND_LABELS: Record<AssetHistoryKind, string> = {
  CREATED: 'Nhập tài sản',
  EDITED: 'Sửa thông tin',
  CONDITION: 'Đổi tình trạng',
  CUSTODIAN: 'Đổi người giữ',
  LOAN_OUT: 'Cho mượn',
  RETURN: 'Nhận trả',
  INCIDENT: 'Sự cố',
}

export const LOAN_STATUS_DISPLAY: Record<AssetLoanStatus, { label: string; tone: Tone }> = {
  PENDING: { label: 'Chờ duyệt', tone: 'warning' },
  ON_LOAN: { label: 'Đang mượn', tone: 'progress' },
  RETURNED: { label: 'Đã trả', tone: 'success' },
  REJECTED: { label: 'Bị từ chối', tone: 'neutral' },
  WITHDRAWN: { label: 'Đã rút', tone: 'neutral' },
}

export const LOAN_STATUS_FILTERS: AssetLoanStatus[] = ['PENDING', 'ON_LOAN', 'RETURNED', 'REJECTED', 'WITHDRAWN']

export const LOAN_KIND_FILTERS: Array<{ value: LoanKind; label: string }> = [
  { value: 'PROGRAM', label: 'Cho chương trình' },
  { value: 'PERSONAL', label: 'Việc riêng' },
]

export const REJECT_NOT_ENOUGH = 'Không đủ số lượng trong khoảng ngày này.'

/** Trạng thái hiện cho người dùng: quá hạn hiện thẳng là Quá hạn; đã duyệt chưa tới ngày nhận hiện là Chờ nhận. */
export function loanBadge(loan: Pick<AssetLoan, 'status' | 'overdue'> & Partial<Pick<AssetLoan, 'awaitingPickup'>>): { label: string; tone: Tone } {
  if (loan.overdue) return { label: 'Quá hạn', tone: 'danger' }
  if (loan.awaitingPickup) return { label: 'Đã duyệt, chờ nhận', tone: 'info' }
  return LOAN_STATUS_DISPLAY[loan.status]
}

export const approveLabel = (loan: Pick<AssetLoan, 'borrowOn'>, today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' })) => (loan.borrowOn > today ? 'Duyệt, giữ món' : 'Duyệt và giao')

export function loanProgramText(program: LoanProgram | null): string {
  if (!program) return 'Việc riêng'
  return `${program.type === 'EVENT' ? 'Sự kiện' : 'Buổi sinh hoạt'}: ${program.name}`
}

export function blockerText(blocker: LoanBlocker): string {
  const range = `${formatDate(blocker.borrowOn)} đến ${formatDate(blocker.dueOn)}`
  const status = blocker.status === 'PENDING' ? 'chờ duyệt, ưu tiên hơn' : 'đã duyệt'
  return `${blocker.borrower.fullName} - ${blocker.quantity} chiếc, ${range}, ${status}${blocker.program ? ` (${blocker.program.name})` : ''}`
}

/** Tóm tắt lúc trả, ví dụ "Tốt 1, Hỏng 1". */
export function returnedText(returned: AssetLoan['returned']): string {
  if (!returned) return ''
  return [`Tốt ${returned.good}`, ...(returned.damaged > 0 ? [`Hỏng ${returned.damaged}`] : []), ...(returned.lost > 0 ? [`Mất ${returned.lost}`] : [])].join(', ')
}

export const INCIDENT_KIND_DISPLAY: Record<IncidentKind, { label: string; tone: Tone }> = {
  DAMAGED: { label: 'Hỏng', tone: 'warning' },
  LOST: { label: 'Mất', tone: 'danger' },
}

export const RESOLUTION_OPTIONS: Array<{ value: IncidentResolution; label: string }> = [
  { value: 'REPAIR', label: 'Sửa chữa' },
  { value: 'COMPENSATE', label: 'Người mượn đền bù' },
  { value: 'DISPOSE', label: 'Thanh lý' },
  { value: 'RECORD', label: 'Ghi nhận' },
]

export const resolutionLabel = (value: IncidentResolution) => RESOLUTION_OPTIONS.find((option) => option.value === value)?.label ?? value
