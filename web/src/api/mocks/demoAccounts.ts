/** Tài khoản demo chỉ hiện khi chạy mock, để thử giao diện theo từng vai trò. Không chứa mật khẩu. */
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
    description: 'Ban chủ nhiệm CLB Guitar: duyệt sự kiện, phân quyền theo role, cơ cấu và lịch sử nhân sự, nhiệm kỳ.',
  },
  {
    email: 'mai.vo@demo.test',
    fullName: 'Võ Ngọc Mai',
    roleLabel: 'Thủ quỹ',
    description: 'Ban chủ nhiệm CLB Guitar: ghi khoản thu, ghi sổ khoản chi đã duyệt.',
  },
  {
    email: 'linh.dang@demo.test',
    fullName: 'Đặng Khánh Linh',
    roleLabel: 'Trưởng ban',
    description: 'Ban Truyền thông CLB Guitar: giao việc trong ban, xem timeline, điểm danh và xuất danh sách DRL buổi của ban.',
  },
  {
    email: 'bao.tran@demo.test',
    fullName: 'Trần Quốc Bảo',
    roleLabel: 'Trưởng BTC',
    description: 'Phụ trách một sự kiện: lập tiểu ban, mời nhân sự, mở đăng ký.',
  },
  {
    email: 'ha.le@demo.test',
    fullName: 'Lê Thu Hà',
    roleLabel: 'Thành viên',
    description: 'Nhận và nộp việc, đề xuất sự kiện, đăng ký tham dự.',
  },
  {
    email: 'tu.chau@demo.test',
    fullName: 'Châu Minh Tú',
    roleLabel: 'Ngoài CLB',
    description: 'Chưa vào CLB Guitar (đang là Chủ nhiệm CLB Tiếng Anh): xem hoạt động đang mở, đăng ký tham dự sự kiện, theo dõi đơn tuyển và lịch phỏng vấn, nhận lời mời đồng tổ chức.',
  },
  {
    email: 'admin@demo.test',
    fullName: 'Quản trị hệ thống',
    roleLabel: 'Quản trị',
    description: 'Xem số liệu hệ thống, danh sách tài khoản và CLB, khóa và mở khóa tài khoản.',
  },
]
