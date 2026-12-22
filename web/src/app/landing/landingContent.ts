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
  label?: string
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
  {
    icon: UsersRound,
    label: 'Thành viên',
    title: 'Biết ai đang ở ban nào, giữ chức gì',
    text: 'Bạn chia ban, gán chức vụ và duyệt yêu cầu gia nhập. Mỗi chức vụ đều có thời hạn, nên khi nhiệm kỳ đóng lại thì quyền cũng hết theo.',
  },
  {
    icon: CalendarCheck2,
    label: 'Sự kiện',
    title: 'Đưa sự kiện từ đề xuất tới ngày diễn ra',
    text: 'Thành viên gửi đề xuất, ban chủ nhiệm duyệt, sau đó ban tổ chức chia tiểu ban và mở đăng ký. Khi có người hủy, người đầu danh sách chờ được nhận chỗ.',
  },
  {
    icon: QrCode,
    label: 'Điểm danh',
    title: 'Điểm danh cả buổi bằng mã QR',
    text: 'Người phụ trách mở mã, còn thành viên quét bằng camera điện thoại. Mã thay đổi liên tục trong buổi, vì vậy ảnh chụp gửi cho người vắng sẽ sớm hết tác dụng.',
  },
  {
    icon: KanbanSquare,
    label: 'Công việc',
    title: 'Việc nào cũng có người nhận và hạn chót',
    text: 'Người phụ trách được nhắc khi việc sắp tới hạn. Sau khi nộp kết quả, việc chỉ được tính là xong khi người giao đã nghiệm thu.',
  },
  {
    icon: Wallet,
    label: 'Quỹ',
    title: 'Thu chi rõ ràng với mọi thành viên',
    text: 'Người đề xuất không được tự duyệt khoản chi của mình. Sau khi thủ quỹ ghi sổ, cả CLB đều xem được giao dịch và số dư của quỹ chung.',
  },
  {
    icon: Newspaper,
    label: 'Tin tức',
    title: 'Giới thiệu CLB với người ngoài',
    text: 'CLB có trang công khai riêng để đăng tin, sự kiện mở cho khách và đợt tuyển thành viên. Nhờ vậy, người quan tâm hiểu CLB trước khi xin vào.',
  },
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

export const steps: readonly Pick<LandingItem, 'title' | 'text'>[] = [
  {
    title: 'Tạo tài khoản',
    text: 'Bạn điền thông tin và đăng ký bằng email. Sau đó, bạn bấm liên kết xác thực trong hộp thư là dùng được tài khoản.',
  },
  {
    title: 'Lập hoặc gia nhập CLB',
    text: 'Nếu lập CLB mới, bạn thành chủ nhiệm và có sẵn các chức vụ mẫu để chỉnh. Nếu CLB đã có trên Clubee, bạn gửi yêu cầu gia nhập, nhận lời mời hoặc nộp đơn tuyển.',
  },
  {
    title: 'Vận hành hằng ngày',
    text: 'Khi đã có thành viên, CLB mở buổi sinh hoạt, giao việc và ghi sổ quỹ ngay trên Clubee. Đến kỳ báo cáo, số liệu được tổng hợp từ chính những việc đó.',
  },
]

export const audiences: readonly LandingItem[] = [
  {
    icon: UserCog,
    title: 'Ban chủ nhiệm, trưởng ban',
    text: 'Ban chủ nhiệm duyệt thành viên, sự kiện và khoản chi, còn trưởng ban giao việc và theo dõi ban mình. Khi cần báo cáo, số liệu đã có sẵn để xuất ra Excel hoặc PDF.',
  },
  {
    icon: UserRound,
    title: 'Thành viên',
    text: 'Việc được giao và lịch hoạt động từ mọi CLB bạn tham gia nằm chung một chỗ. Đến buổi sinh hoạt, bạn quét mã QR để điểm danh, sau đó xem được điểm đóng góp của mình.',
  },
  {
    icon: Globe,
    title: 'Khách',
    text: 'Bạn xem được trang công khai của các CLB mà không cần tài khoản. Nếu muốn dự sự kiện mở cho khách, bạn chỉ cần để lại họ tên cùng email hoặc số điện thoại.',
  },
]
