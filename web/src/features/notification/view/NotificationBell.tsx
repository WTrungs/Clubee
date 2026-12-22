import { Bell } from 'lucide-react'
import { NavLink } from 'react-router'
import { CountBadge } from '@/shared/ui/CountBadge'
import { Tooltip } from '@/shared/ui/Tooltip'
import { unreadBadge } from '../viewModel/notificationDisplay'
import { useUnreadCount } from '../viewModel/useUnreadCount'

/** Lối vào hộp thông báo (FR-NOT-03); là liên kết thay cho popover vì ở 360 px không đủ chỗ. */
export function NotificationBell() {
  const unread = useUnreadCount()
  const count = unread.data?.count ?? 0
  const badge = unreadBadge(count)
  return (
    <Tooltip content="Thông báo" side="bottom">
      <NavLink
        to="/notifications"
        aria-label={count > 0 ? `Thông báo, ${count} chưa đọc` : 'Thông báo'}
        className="relative inline-flex size-11 items-center justify-center rounded-lg text-foreground transition-colors hover:bg-muted aria-[current=page]:bg-muted"
      >
        <Bell aria-hidden className="size-5" />
        {badge && (
          <CountBadge label={badge} className="absolute top-1 right-1 ring-2 ring-card" />
        )}
      </NavLink>
    </Tooltip>
  )
}
