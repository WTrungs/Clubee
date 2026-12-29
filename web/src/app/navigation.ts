import {
  Award,
  Boxes,
  Building2,
  CalendarCheck,
  CalendarClock,
  CalendarDays,
  CalendarRange,
  ChartNoAxesColumn,
  ChartPie,
  Compass,
  FolderOpen,
  Gauge,
  KanbanSquare,
  LayoutDashboard,
  LayoutGrid,
  ListTodo,
  Network,
  KeyRound,
  Newspaper,
  type LucideIcon,
  UserCog,
  UserPlus,
  UsersRound,
  Wallet,
} from 'lucide-react'
import type { AccountType } from '@/features/account/model/accountTypes'
import type { NavCountKey } from '@/features/account/model/navCountTypes'
import type { ClubAction, ClubViewerRole } from '@/features/club/model/clubTypes'

/** Có một trong các quyền này thì hiện mục Báo cáo (FR-RPT-03, 04, 06). */
const REPORT_ACTIONS: ClubAction[] = ['VIEW_CLUB_REPORT', 'VIEW_DEPARTMENT_REPORTS', 'VIEW_AUDIT_LOG']

export interface NavItem {
  to: string
  label: string
  icon: LucideIcon
  /** Chỉ sáng khi đúng đường dẫn, không sáng cho trang con. */
  end?: boolean
  countKey?: NavCountKey
}

export interface NavSection {
  title: string
  items: NavItem[]
  collapsible?: boolean
}

/** Admin chỉ có khu quản trị (SRS 3.4); người dùng có mục cá nhân và mục của CLB đang mở; khách của sự kiện chỉ có mục Sự kiện. */
export function buildNavigation(
  clubId: string | undefined,
  clubName: string | undefined,
  accountType: AccountType = 'USER',
  viewerRole: ClubViewerRole = 'MEMBER',
  clubActions: readonly ClubAction[] = [],
): NavSection[] {
  if (accountType === 'ADMIN') {
    return [
      {
        title: 'Quản trị hệ thống',
        items: [
          { to: '/admin', label: 'Số liệu', icon: Gauge, end: true },
          { to: '/admin/accounts', label: 'Tài khoản', icon: UserCog, end: true },
          { to: '/admin/clubs', label: 'CLB', icon: Building2, end: true },
          { to: '/admin/presidency-transfer-requests', label: 'Chuyển quyền chủ nhiệm', icon: UserCog, end: true },
        ],
      },
    ]
  }
  const sections: NavSection[] = [
    {
      title: 'Cá nhân',
      items: [
        { to: '/clubs', label: 'CLB của tôi', icon: LayoutGrid, end: true },
        { to: '/directory', label: 'Tìm CLB', icon: Compass, end: true },
        { to: '/me/tasks', label: 'Công việc của tôi', icon: ListTodo, end: true, countKey: 'myTasks' },
        { to: '/me/calendar', label: 'Lịch của tôi', icon: CalendarClock, end: true },
        { to: '/me/activity', label: 'Hoạt động của tôi', icon: ChartNoAxesColumn, end: true },
      ],
    },
  ]
  if (clubId && viewerRole === 'EVENT_GUEST') {
    sections.push({ title: clubName ?? 'CLB', items: [{ to: `/clubs/${clubId}/events`, label: 'Sự kiện', icon: CalendarDays }] })
  } else if (clubId) {
    const club = `/clubs/${clubId}`
    sections.push({ title: clubName ?? 'CLB', items: [{ to: club, label: 'Tổng quan', icon: LayoutDashboard, end: true }] })
    // Mục quản lý chỉ hiện khi máy chủ cho phép; trang vẫn tự kiểm quyền.
    const groups: NavSection[] = [
      {
        title: 'Hoạt động',
        items: [
          { to: `${club}/events`, label: 'Sự kiện', icon: CalendarDays, countKey: 'events' },
          { to: `${club}/sessions`, label: 'Sinh hoạt', icon: CalendarCheck, countKey: 'sessions' },
          { to: `${club}/tasks`, label: 'Công việc', icon: KanbanSquare, countKey: 'tasks' },
          { to: `${club}/news`, label: 'Tin tức', icon: Newspaper },
        ],
      },
      {
        title: 'Nhân sự',
        items: [
          { to: `${club}/members`, label: 'Thành viên', icon: UsersRound, countKey: 'members' },
          ...(clubActions.includes('MANAGE_RECRUITMENT') || clubActions.includes('VIEW_JUDGING')
            ? [{ to: `${club}/recruitments`, label: 'Tuyển thành viên', icon: UserPlus, countKey: 'recruitments' as const }]
            : []),
          { to: `${club}/structure`, label: 'Cơ cấu', icon: Network },
          { to: `${club}/contributions`, label: 'Điểm đóng góp', icon: Award },
        ],
      },
      {
        title: 'Nguồn lực',
        items: [
          { to: `${club}/finance`, label: 'Tài chính', icon: Wallet, countKey: 'finance' },
          { to: `${club}/assets`, label: 'Tài sản', icon: Boxes, countKey: 'assets' },
          { to: `${club}/documents`, label: 'Tài liệu', icon: FolderOpen },
        ],
      },
      {
        title: 'Quản trị',
        items: [
          { to: `${club}/terms`, label: 'Nhiệm kỳ', icon: CalendarRange, countKey: 'terms' },
          ...(clubActions.includes('VIEW_PERMISSIONS') ? [{ to: `${club}/roles`, label: 'Phân quyền', icon: KeyRound }] : []),
          ...(clubActions.some((action) => REPORT_ACTIONS.includes(action)) ? [{ to: `${club}/reports`, label: 'Báo cáo', icon: ChartPie }] : []),
        ],
      },
    ]
    sections.push(...groups.filter((group) => group.items.length > 0).map((group) => ({ ...group, collapsible: true })))
  }
  return sections
}
