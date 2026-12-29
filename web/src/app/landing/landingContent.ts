import {
  CalendarCheck2,
  KanbanSquare,
  Newspaper,
  QrCode,
  UsersRound,
  Wallet,
  type LucideIcon,
} from 'lucide-react'
import beachCleanup from './activityImages/beachCleanup.webp'
import beachCleanupSmall from './activityImages/beachCleanupSmall.webp'
import campfire from './activityImages/campfire.webp'
import campfireSmall from './activityImages/campfireSmall.webp'
import footballHuddle from './activityImages/footballHuddle.webp'
import footballHuddleSmall from './activityImages/footballHuddleSmall.webp'
import musicNight from './activityImages/musicNight.webp'
import musicNightSmall from './activityImages/musicNightSmall.webp'
import robotDay from './activityImages/robotDay.webp'
import robotDaySmall from './activityImages/robotDaySmall.webp'
import sunsetPhoto from './activityImages/sunsetPhoto.webp'
import sunsetPhotoSmall from './activityImages/sunsetPhotoSmall.webp'

export interface LandingItem {
  icon: LucideIcon
  label: string
  title: string
  text: string
}

export interface LandingActivity {
  club: string
  title: string
  text: string
  image: { large: string; small: string; alt: string }
  wide: boolean
}

export const landingSections = [
  { id: 'intro', label: 'Giới thiệu' },
  { id: 'features', label: 'Tính năng' },
  { id: 'activities', label: 'Hoạt động' },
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

export const activities: readonly LandingActivity[] = [
  {
    club: 'CLB Âm nhạc',
    title: 'Đêm nhạc chào tân sinh viên',
    text: 'Thành viên tự lên tiết mục, tập cùng ban nhạc rồi biểu diễn trước cả trường.',
    image: { large: musicNight, small: musicNightSmall, alt: 'Khán giả giơ tay trước sân khấu ngập ánh đèn tím và cam' },
    wide: true,
  },
  {
    club: 'Đội Tình nguyện',
    title: 'Dọn rác ven biển',
    text: 'Cả đội chia nhau gom rác dọc bãi cát, sau đó phân loại để đưa đi tái chế.',
    image: { large: beachCleanup, small: beachCleanupSmall, alt: 'Nhóm tình nguyện viên áo xanh nhặt rác trên bãi biển' },
    wide: false,
  },
  {
    club: 'CLB Nhiếp ảnh',
    title: 'Săn ảnh hoàng hôn',
    text: 'Mỗi chuyến đi là một dịp tập bắt sáng và góp ảnh cho triển lãm của CLB.',
    image: { large: sunsetPhoto, small: sunsetPhotoSmall, alt: 'Bóng một người đang chụp ảnh trước bầu trời hoàng hôn' },
    wide: false,
  },
  {
    club: 'Đội Bóng đá',
    title: 'Trận giao hữu cuối tuần',
    text: 'Các đội ra sân để rèn sức, đồng thời làm quen thêm bạn mới.',
    image: { large: footballHuddle, small: footballHuddleSmall, alt: 'Cả đội bóng khoác vai nhau thành vòng tròn trên sân cỏ' },
    wide: false,
  },
  {
    club: 'CLB Dã ngoại',
    title: 'Đêm lửa trại bên biển',
    text: 'Mọi người quây quần kể chuyện, rồi cùng lên kế hoạch cho chuyến đi sau.',
    image: { large: campfire, small: campfireSmall, alt: 'Bóng một nhóm bạn đứng quanh lửa trại bên bờ biển lúc chạng vạng' },
    wide: true,
  },
  {
    club: 'CLB Robotics',
    title: 'Ngày hội robot',
    text: 'Các nhóm mang robot tự lắp ra sân thi đấu và chỉnh lỗi ngay tại chỗ.',
    image: { large: robotDay, small: robotDaySmall, alt: 'Robot tự lắp đặt trên sàn thi đấu, phía sau là vài người đứng xem' },
    wide: false,
  },
]
