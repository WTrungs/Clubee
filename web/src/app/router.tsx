import { createBrowserRouter, Navigate } from 'react-router'
import { AdminOnly, GuestOnly, RequireAuth, UserOnly } from '@/features/account/view/RequireAuth'
import { FullScreenLoader } from '@/shared/ui/FullScreenLoader'
import { AppLayout } from './layouts/AppLayout'
import { AuthLayout } from './layouts/AuthLayout'
import { ClubLayout } from './layouts/ClubLayout'
import { PublicLayout } from './layouts/PublicLayout'
import { NotFoundPage } from './NotFoundPage'
import { RouteErrorPage } from './RouteErrorPage'

export const router = createBrowserRouter([
  {
    errorElement: <RouteErrorPage />,
    // Every page loads on demand, so the first paint needs a loader instead of a blank screen.
    hydrateFallbackElement: <FullScreenLoader />,
    children: [
      {
        element: <GuestOnly />,
        children: [
          { path: '/', lazy: () => import('./landing/LandingPage').then((module) => ({ Component: module.LandingPage })) },
          {
            element: <AuthLayout />,
            children: [
              { path: '/login', lazy: () => import('@/features/account/view/LoginPage').then((module) => ({ Component: module.LoginPage })) },
              { path: '/register', lazy: () => import('@/features/account/view/RegisterPage').then((module) => ({ Component: module.RegisterPage })) },
              {
                path: '/forgot-password',
                lazy: () => import('@/features/account/view/ForgotPasswordPage').then((module) => ({ Component: module.ForgotPasswordPage })),
              },
            ],
          },
        ],
      },
      {
        // Danh bạ công khai cho cả khách chưa đăng nhập (FR-CLB-05, SRS 3.5).
        element: <PublicLayout />,
        children: [
          { path: '/explore', lazy: () => import('@/features/club/view/PublicDirectoryPage').then((module) => ({ Component: module.PublicDirectoryPage })) },
          { path: '/explore/:clubId', lazy: () => import('@/features/club/view/PublicClubPage').then((module) => ({ Component: module.PublicClubPage })) },
          { path: '/explore/:clubId/news/:newsId', lazy: () => import('@/features/club/view/PublicNewsPage').then((module) => ({ Component: module.PublicNewsPage })) },
          { path: '/guest-pass/:code', lazy: () => import('@/features/event/view/GuestPassPage').then((module) => ({ Component: module.GuestPassPage })) },
          { path: '/explore/events/:eventId', lazy: () => import('@/features/event/view/PublicEventPage').then((module) => ({ Component: module.PublicEventPage })) },
        ],
      },
      {
        // Liên kết trong email mở được cả khi đang đăng nhập (FR-ACC-03).
        element: <AuthLayout />,
        children: [
          {
            path: '/reset-password',
            lazy: () => import('@/features/account/view/ResetPasswordPage').then((module) => ({ Component: module.ResetPasswordPage })),
          },
          { path: '/verify-email', lazy: () => import('@/features/account/view/VerifyEmailPage').then((module) => ({ Component: module.VerifyEmailPage })) },
        ],
      },
      {
        element: <RequireAuth />,
        children: [
          {
            element: <AppLayout />,
            children: [
              // Trang dùng chung cho mọi loại tài khoản.
              { path: '/me/profile', lazy: () => import('@/features/account/view/ProfilePage').then((module) => ({ Component: module.ProfilePage })) },
              { path: '/settings', lazy: () => import('@/features/account/view/SettingsPage').then((module) => ({ Component: module.SettingsPage })) },
              { path: '/me/notification-settings', element: <Navigate to="/settings?tab=notifications" replace /> },
              {
                path: '/notifications',
                lazy: () => import('@/features/notification/view/NotificationsPage').then((module) => ({ Component: module.NotificationsPage })),
              },
              {
                element: <AdminOnly />,
                children: [
                  { path: '/admin', lazy: () => import('@/features/account/view/AdminMetricsPage').then((module) => ({ Component: module.AdminMetricsPage })) },
                  { path: '/admin/presidency-transfer-requests', lazy: () => import('@/features/account/view/PresidencyTransfersPage').then((module) => ({ Component: module.PresidencyTransfersPage })) },
                  {
                    path: '/admin/accounts',
                    lazy: () => import('@/features/account/view/AdminAccountsPage').then((module) => ({ Component: module.AdminAccountsPage })),
                  },
                  {
                    path: '/admin/clubs',
                    lazy: () => import('@/features/account/view/AdminClubsPage').then((module) => ({ Component: module.AdminClubsPage })),
                  },
                ],
              },
              {
                element: <UserOnly />,
                children: [
                  { path: '/clubs', lazy: () => import('@/features/account/view/MyClubsPage').then((module) => ({ Component: module.MyClubsPage })) },
                  {
                    path: '/directory',
                    lazy: () => import('@/features/club/view/ClubDirectoryPage').then((module) => ({ Component: module.ClubDirectoryPage })),
                  },
                  {
                    path: '/invite/:token',
                    lazy: () => import('@/features/member/view/InvitationPage').then((module) => ({ Component: module.InvitationPage })),
                  },
                  {
                    path: '/recruitments/:recruitmentId',
                    lazy: () => import('@/features/recruitment/view/ApplyPage').then((module) => ({ Component: module.ApplyPage })),
                  },
                  { path: '/me/tasks', lazy: () => import('@/features/task/view/MyTasksPage').then((module) => ({ Component: module.MyTasksPage })) },
                  { path: '/me/activity', lazy: () => import('@/features/report/view/MyActivityPage').then((module) => ({ Component: module.MyActivityPage })) },
                  { path: '/me/calendar', lazy: () => import('@/features/calendar/view/CalendarPage').then((module) => ({ Component: module.CalendarPage })) },
                  {
                    path: '/scan',
                    lazy: () => import('@/features/attendance/view/AttendanceScanPage').then((module) => ({ Component: module.AttendanceScanPage })),
                  },
                  {
                    path: '/clubs/:clubId',
                    element: <ClubLayout />,
                    children: [
                      { index: true, lazy: () => import('@/features/club/view/ClubOverviewPage').then((module) => ({ Component: module.ClubOverviewPage })) },
                      { path: 'structure', lazy: () => import('@/features/org/view/OrgStructurePage').then((module) => ({ Component: module.OrgStructurePage })) },
                      { path: 'roles', lazy: () => import('@/features/org/view/RolesPage').then((module) => ({ Component: module.RolesPage })) },
                      { path: 'roles/new', lazy: () => import('@/features/org/view/RoleEditorPage').then((module) => ({ Component: module.RoleEditorPage })) },
                      { path: 'roles/:roleId', lazy: () => import('@/features/org/view/RoleEditorPage').then((module) => ({ Component: module.RoleEditorPage })) },
                      { path: 'terms', lazy: () => import('@/features/term/view/TermsPage').then((module) => ({ Component: module.TermsPage })) },
                      {
                        path: 'terms/:termId',
                        lazy: () => import('@/features/term/view/TermDetailPage').then((module) => ({ Component: module.TermDetailPage })),
                      },
                      {
                        path: 'handovers/:handoverId',
                        lazy: () => import('@/features/term/view/HandoverPage').then((module) => ({ Component: module.HandoverPage })),
                      },
                      { path: 'members', lazy: () => import('@/features/member/view/MembersPage').then((module) => ({ Component: module.MembersPage })) },
                      { path: 'tasks', lazy: () => import('@/features/task/view/ClubTasksPage').then((module) => ({ Component: module.ClubTasksPage })) },
                      {
                        path: 'members/:membershipId',
                        lazy: () => import('@/features/member/view/MemberDetailPage').then((module) => ({ Component: module.MemberDetailPage })),
                      },
                      {
                        path: 'tasks/:taskId',
                        lazy: () => import('@/features/task/view/TaskDetailPage').then((module) => ({ Component: module.TaskDetailPage })),
                      },
                      { path: 'events', lazy: () => import('@/features/event/view/EventListPage').then((module) => ({ Component: module.EventListPage })) },
                      {
                        path: 'events/:eventId',
                        lazy: () => import('@/features/event/view/EventDetailPage').then((module) => ({ Component: module.EventDetailPage })),
                      },
                      {
                        path: 'sessions',
                        lazy: () => import('@/features/attendance/view/SessionListPage').then((module) => ({ Component: module.SessionListPage })),
                      },
                      {
                        path: 'sessions/:sessionId',
                        lazy: () => import('@/features/attendance/view/SessionDetailPage').then((module) => ({ Component: module.SessionDetailPage })),
                      },
                      { path: 'news', lazy: () => import('@/features/news/view/NewsPage').then((module) => ({ Component: module.NewsPage })) },
                      { path: 'documents', lazy: () => import('@/features/document/view/DocumentsPage').then((module) => ({ Component: module.DocumentsPage })) },
                      { path: 'assets', lazy: () => import('@/features/asset/view/AssetsPage').then((module) => ({ Component: module.AssetsPage })) },
                      { path: 'contributions', lazy: () => import('@/features/contribution/view/ContributionsPage').then((module) => ({ Component: module.ContributionsPage })) },
                      {
                        path: 'recruitments',
                        lazy: () => import('@/features/recruitment/view/RecruitmentsPage').then((module) => ({ Component: module.RecruitmentsPage })),
                      },
                      {
                        path: 'recruitments/:recruitmentId',
                        lazy: () => import('@/features/recruitment/view/RecruitmentDetailPage').then((module) => ({ Component: module.RecruitmentDetailPage })),
                      },
                      { path: 'finance', lazy: () => import('@/features/finance/view/FinancePage').then((module) => ({ Component: module.FinancePage })) },
                      {
                        path: 'finance/transactions/:transactionId',
                        lazy: () => import('@/features/finance/view/TransactionDetailPage').then((module) => ({ Component: module.TransactionDetailPage })),
                      },
                      { path: 'reports', lazy: () => import('@/features/report/view/ClubReportsPage').then((module) => ({ Component: module.ClubReportsPage })) },
                    ],
                  },
                ],
              },
              { path: '*', element: <NotFoundPage /> },
            ],
          },
        ],
      },
    ],
  },
])
