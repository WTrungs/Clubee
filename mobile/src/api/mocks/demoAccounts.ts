/** Tài khoản demo giống bản web, bổ sung thêm vai trò Ứng viên để thử FR-REC-08. */
export interface DemoAccount {
  email: string
  fullName: string
  roleLabel: string
  description: string
}

export const demoAccounts: DemoAccount[] = [
  {
    email: 'anh.nguyen@demo.test',
    fullName: 'Nguyễn Minh Anh',
    roleLabel: 'Chủ nhiệm',
    description: 'Chủ nhiệm CLB Guitar, thành viên Đội Tình nguyện.',
  },
  {
    email: 'mai.vo@demo.test',
    fullName: 'Võ Ngọc Mai',
    roleLabel: 'Thủ quỹ',
    description: 'Thủ quỹ CLB Guitar, có chức vụ thường trực (chặn tự rời).',
  },
  {
    email: 'bao.tran@demo.test',
    fullName: 'Trần Quốc Bảo',
    roleLabel: 'Trưởng BTC',
    description: 'Trưởng BTC sự kiện Đêm nhạc Mùa Thu, có lịch & điểm danh.',
  },
  {
    email: 'ha.le@demo.test',
    fullName: 'Lê Thu Hà',
    roleLabel: 'Thành viên',
    description: 'Thành viên 2 CLB (Guitar & Tiếng Anh), có đơn trúng tuyển chờ nhận.',
  },
]
