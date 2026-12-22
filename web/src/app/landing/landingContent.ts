import {
  CalendarCheck2,
  Globe,
  KanbanSquare,
  Newspaper,
  QrCode,
  UserCog,
  UserRound,
  UsersRound,
  Wallet,
  type LucideIcon,
} from 'lucide-react'

export interface LandingItem {
  icon: LucideIcon
  title: string
  text: string
}

export const landingSections = [
  { id: 'intro', label: 'Giới thiệu' },
  { id: 'features', label: 'Tính năng' },
  { id: 'steps', label: 'Cách bắt đầu' },
  { id: 'audiences', label: 'Dành cho ai' },
] as const

export const features: readonly LandingItem[] = [
  { icon: UsersRound, title: 'Thành viên và cơ cấu', text: 'Chia ban, gán chức vụ, gửi lời mời và duyệt yêu cầu gia nhập.' },
  { icon: CalendarCheck2, title: 'Sự kiện', text: 'Đề xuất, duyệt, lập ban tổ chức và mở đăng ký, kể cả cho khách ngoài CLB.' },
  { icon: QrCode, title: 'Điểm danh QR', text: 'Mở mã QR cho từng buổi, thành viên quét bằng điện thoại, xin phép vắng ngay trên app.' },
  { icon: KanbanSquare, title: 'Công việc', text: 'Giao việc có người phụ trách và hạn chót, theo dõi tới lúc nghiệm thu.' },
  { icon: Wallet, title: 'Quỹ minh bạch', text: 'Ghi thu chi, duyệt khoản chi, tạm ứng và đợt đóng quỹ; thành viên xem được sổ quỹ chung.' },
  { icon: Newspaper, title: 'Tin tức và trang công khai', text: 'Đăng tin, giới thiệu CLB và đợt tuyển thành viên cho người ngoài xem.' },
]

export const moreModules: readonly string[] = [
  'Tài liệu',
  'Tài sản',
  'Tuyển thành viên',
  'Nhiệm kỳ và bàn giao',
  'Điểm đóng góp',
  'Báo cáo',
  'Lịch hoạt động',
  'Thông báo',
]

export const steps: readonly Omit<LandingItem, 'icon'>[] = [
  { title: 'Tạo tài khoản', text: 'Đăng ký bằng email, bấm liên kết xác thực gửi về hộp thư là dùng được.' },
  { title: 'Lập hoặc gia nhập CLB', text: 'Tự tạo CLB và làm chủ nhiệm, nhận lời mời, hoặc nộp đơn vào đợt tuyển đang mở.' },
  { title: 'Vận hành hằng ngày', text: 'Giao việc, mở buổi sinh hoạt, điểm danh và ghi sổ quỹ ở cùng một nơi.' },
]

export const audiences: readonly LandingItem[] = [
  { icon: UserCog, title: 'Ban chủ nhiệm, trưởng ban', text: 'Sắp xếp cơ cấu, duyệt thành viên và sự kiện, quản lý quỹ, xem báo cáo hoạt động.' },
  { icon: UserRound, title: 'Thành viên', text: 'Xem việc của mình, lịch hoạt động, quét QR điểm danh và theo dõi điểm đóng góp.' },
  { icon: Globe, title: 'Khách', text: 'Xem trang công khai của CLB, đăng ký sự kiện mở chỉ với họ tên và email hoặc số điện thoại, nhận mã QR tham dự.' },
]
