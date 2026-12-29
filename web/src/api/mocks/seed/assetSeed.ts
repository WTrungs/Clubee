import type { AssetCategory, AssetHistoryKind, AssetLoanStatus, AssetQuantities, IncidentKind, IncidentResolution, LoanProgramType } from '@/features/asset/model/assetTypes'
import { vnDate, vnDayAt } from '../mockTime'

export interface DbAssetHistory {
  at: string
  by: string
  byName: string
  kind: AssetHistoryKind
  summary: string
  note: string | null
}

export interface DbAsset {
  id: string
  clubId: string
  name: string
  category: AssetCategory
  quantities: AssetQuantities
  unitValue: number | null
  location: string
  custodianId: string | null
  note: string
  createdBy: string
  createdAt: string
  updatedAt: string
  history: DbAssetHistory[]
  version: number
}

export interface DbAssetLoan {
  id: string
  clubId: string
  assetId: string
  assetName: string
  borrowerId: string
  borrowerName: string
  borrowerDepartment: string | null
  programType: LoanProgramType | null
  programId: string | null
  programName: string | null
  quantity: number
  purpose: string
  /** Ngày mượn, hạn trả dạng yyyy-mm-dd; quá hạn khi hôm nay đã qua `dueOn` mà chưa trả. */
  borrowOn: string
  dueOn: string
  status: AssetLoanStatus
  requestedAt: string
  decidedBy: string | null
  decidedAt: string | null
  rejectReason: string | null
  returnedAt: string | null
  returnedBy: string | null
  returned: { good: number; damaged: number; lost: number } | null
  returnNote: string | null
  withdrawnAt: string | null
  overdueNotifiedAt: string | null
  version: number
}

const anh = { by: 'u-anh', byName: 'Nguyễn Minh Anh' }

function asset(spec: Omit<DbAsset, 'clubId' | 'createdBy' | 'createdAt' | 'updatedAt' | 'history' | 'version'> & { createdDaysAgo: number }): DbAsset {
  const { createdDaysAgo, ...rest } = spec
  const at = vnDayAt(-createdDaysAgo, 9)
  return {
    ...rest,
    clubId: 'c-guitar',
    createdBy: 'u-anh',
    createdAt: at,
    updatedAt: at,
    history: [{ at, ...anh, kind: 'CREATED', summary: 'Nhập tài sản', note: null }],
    version: 1,
  }
}

/** Tài sản mẫu của CLB Guitar, dữ liệu tổng hợp. */
export function createAssetSeed(): DbAsset[] {
  return [
    asset({ id: 'ast-guitar', name: 'Đàn guitar classic', category: 'INSTRUMENT', quantities: { good: 5, damaged: 1, lost: 0, disposed: 0 }, unitValue: 2_500_000, location: 'Tủ nhạc cụ, phòng B4.12', custodianId: 'u-kiet', note: 'Dùng cho lớp guitar cơ bản và tập dượt.', createdDaysAgo: 300 }),
    asset({ id: 'ast-speaker', name: 'Loa kéo di động', category: 'AUDIO_LIGHTING', quantities: { good: 2, damaged: 0, lost: 0, disposed: 0 }, unitValue: 6_000_000, location: 'Kho hậu cần, phòng B4.10', custodianId: null, note: '', createdDaysAgo: 250 }),
    asset({ id: 'ast-mic', name: 'Micro không dây', category: 'AUDIO_LIGHTING', quantities: { good: 3, damaged: 0, lost: 1, disposed: 0 }, unitValue: 1_200_000, location: 'Tủ nhạc cụ, phòng B4.12', custodianId: null, note: 'Mỗi bộ gồm micro và đầu thu.', createdDaysAgo: 240 }),
    asset({ id: 'ast-cajon', name: 'Trống cajon', category: 'INSTRUMENT', quantities: { good: 2, damaged: 0, lost: 0, disposed: 0 }, unitValue: 900_000, location: 'Tủ nhạc cụ, phòng B4.12', custodianId: null, note: '', createdDaysAgo: 180 }),
    asset({ id: 'ast-stand', name: 'Giá để bản nhạc', category: 'FURNITURE', quantities: { good: 8, damaged: 0, lost: 0, disposed: 2 }, unitValue: 150_000, location: 'Kho hậu cần, phòng B4.10', custodianId: null, note: '', createdDaysAgo: 320 }),
    asset({ id: 'ast-shirt', name: 'Áo đồng phục CLB', category: 'COSTUME', quantities: { good: 25, damaged: 0, lost: 0, disposed: 0 }, unitValue: 120_000, location: 'Thùng đồ, kho hậu cần', custodianId: 'u-mai', note: 'Cỡ S đến XL.', createdDaysAgo: 120 }),
  ]
}

type LoanSpec = Pick<DbAssetLoan, 'id' | 'assetId' | 'assetName' | 'borrowerId' | 'borrowerName' | 'borrowerDepartment' | 'quantity' | 'purpose' | 'status'> & {
  fromDaysAgo: number
  dueInDays: number
  requestedDaysAgo?: number
  program?: { type: LoanProgramType; id: string; name: string }
}

function loan(spec: LoanSpec): DbAssetLoan {
  const decided = spec.status !== 'PENDING'
  return {
    id: spec.id,
    clubId: 'c-guitar',
    assetId: spec.assetId,
    assetName: spec.assetName,
    borrowerId: spec.borrowerId,
    borrowerName: spec.borrowerName,
    borrowerDepartment: spec.borrowerDepartment,
    programType: spec.program?.type ?? null,
    programId: spec.program?.id ?? null,
    programName: spec.program?.name ?? null,
    quantity: spec.quantity,
    purpose: spec.purpose,
    borrowOn: vnDate(-spec.fromDaysAgo),
    dueOn: vnDate(spec.dueInDays),
    status: spec.status,
    requestedAt: vnDayAt(spec.requestedDaysAgo === undefined ? -spec.fromDaysAgo - 1 : -spec.requestedDaysAgo, 19),
    decidedBy: decided ? 'u-anh' : null,
    decidedAt: decided ? vnDayAt(-spec.fromDaysAgo, 8) : null,
    rejectReason: null,
    returnedAt: spec.status === 'RETURNED' ? vnDayAt(spec.dueInDays - 1, 18) : null,
    returnedBy: spec.status === 'RETURNED' ? 'u-anh' : null,
    returned: spec.status === 'RETURNED' ? { good: spec.quantity, damaged: 0, lost: 0 } : null,
    returnNote: null,
    withdrawnAt: null,
    // Lượt quá hạn mẫu coi như đã nhắc, để việc nhắc chạy ngầm không thêm thông báo vào dữ liệu mẫu.
    overdueNotifiedAt: spec.status === 'ON_LOAN' && spec.dueInDays < 0 ? vnDayAt(spec.dueInDays + 1, 7) : null,
    version: 1,
  }
}

const winter = { type: 'EVENT' as const, id: 'e-winter', name: 'Đêm nhạc Mùa đông' }

/** Lượt mượn mẫu: đang mượn, quá hạn, đã trả, và ba yêu cầu chờ duyệt; hai lượt xin loa giành nhau cùng khoảng ngày. */
export function createAssetLoanSeed(): DbAssetLoan[] {
  return [
    loan({ id: 'loan-huy-guitar', assetId: 'ast-guitar', assetName: 'Đàn guitar classic', borrowerId: 'u-huy', borrowerName: 'Phạm Gia Huy', borrowerDepartment: 'Chuyên môn', program: winter, quantity: 2, purpose: 'Tập bài song tấu cho Đêm nhạc Mùa đông.', status: 'ON_LOAN', fromDaysAgo: 3, dueInDays: 5 }),
    loan({ id: 'loan-nam-mic', assetId: 'ast-mic', assetName: 'Micro không dây', borrowerId: 'u-nam', borrowerName: 'Đỗ Nhật Nam', borrowerDepartment: 'Chuyên môn', quantity: 1, purpose: 'Thu âm bản phối cho nhóm bè.', status: 'ON_LOAN', fromDaysAgo: 12, dueInDays: -2 }),
    loan({ id: 'loan-ha-cajon', assetId: 'ast-cajon', assetName: 'Trống cajon', borrowerId: 'u-ha', borrowerName: 'Lê Thu Hà', borrowerDepartment: 'Truyền thông', quantity: 1, purpose: 'Tập nhịp cho tiết mục mở màn.', status: 'PENDING', fromDaysAgo: -1, dueInDays: 4 }),
    loan({ id: 'loan-linh-speaker', assetId: 'ast-speaker', assetName: 'Loa kéo di động', borrowerId: 'u-linh', borrowerName: 'Đặng Khánh Linh', borrowerDepartment: 'Truyền thông', quantity: 1, purpose: 'Buổi giao lưu với CLB Tiếng Anh.', status: 'RETURNED', fromDaysAgo: 25, dueInDays: -20 }),
    loan({ id: 'loan-vy-speaker', assetId: 'ast-speaker', assetName: 'Loa kéo di động', borrowerId: 'u-vy', borrowerName: 'Hoàng Thảo Vy', borrowerDepartment: 'Truyền thông', quantity: 1, purpose: 'Phát nhạc cho buổi chụp ảnh kỷ yếu của lớp.', status: 'PENDING', fromDaysAgo: -11, dueInDays: 13, requestedDaysAgo: 3 }),
    loan({ id: 'loan-kiet-speaker', assetId: 'ast-speaker', assetName: 'Loa kéo di động', borrowerId: 'u-kiet', borrowerName: 'Lý Tuấn Kiệt', borrowerDepartment: 'Chuyên môn', program: winter, quantity: 2, purpose: 'Âm thanh sân khấu cho Đêm nhạc Mùa đông.', status: 'PENDING', fromDaysAgo: -12, dueInDays: 12, requestedDaysAgo: 1 }),
  ]
}

/** Lịch sử cho mượn tương ứng các lượt mẫu đã giao. */
export function seedLoanHistory(assets: DbAsset[], loans: DbAssetLoan[]): void {
  for (const item of loans) {
    const target = assets.find((candidate) => candidate.id === item.assetId)
    if (!target || !item.decidedAt) continue
    if (item.status === 'ON_LOAN' || item.status === 'RETURNED') target.history.push({ at: item.decidedAt, ...anh, kind: 'LOAN_OUT', summary: `Cho ${item.borrowerName} mượn ${item.quantity} chiếc`, note: null })
    if (item.status === 'RETURNED' && item.returnedAt) target.history.push({ at: item.returnedAt, ...anh, kind: 'RETURN', summary: `${item.borrowerName} trả ${item.quantity} chiếc, tình trạng tốt`, note: null })
  }
}

export interface DbAssetIncident {
  id: string
  clubId: string
  assetId: string
  assetName: string
  loanId: string | null
  borrowerId: string | null
  borrowerName: string | null
  kind: IncidentKind
  quantity: number
  description: string
  photoUrls: string[]
  resolution: IncidentResolution
  resolutionNote: string | null
  reportedBy: string
  reportedByName: string
  reportedAt: string
}

/** Ảnh sự cố đã tải lên, chờ gắn vào một sự cố; mỗi ảnh dùng một lần. */
export interface DbIncidentPhoto {
  id: string
  clubId: string
  uploadedBy: string
  name: string
  dataUrl: string
  used: boolean
}

/** Sự cố mẫu: chiếc đàn hỏng và micro mất trong dữ liệu mẫu. */
export function createAssetIncidentSeed(): DbAssetIncident[] {
  return [
    { id: 'inc-guitar-crack', clubId: 'c-guitar', assetId: 'ast-guitar', assetName: 'Đàn guitar classic', loanId: null, borrowerId: null, borrowerName: null, kind: 'DAMAGED', quantity: 1, description: 'Nứt mặt đàn do rơi khi chuyển phòng.', photoUrls: [], resolution: 'REPAIR', resolutionNote: 'Gửi tiệm sửa sau đợt thi.', ...anhReporter(60) },
    { id: 'inc-mic-lost', clubId: 'c-guitar', assetId: 'ast-mic', assetName: 'Micro không dây', loanId: null, borrowerId: null, borrowerName: null, kind: 'LOST', quantity: 1, description: 'Thất lạc sau buổi diễn ngoài trời.', photoUrls: [], resolution: 'RECORD', resolutionNote: null, ...anhReporter(90) },
  ]
}

function anhReporter(daysAgo: number) {
  return { reportedBy: anh.by, reportedByName: anh.byName, reportedAt: vnDayAt(-daysAgo, 18) }
}
