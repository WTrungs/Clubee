import {
  CalendarCheck2,
  KanbanSquare,
  Newspaper,
  QrCode,
  UsersRound,
  Wallet,
  type LucideIcon,
} from 'lucide-react'

export interface LandingItem {
  icon: LucideIcon
  label: string
  title: string
  text: string
}

export const landingSections = [
  { id: 'intro', label: 'Giới thiệu' },
  { id: 'features', label: 'Tính năng' },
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
