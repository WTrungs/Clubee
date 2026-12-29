export type PermissionModule = 'CLB' | 'MEM' | 'ORG' | 'TERM' | 'REC' | 'ATT' | 'EVT' | 'TASK' | 'FIN' | 'AST' | 'DOC' | 'NOT' | 'KPI' | 'RPT'
export type PermissionAction = 'VIEW' | 'CREATE' | 'EDIT' | 'DELETE' | 'APPROVE'
export type RoleScopeType = 'CLUB' | 'DEPARTMENT' | 'EVENT' | 'SUBCOMMITTEE' | 'RECRUITMENT'

export interface PermissionDefinition {
  code: string
  module: PermissionModule
  action: PermissionAction
  label: string
  dependsOn: string[]
  scopes: RoleScopeType[]
}

export const PERMISSION_MODULE_LABELS: Record<PermissionModule, string> = {
  CLB: 'CLB và tin tức',
  MEM: 'Thành viên',
  ORG: 'Cơ cấu và phân quyền',
  TERM: 'Nhiệm kỳ và bàn giao',
  REC: 'Tuyển thành viên',
  ATT: 'Sinh hoạt và điểm danh',
  EVT: 'Sự kiện và ban tổ chức',
  TASK: 'Công việc',
  FIN: 'Tài chính',
  AST: 'Tài sản',
  DOC: 'Tài liệu',
  NOT: 'Thông báo',
  KPI: 'Điểm đóng góp',
  RPT: 'Báo cáo, nhật ký',
}

export const PERMISSION_ACTION_LABELS: Record<PermissionAction, string> = {
  VIEW: 'Xem',
  CREATE: 'Tạo',
  EDIT: 'Sửa',
  DELETE: 'Xóa, đóng',
  APPROVE: 'Duyệt',
}

const C: RoleScopeType[] = ['CLUB']
const CD: RoleScopeType[] = ['CLUB', 'DEPARTMENT']
const CE: RoleScopeType[] = ['CLUB', 'EVENT']
const CDE: RoleScopeType[] = ['CLUB', 'DEPARTMENT', 'EVENT']
const CES: RoleScopeType[] = ['CLUB', 'EVENT', 'SUBCOMMITTEE']
const ALL: RoleScopeType[] = ['CLUB', 'DEPARTMENT', 'EVENT', 'SUBCOMMITTEE']

const p = (code: string, action: PermissionAction, label: string, scopes: RoleScopeType[], dependsOn: string[] = []): PermissionDefinition => ({
  code,
  module: code.split('-')[0] as PermissionModule,
  action,
  label,
  dependsOn,
  scopes,
})

export const PERMISSIONS: PermissionDefinition[] = [
  p('CLB-01', 'EDIT', 'Sửa hồ sơ, logo, ảnh bìa CLB', C),
  p('CLB-02', 'EDIT', 'Sửa tham số CLB', C),
  p('CLB-03', 'EDIT', 'Đổi trạng thái CLB', C),
  p('CLB-04', 'VIEW', 'Xem tin nháp, tin đã ẩn', C),
  p('CLB-05', 'CREATE', 'Viết tin tức', C, ['CLB-04']),
  p('CLB-06', 'EDIT', 'Sửa tin tức', C, ['CLB-04']),
  p('CLB-07', 'APPROVE', 'Xuất bản, ẩn tin tức', C, ['CLB-04']),

  p('MEM-01', 'VIEW', 'Xem MSSV', CDE),
  p('MEM-02', 'CREATE', 'Tạo, thu hồi lời mời gia nhập', C),
  p('MEM-03', 'APPROVE', 'Duyệt yêu cầu gia nhập', C),
  p('MEM-04', 'VIEW', 'Xem SĐT, email', CD),
  p('MEM-05', 'APPROVE', 'Duyệt xin tạm nghỉ', C),
  p('MEM-06', 'EDIT', 'Sửa thông tin thành viên', C, ['MEM-11']),
  p('MEM-07', 'EDIT', 'Đổi trạng thái thành viên', C),
  p('MEM-08', 'DELETE', 'Đưa thành viên ra khỏi CLB', C, ['MEM-07']),
  p('MEM-09', 'EDIT', 'Xử lý tồn đọng', C),
  p('MEM-10', 'EDIT', 'Chuyển ban chính', C),
  p('MEM-11', 'VIEW', 'Xem ghi chú nội bộ, lịch sử thành viên', C),
  p('MEM-12', 'VIEW', 'Xuất danh sách thành viên', C, ['MEM-04']),

  p('ORG-01', 'CREATE', 'Tạo, sửa ban chuyên môn', C),
  p('ORG-02', 'DELETE', 'Đóng ban chuyên môn', C),
  p('ORG-03', 'VIEW', 'Xem lịch sử thay đổi nhân sự', C),
  p('ORG-04', 'VIEW', 'Xem role, nhóm quyền', C),
  p('ORG-05', 'CREATE', 'Tạo role', C, ['ORG-04']),
  p('ORG-06', 'EDIT', 'Sửa role', C, ['ORG-04']),
  p('ORG-07', 'DELETE', 'Xóa role', C, ['ORG-04']),
  p('ORG-08', 'CREATE', 'Tạo nhóm quyền', C, ['ORG-04']),
  p('ORG-09', 'EDIT', 'Sửa nhóm quyền', C, ['ORG-04']),
  p('ORG-10', 'DELETE', 'Xóa nhóm quyền', C, ['ORG-04']),
  p('ORG-11', 'CREATE', 'Gán chức vụ', C),
  p('ORG-12', 'DELETE', 'Thu hồi chức vụ', C),

  p('TERM-01', 'CREATE', 'Khai báo nhiệm kỳ mới', C),
  p('TERM-02', 'EDIT', 'Gia hạn nhiệm kỳ', C),
  p('TERM-03', 'CREATE', 'Bắt đầu bàn giao, ghi kết quả bầu', C),
  p('TERM-04', 'APPROVE', 'Xác nhận mục bàn giao', C),
  p('TERM-05', 'APPROVE', 'Hoàn tất bàn giao', C, ['TERM-04']),
  p('TERM-06', 'APPROVE', 'Hoàn tất thay người không bàn giao', C, ['TERM-04']),

  p('REC-01', 'VIEW', 'Xem đợt tuyển, đơn ứng tuyển', ['CLUB', 'RECRUITMENT']),
  p('REC-02', 'CREATE', 'Tạo đợt tuyển', C, ['REC-01']),
  p('REC-03', 'EDIT', 'Sửa, đóng đợt tuyển', C, ['REC-01']),
  p('REC-04', 'APPROVE', 'Xét đơn theo vòng', C, ['REC-01']),
  p('REC-05', 'EDIT', 'Quản lý ca phỏng vấn', C, ['REC-01']),
  p('REC-06', 'EDIT', 'Phân công giám khảo', C, ['REC-01']),
  p('REC-07', 'APPROVE', 'Chốt kết quả tuyển', C, ['REC-04']),
  p('REC-08', 'APPROVE', 'Gọi người dự bị', C, ['REC-07']),

  p('ATT-01', 'CREATE', 'Tạo buổi sinh hoạt', CD),
  p('ATT-02', 'EDIT', 'Sửa, hủy buổi sinh hoạt', CD),
  p('ATT-03', 'APPROVE', 'Duyệt xin phép vắng', CD),
  p('ATT-04', 'CREATE', 'Mở điểm danh bằng QR', CD),
  p('ATT-05', 'EDIT', 'Điểm danh thủ công', CD),
  p('ATT-06', 'APPROVE', 'Chốt điểm danh', CD),
  p('ATT-07', 'EDIT', 'Sửa điểm danh sau khi chốt', CD, ['ATT-06']),
  p('ATT-08', 'VIEW', 'Xuất danh sách điểm danh', CDE),

  p('EVT-01', 'CREATE', 'Tạo sự kiện', C),
  p('EVT-02', 'EDIT', 'Sửa thông tin sự kiện', CE),
  p('EVT-03', 'DELETE', 'Hủy sự kiện', C),
  p('EVT-04', 'EDIT', 'Mở đăng ký, dời thời gian sự kiện', CE),
  p('EVT-05', 'APPROVE', 'Duyệt đề xuất sự kiện', C),
  p('EVT-06', 'CREATE', 'Lập tiểu ban', CE),
  p('EVT-07', 'CREATE', 'Mời nhân sự vào ban tổ chức', CES),
  p('EVT-08', 'CREATE', 'Thêm cộng tác viên', CE),
  p('EVT-09', 'APPROVE', 'Đóng sự kiện', CE),
  p('EVT-10', 'EDIT', 'Điểm danh sự kiện, khách mời', CE),
  p('EVT-11', 'APPROVE', 'Duyệt tự đăng ký vượt chỉ tiêu', CE),
  p('EVT-12', 'CREATE', 'Mời CLB đồng tổ chức', CE),
  p('EVT-13', 'APPROVE', 'Trả lời lời mời đồng tổ chức', C),

  p('TASK-01', 'CREATE', 'Giao việc', ALL),
  p('TASK-02', 'EDIT', 'Đổi người, hạn, việc tiền đề', ALL, ['TASK-01']),
  p('TASK-03', 'DELETE', 'Hủy việc', ALL, ['TASK-01']),
  p('TASK-04', 'DELETE', 'Ẩn bình luận của người khác', ALL),
  p('TASK-05', 'VIEW', 'Xem mọi việc trong phạm vi', ALL),
  p('TASK-06', 'VIEW', 'Xem khối lượng việc theo người', ALL, ['TASK-05']),
  p('TASK-07', 'VIEW', 'Xem timeline tiến độ', ALL, ['TASK-05']),

  p('FIN-01', 'CREATE', 'Đề xuất chi', CDE),
  p('FIN-02', 'CREATE', 'Ghi khoản thu', C),
  p('FIN-03', 'EDIT', 'Ghi sổ khoản chi', C, ['FIN-15']),
  p('FIN-04', 'APPROVE', 'Duyệt chi', C, ['FIN-15']),
  p('FIN-05', 'CREATE', 'Tạo giao dịch điều chỉnh', C),
  p('FIN-06', 'APPROVE', 'Duyệt điều chỉnh giảm quỹ', C),
  p('FIN-07', 'CREATE', 'Đề xuất tạm ứng', CDE),
  p('FIN-08', 'APPROVE', 'Duyệt tạm ứng', C),
  p('FIN-09', 'EDIT', 'Ghi đã ứng, quyết toán tạm ứng', C),
  p('FIN-10', 'CREATE', 'Mở đợt đóng quỹ', C, ['FIN-14']),
  p('FIN-11', 'EDIT', 'Xác nhận đã nộp quỹ', C, ['FIN-14']),
  p('FIN-12', 'APPROVE', 'Quyết toán quỹ sự kiện', C),
  p('FIN-13', 'VIEW', 'Xem báo cáo thu chi', C),
  p('FIN-14', 'VIEW', 'Xem các đợt đóng quỹ', C),
  p('FIN-15', 'VIEW', 'Xem khoản chi chưa ghi sổ', CE),

  p('AST-01', 'CREATE', 'Thêm, sửa tài sản', C),
  p('AST-02', 'APPROVE', 'Duyệt, giao lượt mượn', C, ['AST-05']),
  p('AST-03', 'EDIT', 'Nhận trả tài sản', C, ['AST-05']),
  p('AST-04', 'EDIT', 'Ghi, xử lý sự cố tài sản', C),
  p('AST-05', 'VIEW', 'Xem mọi lượt mượn', C),

  p('DOC-01', 'CREATE', 'Tải lên tài liệu', CDE),
  p('DOC-02', 'EDIT', 'Tải phiên bản mới', CDE),
  p('DOC-03', 'DELETE', 'Ẩn tài liệu', CDE),
  p('DOC-04', 'VIEW', 'Xem, khôi phục tài liệu đã ẩn', C),

  p('NOT-01', 'CREATE', 'Gửi thông báo', CDE),
  p('NOT-02', 'EDIT', 'Ghim thông báo, xem ai đã đọc', CDE, ['NOT-01']),

  p('KPI-01', 'EDIT', 'Cấu hình quy tắc điểm', C),
  p('KPI-02', 'EDIT', 'Điều chỉnh điểm thủ công', C, ['KPI-03']),
  p('KPI-03', 'VIEW', 'Xem, xuất điểm toàn CLB', C),
  p('KPI-04', 'EDIT', 'Bật, tắt bảng xếp hạng', C),

  p('RPT-01', 'VIEW', 'Xem, xuất báo cáo CLB', C),
  p('RPT-02', 'VIEW', 'Xem báo cáo ban', CD),
  p('RPT-03', 'VIEW', 'Xem báo cáo sự kiện', CE),
  p('RPT-04', 'VIEW', 'Xem nhật ký thao tác', C),
]

export const PERMISSION_CODES = PERMISSIONS.map((permission) => permission.code)

const byCode = new Map(PERMISSIONS.map((permission) => [permission.code, permission]))

export const permissionOf = (code: string): PermissionDefinition | undefined => byCode.get(code)

export function dependentsOf(code: string): string[] {
  const result = new Set<string>()
  const visit = (current: string) => {
    for (const permission of PERMISSIONS) {
      if (permission.dependsOn.includes(current) && !result.has(permission.code)) {
        result.add(permission.code)
        visit(permission.code)
      }
    }
  }
  visit(code)
  return [...result]
}

export function withDependencies(codes: readonly string[]): string[] {
  const result = new Set<string>()
  const visit = (code: string) => {
    if (result.has(code)) return
    result.add(code)
    for (const dependency of permissionOf(code)?.dependsOn ?? []) visit(dependency)
  }
  codes.forEach(visit)
  return PERMISSION_CODES.filter((code) => result.has(code))
}
