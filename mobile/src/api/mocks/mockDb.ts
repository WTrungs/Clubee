import type { CurrentUser, MemberStatus, StaffEventSummary } from '@/features/account/model/accountTypes'
import type { Faculty, StudentInfo } from '@/features/account/model/schoolTypes'
import type { ClubPublicInfo, ClubStatus, MyClubMembership } from '@/features/club/model/clubTypes'
import type { InvitationPreview, LeaveRequest, ResignBlocker } from '@/features/member/model/memberTypes'
import type { NotificationCategory, NotificationChannelPreference, NotificationDetail } from '@/features/notification/model/notificationTypes'
import type { AttendanceStatus } from '@/features/qrScan/model/attendanceTypes'
import type { MyApplication } from '@/features/recruitment/model/recruitmentTypes'
import { nowIso, vnDayAt } from '@/shared/format/formatDate'

export const ALL_NOTIFICATION_CATEGORIES: NotificationCategory[] = [
  'ANNOUNCEMENT',
  'TASK',
  'EVENT',
  'SESSION',
  'FINANCE',
  'POSITION',
  'TERM',
  'MEMBERSHIP',
  'RECRUITMENT',
  'ASSET',
]

const classesOf = (code: string) => [2022, 2023, 2024, 2025].flatMap((year) => [1, 2].map((index) => `${code}${year}.${index}`))

export const FACULTIES: Faculty[] = [
  { id: 'f-se', name: 'Công nghệ phần mềm', classes: classesOf('KTPM') },
  { id: 'f-cs', name: 'Khoa học máy tính', classes: classesOf('KHMT') },
  { id: 'f-is', name: 'Hệ thống thông tin', classes: classesOf('HTTT') },
  { id: 'f-ce', name: 'Kỹ thuật máy tính', classes: classesOf('KTMT') },
]

const student = (studentId: string, facultyId: string, className: string): StudentInfo => ({
  studentId,
  facultyId,
  facultyName: FACULTIES.find((faculty) => faculty.id === facultyId)?.name ?? '',
  className,
})

export interface MockUser {
  id: string
  fullName: string
  email: string
  phone: string | null
  birthDate: string | null
  avatarUrl: string | null
  pendingEmail: string | null
  password: string | null
  status: 'ACTIVE' | 'LOCKED' | 'PENDING_VERIFICATION'
  accountType: 'USER' | 'ADMIN'
  studentInfo: StudentInfo | null
  lockReason: string | null
  version: number
}

export interface MockClub extends ClubPublicInfo {
  status: ClubStatus
  memberCount: number
}

type MockInvitation = Pick<InvitationPreview, 'token' | 'kind' | 'status' | 'invitedBy' | 'expiresAt'> & { clubId: string }

export interface MockMembership {
  id: string
  userId: string
  clubId: string
  status: MemberStatus
  exitKind?: MyClubMembership['exitKind']
  rejectionReason?: string
  departmentId: string | null
  departmentName: string | null
  positionTitles: string[]
  joinedOn: string | null
  studentId: string | null
  introduction: string | null
  leaveRequest: LeaveRequest | null
  leaveBlockers: string[]
  resignBlockers: ResignBlocker[]
  version: number
}

export interface MockNotification extends NotificationDetail {
  userId: string
}

export interface MockAttendanceActivity {
  type: 'SESSION' | 'EVENT'
  id: string
  clubId: string
  name: string
  day: string | null
  validCode: string
  lateCode: string
  expiredCode: string
}

export interface MockCheckInRecord {
  userId: string
  activityType: 'SESSION' | 'EVENT'
  activityId: string
  day: string | null
  status: AttendanceStatus
  recordedAt: string
}

export interface MockDb {
  currentUserId: string | null
  users: MockUser[]
  clubs: MockClub[]
  memberships: MockMembership[]
  staffEvents: Array<StaffEventSummary & { userId: string }>
  notifications: MockNotification[]
  notificationPreferences: Record<string, { categories: NotificationChannelPreference[]; updatedAt: string | null; version: number }>
  applications: Array<MyApplication & { userId: string }>
  invitations: MockInvitation[]
  attendanceActivities: MockAttendanceActivity[]
  checkIns: MockCheckInRecord[]
  deviceTokens: Array<{ userId: string; token: string; platform: 'ANDROID'; registeredAt: string }>
  passwordResetTokens: Record<string, { email: string; emailHint: string; status: 'VALID' | 'EXPIRED' | 'USED'; expiresAt: string }>
  nextId: number
}

export function createMockDb(): MockDb {
  const defaultPrefs = (): NotificationChannelPreference[] =>
    ALL_NOTIFICATION_CATEGORIES.map((category) => ({ category, email: true, push: true }))

  return {
    currentUserId: null,
    nextId: 100,
    users: [
      {
        id: 'u-anh',
        fullName: 'Nguyễn Minh Anh',
        email: 'anh.nguyen@demo.test',
        phone: '0900 000 101',
        birthDate: '2004-05-12',
        avatarUrl: null,
        pendingEmail: null,
        password: null,
        status: 'ACTIVE',
        accountType: 'USER',
        studentInfo: student('26001001', 'f-se', 'KTPM2023.1'),
        lockReason: null,
        version: 1,
      },
      {
        id: 'u-mai',
        fullName: 'Võ Ngọc Mai',
        email: 'mai.vo@demo.test',
        phone: '0900 000 105',
        birthDate: '2004-09-20',
        avatarUrl: null,
        pendingEmail: null,
        password: null,
        status: 'ACTIVE',
        accountType: 'USER',
        studentInfo: student('26001005', 'f-is', 'HTTT2023.2'),
        lockReason: null,
        version: 1,
      },
      {
        id: 'u-bao',
        fullName: 'Trần Quốc Bảo',
        email: 'bao.tran@demo.test',
        phone: '0900 000 102',
        birthDate: '2005-01-18',
        avatarUrl: null,
        pendingEmail: null,
        password: null,
        status: 'ACTIVE',
        accountType: 'USER',
        studentInfo: student('26001002', 'f-cs', 'KHMT2023.1'),
        lockReason: null,
        version: 1,
      },
      {
        id: 'u-ha',
        fullName: 'Lê Thu Hà',
        email: 'ha.le@demo.test',
        phone: '0900 000 103',
        birthDate: '2005-08-03',
        avatarUrl: null,
        pendingEmail: null,
        password: null,
        status: 'ACTIVE',
        accountType: 'USER',
        studentInfo: student('26001003', 'f-se', 'KTPM2024.1'),
        lockReason: null,
        version: 1,
      },
      {
        id: 'u-khanh',
        fullName: 'Vương Gia Khánh',
        email: 'khanh.vuong@demo.test',
        phone: null,
        birthDate: null,
        avatarUrl: null,
        pendingEmail: null,
        password: null,
        status: 'LOCKED',
        accountType: 'USER',
        studentInfo: student('26001006', 'f-ce', 'KTMT2023.1'),
        lockReason: 'Đăng tin quảng cáo trái phép nhiều lần.',
        version: 1,
      },
      {
        id: 'u-lan',
        fullName: 'Tô Ngọc Lan',
        email: 'lan.to@demo.test',
        phone: null,
        birthDate: null,
        avatarUrl: null,
        pendingEmail: null,
        password: null,
        status: 'PENDING_VERIFICATION',
        accountType: 'USER',
        studentInfo: student('26001007', 'f-cs', 'KHMT2024.2'),
        lockReason: null,
        version: 1,
      },
    ],
    clubs: [
      {
        id: 'c-guitar',
        name: 'CLB Guitar Sinh viên',
        shortName: 'GSC',
        field: 'Âm nhạc - Nghệ thuật',
        description: 'Nơi kết nối sinh viên yêu thích đệm hát, fingerstyle và tổ chức các đêm nhạc học đường.',
        logoUrl: null,
        status: 'ACTIVE',
        memberCount: 42,
        collectsStudentId: true,
        coverUrl: null,
        contactEmail: 'guitar.club@demo.test',
        contactPhone: null,
        contactUrl: null,
      },
      {
        id: 'c-english',
        name: 'CLB Tiếng Anh Giao tiếp',
        shortName: 'ESC',
        field: 'Học thuật - Ngoại ngữ',
        description: 'Rèn luyện phản xạ giao tiếp tiếng Anh, tranh biện và kết nối sinh viên quốc tế.',
        logoUrl: null,
        status: 'ACTIVE',
        memberCount: 36,
        collectsStudentId: false,
        coverUrl: null,
        contactEmail: 'english.club@demo.test',
        contactPhone: null,
        contactUrl: null,
      },
      {
        id: 'c-volunteer',
        name: 'Đội Sinh viên Tình nguyện',
        shortName: 'SVTN',
        field: 'Cộng đồng - Thiện nguyện',
        description: 'Tổ chức chiến dịch Mùa Hè Xanh, Xuân Tình Nguyện và hỗ trợ tân sinh viên.',
        logoUrl: null,
        status: 'ACTIVE',
        memberCount: 58,
        collectsStudentId: true,
        coverUrl: null,
        contactEmail: 'tinhnguyen@demo.test',
        contactPhone: null,
        contactUrl: null,
      },
      {
        id: 'c-photo',
        name: 'CLB Nhiếp ảnh & Media',
        shortName: 'PMC',
        field: 'Truyền thông - Sáng tạo',
        description: 'Chụp ảnh sự kiện, quay dựng video ngắn và chia sẻ kỹ năng hậu kỳ cho sinh viên.',
        logoUrl: null,
        status: 'ACTIVE',
        memberCount: 24,
        collectsStudentId: true,
        coverUrl: null,
        contactEmail: 'media.club@demo.test',
        contactPhone: null,
        contactUrl: null,
      },
    ],
    memberships: [
      {
        id: 'm-guitar-anh',
        userId: 'u-anh',
        clubId: 'c-guitar',
        status: 'ACTIVE',
        departmentId: 'd-music',
        departmentName: 'Chuyên môn',
        positionTitles: ['Chủ nhiệm'],
        joinedOn: '2025-09-10',
        studentId: '26001001',
        introduction: null,
        leaveRequest: null,
        leaveBlockers: ['Bạn đang giữ chức vụ thường trực: Chủ nhiệm.'],
        resignBlockers: [{ kind: 'POSITION', refId: 'pos-pres', clubId: 'c-guitar', title: 'Chức vụ Chủ nhiệm' }],
        version: 1,
      },
      {
        id: 'm-vol-anh',
        userId: 'u-anh',
        clubId: 'c-volunteer',
        status: 'ACTIVE',
        departmentId: 'd-vol-field',
        departmentName: 'Thực địa',
        positionTitles: [],
        joinedOn: '2026-02-15',
        studentId: '26001001',
        introduction: null,
        leaveRequest: null,
        leaveBlockers: [],
        resignBlockers: [],
        version: 1,
      },
      {
        id: 'm-guitar-mai',
        userId: 'u-mai',
        clubId: 'c-guitar',
        status: 'ACTIVE',
        departmentId: 'd-logistics',
        departmentName: 'Hậu cần',
        positionTitles: ['Thủ quỹ'],
        joinedOn: '2025-10-01',
        studentId: '26001005',
        introduction: null,
        leaveRequest: null,
        leaveBlockers: ['Bạn đang giữ chức vụ thường trực: Thủ quỹ.'],
        resignBlockers: [
          { kind: 'POSITION', refId: 'pos-treasurer', clubId: 'c-guitar', title: 'Chức vụ Thủ quỹ' },
          { kind: 'ADVANCE', refId: 'adv-1', clubId: 'c-guitar', title: 'Tạm ứng mua dây đàn chưa quyết toán (500.000 đ)' },
        ],
        version: 1,
      },
      {
        id: 'm-guitar-bao',
        userId: 'u-bao',
        clubId: 'c-guitar',
        status: 'ACTIVE',
        departmentId: 'd-music',
        departmentName: 'Chuyên môn',
        positionTitles: ['Trưởng BTC Đêm nhạc Mùa Thu'],
        joinedOn: '2025-09-20',
        studentId: '26001002',
        introduction: null,
        leaveRequest: null,
        leaveBlockers: [],
        resignBlockers: [
          { kind: 'POSITION', refId: 'pos-evt-lead', clubId: 'c-guitar', title: 'Trưởng BTC Đêm nhạc Mùa Thu' },
          { kind: 'TASK', refId: 't-101', clubId: 'c-guitar', title: 'Chốt danh sách tiết mục đêm nhạc' },
        ],
        version: 1,
      },
      {
        id: 'm-english-bao',
        userId: 'u-bao',
        clubId: 'c-english',
        status: 'PROBATION',
        departmentId: 'd-en-content',
        departmentName: 'Nội dung',
        positionTitles: [],
        joinedOn: '2026-10-28',
        studentId: null,
        introduction: null,
        leaveRequest: null,
        leaveBlockers: [],
        resignBlockers: [],
        version: 1,
      },
      {
        id: 'm-guitar-ha',
        userId: 'u-ha',
        clubId: 'c-guitar',
        status: 'ACTIVE',
        departmentId: 'd-media',
        departmentName: 'Truyền thông',
        positionTitles: [],
        joinedOn: '2025-11-05',
        studentId: '26001003',
        introduction: null,
        leaveRequest: null,
        leaveBlockers: [],
        resignBlockers: [
          { kind: 'TASK', refId: 't-201', clubId: 'c-guitar', title: 'Thiết kế poster Đêm nhạc Mùa Thu' },
          { kind: 'ASSET_LOAN', refId: 'loan-ha-mic', clubId: 'c-guitar', title: '1 Micro không dây Shure (chưa trả)' },
        ],
        version: 1,
      },
      {
        id: 'm-english-ha',
        userId: 'u-ha',
        clubId: 'c-english',
        status: 'ACTIVE',
        departmentId: 'd-en-content',
        departmentName: 'Nội dung',
        positionTitles: [],
        joinedOn: '2026-01-14',
        studentId: null,
        introduction: null,
        leaveRequest: null,
        leaveBlockers: [],
        resignBlockers: [],
        version: 1,
      },
    ],
    staffEvents: [
      {
        userId: 'u-ha',
        eventId: 'evt-vol-spring',
        eventName: 'Chiến dịch Xuân Tình Nguyện 2027',
        clubId: 'c-volunteer',
        clubName: 'Đội Sinh viên Tình nguyện',
        roleTitle: 'Cộng tác viên Tiểu ban Truyền thông',
      },
    ],
    notifications: [
      {
        id: 'n-1',
        userId: 'u-ha',
        kind: 'MANUAL',
        category: 'ANNOUNCEMENT',
        title: 'Lịch tổng duyệt Đêm nhạc Mùa Thu tối thứ 7',
        body: 'Mọi thành viên Ban Truyền thông và Ban Chuyên môn có mặt lúc 18:00 tại Hội trường A để chạy âm thanh và chụp ảnh truyền thông. Nhớ mang thẻ sinh viên để quét QR điểm danh.',
        sender: { id: 'u-anh', fullName: 'Nguyễn Minh Anh' },
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(0, 8, 30),
        readAt: null,
        target: { type: 'EVENT', clubId: 'c-guitar', id: 'evt-autumn' },
        pinned: true,
      },
      {
        id: 'n-2',
        userId: 'u-ha',
        kind: 'SYSTEM',
        category: 'RECRUITMENT',
        title: 'Chúc mừng bạn trúng tuyển CLB Nhiếp ảnh & Media!',
        body: 'Bạn đã trúng tuyển vào Ban Hậu cần trong Đợt tuyển thành viên Học kỳ I. Vui lòng xác nhận nhận kết quả trước hạn để kích hoạt tư cách thành viên.',
        sender: null,
        clubId: 'c-photo',
        clubName: 'CLB Nhiếp ảnh & Media',
        createdAt: vnDayAt(0, 7, 15),
        readAt: null,
        target: { type: 'APPLICATION', clubId: null, id: 'rec-photo-2026' },
        pinned: false,
      },
      {
        id: 'n-3',
        userId: 'u-ha',
        kind: 'SYSTEM',
        category: 'TASK',
        title: 'Việc sắp tới hạn: Thiết kế poster Đêm nhạc Mùa Thu',
        body: 'Công việc do Trần Quốc Bảo giao còn 1 ngày nữa tới hạn nộp. Hãy nộp sản phẩm và ghi chú tiến độ trước 22:00 ngày mai.',
        sender: { id: 'u-bao', fullName: 'Trần Quốc Bảo' },
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(-1, 18, 0),
        readAt: null,
        target: { type: 'TASK', clubId: 'c-guitar', id: 't-201' },
        pinned: false,
      },
      {
        id: 'n-4',
        userId: 'u-ha',
        kind: 'SYSTEM',
        category: 'SESSION',
        title: 'Buổi sinh hoạt Tuần 12 đã mở điểm danh QR',
        body: 'Mã QR điểm danh đang mở tại Phòng B204. Bấm nút Quét QR ở thanh dưới để ghi nhận Có mặt ngay.',
        sender: null,
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(-1, 14, 0),
        readAt: vnDayAt(-1, 14, 12),
        target: { type: 'SESSION', clubId: 'c-guitar', id: 'ses-1' },
        pinned: false,
      },
      {
        id: 'n-5',
        userId: 'u-ha',
        kind: 'SYSTEM',
        category: 'FINANCE',
        title: 'Nhắc đóng quỹ CLB Học kỳ I (100.000 đ)',
        body: 'Đợt đóng quỹ Học kỳ I còn 5 ngày tới hạn. Vui lòng nộp trực tiếp cho Thủ quỹ Võ Ngọc Mai và kiểm tra xác nhận trên ứng dụng.',
        sender: null,
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(-2, 9, 0),
        readAt: vnDayAt(-2, 10, 0),
        target: { type: 'DUES', clubId: 'c-guitar', id: 'dues-hk1' },
        pinned: false,
      },
      {
        id: 'n-6',
        userId: 'u-ha',
        kind: 'SYSTEM',
        category: 'MEMBERSHIP',
        title: 'Bạn được cộng 5 điểm đóng góp',
        body: 'Lý do: Hỗ trợ quay dựng video recap Workshop Acoustic rất tốt.',
        sender: { id: 'u-anh', fullName: 'Nguyễn Minh Anh' },
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(-3, 20, 15),
        readAt: vnDayAt(-3, 21, 0),
        target: { type: 'CONTRIBUTION', clubId: 'c-guitar', id: null },
        pinned: false,
      },
      {
        id: 'n-7',
        userId: 'u-ha',
        kind: 'SYSTEM',
        category: 'ASSET',
        title: 'Đã giao 1 Micro không dây Shure cho bạn',
        body: 'Hạn trả ngày 05/12/2026. Vui lòng bảo quản thiết bị và trả đúng hạn cho người quản lý tài sản.',
        sender: { id: 'u-anh', fullName: 'Nguyễn Minh Anh' },
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(-4, 15, 30),
        readAt: vnDayAt(-4, 16, 0),
        target: { type: 'ASSET_LOAN', clubId: 'c-guitar', id: 'loan-ha-mic' },
        pinned: false,
      },
      {
        id: 'n-10',
        userId: 'u-anh',
        kind: 'SYSTEM',
        category: 'MEMBERSHIP',
        title: 'Có 2 yêu cầu gia nhập mới chờ duyệt',
        body: 'Trương Minh Quân và Lâm Thu Phương vừa gửi yêu cầu gia nhập CLB Guitar Sinh viên. Mở bản web để xét duyệt.',
        sender: null,
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(0, 9, 0),
        readAt: null,
        target: { type: 'MEMBERS', clubId: 'c-guitar', id: 'requests' },
        pinned: false,
      },
      {
        id: 'n-11',
        userId: 'u-bao',
        kind: 'SYSTEM',
        category: 'EVENT',
        title: 'Đêm nhạc Mùa Thu đạt 85/100 lượt đăng ký',
        body: 'Tiến độ đăng ký đang tăng nhanh, kiểm tra lại danh sách tiểu ban và lịch điểm danh trước giờ diễn ra.',
        sender: null,
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(0, 10, 20),
        readAt: null,
        target: { type: 'EVENT', clubId: 'c-guitar', id: 'evt-autumn' },
        pinned: true,
      },
      {
        id: 'n-12',
        userId: 'u-mai',
        kind: 'SYSTEM',
        category: 'FINANCE',
        title: 'Khoản chi "Thuê loa kiểm âm" đã được duyệt, chờ ghi sổ',
        body: 'Nguyễn Minh Anh đã duyệt khoản chi 850.000 đ cho Đêm nhạc Mùa Thu.',
        sender: { id: 'u-anh', fullName: 'Nguyễn Minh Anh' },
        clubId: 'c-guitar',
        clubName: 'CLB Guitar Sinh viên',
        createdAt: vnDayAt(0, 11, 0),
        readAt: null,
        target: { type: 'FINANCE', clubId: 'c-guitar', id: 'tx-99' },
        pinned: false,
      },
    ],
    notificationPreferences: {
      'u-anh': { categories: defaultPrefs(), updatedAt: null, version: 0 },
      'u-mai': { categories: defaultPrefs(), updatedAt: null, version: 0 },
      'u-bao': { categories: defaultPrefs(), updatedAt: null, version: 0 },
      'u-ha': { categories: defaultPrefs(), updatedAt: vnDayAt(-5, 9), version: 1 },
    },
    applications: [
      {
        id: 'app-ha-photo',
        userId: 'u-ha',
        recruitment: {
          id: 'rec-photo-2026',
          name: 'Tuyển thành viên Học kỳ I 2026–2027',
          clubId: 'c-photo',
          clubName: 'CLB Nhiếp ảnh & Media',
          closesAt: vnDayAt(-10, 23, 59),
          status: 'RESULTS',
        },
        status: 'ADMITTED',
        choices: [
          { departmentId: 'd-photo-ops', departmentName: 'Hậu cần & Thiết bị' },
          { departmentId: 'd-photo-edit', departmentName: 'Hậu kỳ' },
        ],
        answers: [
          { questionId: 'q1', question: 'Bạn yêu thích mảng nào nhất ở CLB?', text: 'Mình thích chụp hậu trường sự kiện và chỉnh màu ảnh.' },
        ],
        studentId: '26001003',
        submittedAt: vnDayAt(-18, 20, 10),
        withdrawnAt: null,
        outcome: {
          departmentId: 'd-photo-ops',
          departmentName: 'Hậu cần & Thiết bị',
          reserveOrder: null,
          respondBy: vnDayAt(5, 23, 59),
        },
        allowedActions: ['RESPOND'],
        version: 2,
      },
      {
        id: 'app-ha-vol',
        userId: 'u-ha',
        recruitment: {
          id: 'rec-vol-2026',
          name: 'Tuyển Đội viên Đợt 2',
          clubId: 'c-volunteer',
          clubName: 'Đội Sinh viên Tình nguyện',
          closesAt: vnDayAt(-20, 23, 59),
          status: 'RESULTS',
        },
        status: 'RESERVE',
        choices: [{ departmentId: 'd-vol-media', departmentName: 'Truyền thông' }],
        answers: [],
        studentId: '26001003',
        submittedAt: vnDayAt(-25, 19, 0),
        withdrawnAt: null,
        outcome: {
          departmentId: 'd-vol-media',
          departmentName: 'Truyền thông',
          reserveOrder: 2,
          respondBy: null,
        },
        allowedActions: [],
        version: 1,
      },
    ],
    invitations: [
      {
        token: 'DEMO-INVITE-PHOTO',
        kind: 'LINK',
        clubId: 'c-photo',
        invitedBy: { id: 'u-anh', fullName: 'Nguyễn Minh Anh' },
        expiresAt: vnDayAt(6, 23, 59),
        status: 'ACTIVE',
      },
      {
        token: 'DEMO-INVITE-EXPIRED',
        kind: 'LINK',
        clubId: 'c-volunteer',
        invitedBy: { id: 'u-anh', fullName: 'Nguyễn Minh Anh' },
        expiresAt: vnDayAt(-2, 12, 0),
        status: 'EXPIRED',
      },
      {
        token: 'DEMO-INVITE-USED',
        kind: 'EMAIL',
        clubId: 'c-volunteer',
        invitedBy: { id: 'u-anh', fullName: 'Nguyễn Minh Anh' },
        expiresAt: vnDayAt(3, 12, 0),
        status: 'USED',
      },
    ],
    attendanceActivities: [
      {
        type: 'SESSION',
        id: 'ses-1',
        clubId: 'c-guitar',
        name: 'Sinh hoạt định kỳ Tuần 12 — Đệm hát Acoustic',
        day: null,
        validCode: 'GUITAR-NOW',
        lateCode: 'GUITAR-LATE',
        expiredCode: 'GUITAR-EXPIRED',
      },
      {
        type: 'EVENT',
        id: 'evt-autumn',
        clubId: 'c-guitar',
        name: 'Đêm nhạc Mùa Thu 2026',
        day: nowIso().slice(0, 10),
        validCode: 'AUTUMN-NOW',
        lateCode: 'AUTUMN-LATE',
        expiredCode: 'AUTUMN-EXPIRED',
      },
    ],
    checkIns: [],
    deviceTokens: [],
    passwordResetTokens: {
      'demo-reset-valid': {
        email: 'ha.le@demo.test',
        emailHint: 'ha***@demo.test',
        status: 'VALID',
        expiresAt: vnDayAt(0, 23, 59),
      },
      'demo-reset-expired': {
        email: 'ha.le@demo.test',
        emailHint: 'ha***@demo.test',
        status: 'EXPIRED',
        expiresAt: vnDayAt(-1, 10, 0),
      },
    },
  }
}

export const mockDb: MockDb = createMockDb()

export function buildCurrentUser(user: MockUser): CurrentUser {
  const memberships = mockDb.memberships
    .filter((m) => m.userId === user.id && m.status !== 'LEFT')
    .map((m) => {
      const club = mockDb.clubs.find((c) => c.id === m.clubId) as MockClub
      return {
        clubId: club.id,
        clubName: club.name,
        shortName: club.shortName,
        logoUrl: club.logoUrl,
        coverUrl: club.coverUrl,
        field: club.field,
        memberStatus: m.status,
        departmentName: m.departmentName,
        positionTitles: m.positionTitles,
        memberCount: club.memberCount,
        clubStatus: club.status,
      }
    })
  const staffEvents = mockDb.staffEvents
    .filter((e) => e.userId === user.id)
    .map(({ userId: _userId, ...rest }) => rest)

  return {
    id: user.id,
    fullName: user.fullName,
    email: user.email,
    avatarUrl: user.avatarUrl,
    accountType: user.accountType,
    studentInfo: user.studentInfo,
    memberships,
    staffEvents,
  }
}

export function toClubPublicInfo(club: MockClub): ClubPublicInfo {
  const { status: _status, memberCount: _memberCount, ...info } = club
  return info
}

/** Tư cách gần nhất ở CLB, giống cách máy chủ trả cho danh bạ và lời mời. */
export function latestMembershipOf(userId: string, clubId: string): MyClubMembership | null {
  const latest = mockDb.memberships.findLast((row) => row.userId === userId && row.clubId === clubId)
  if (!latest) return null
  return { status: latest.status, exitKind: latest.exitKind ?? null, rejectionReason: latest.rejectionReason ?? null }
}
