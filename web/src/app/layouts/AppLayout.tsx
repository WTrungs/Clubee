import { AnimatePresence, motion } from 'motion/react'
import { ChevronDown, Menu, PanelLeftClose, PanelLeftOpen, ScanLine } from 'lucide-react'
import { useQuery } from '@tanstack/react-query'
import { useId, useState, type ReactNode } from 'react'
import { Link, NavLink, ScrollRestoration, useLocation, useMatch, useOutlet } from 'react-router'
import { ClubSwitcher } from '@/features/account/view/ClubSwitcher'
import { UserMenu } from '@/features/account/view/UserMenu'
import { homeOf } from '@/features/account/viewModel/redirect'
import { pickGuestClub } from '@/features/account/viewModel/useClubSwitcherViewModel'
import { useCurrentUser } from '@/features/account/viewModel/useSession'
import { navCountDescription, navCountLabel, useNavCounts, type NavCountsViewModel } from '@/features/account/viewModel/useNavCounts'
import { clubRepository } from '@/features/club/model/clubRepository'
import { clubQueryKeys } from '@/features/club/viewModel/useClubDetail'
import { NotificationBell } from '@/features/notification/view/NotificationBell'
import { cn } from '@/shared/lib/cn'
import { ScrollToOnMount, useBackScrollRestore } from '@/shared/hooks/useBackScrollRestore'
import { duration, easeOut, pageVariants, spring } from '@/shared/motion/presets'
import { Button } from '@/shared/ui/Button'
import { Logo, LogoMark } from '@/shared/ui/Logo'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import { Tooltip } from '@/shared/ui/Tooltip'
import { buildNavigation, type NavItem, type NavSection } from '../navigation'
import { ThemeToggle } from '../ThemeToggle'
import { useNavGroups, type NavGroupsViewModel } from './navGroupState'
import { useSidebarCollapsed } from './sidebarState'

interface NavItemLinkProps {
  item: NavItem
  indicatorId: string
  counts: NavCountsViewModel
  onNavigate?: () => void
  collapsed: boolean
}

function NavItemLink({ item, indicatorId, counts, onNavigate, collapsed }: NavItemLinkProps) {
  const count = counts.countOf(item.countKey)
  const descriptionId = `${indicatorId}-${item.to}-count`
  const link = (
    <NavLink
      to={item.to}
      end={item.end}
      onClick={onNavigate}
      aria-describedby={count > 0 ? descriptionId : undefined}
      // Chuỗi chứ không phải hàm: Tooltip bọc link bằng Slot, Slot chỉ gộp được className dạng chuỗi.
      className={cn(
        'relative flex h-11 items-center gap-3 rounded-xl text-sm font-semibold text-muted-foreground transition-colors hover:bg-muted hover:text-foreground aria-[current=page]:text-on-primary-soft aria-[current=page]:hover:bg-transparent',
        collapsed ? 'justify-center px-0' : 'px-3',
      )}
    >
      {({ isActive }) => (
        <>
          {isActive && <motion.span layoutId={indicatorId} transition={spring} className="pointer-events-none absolute inset-0 rounded-xl bg-primary-soft" />}
          <item.icon aria-hidden className="relative size-5 shrink-0" />
          <span className={collapsed ? 'sr-only' : 'relative min-w-0 flex-1 truncate'}>{item.label}</span>
          {count > 0 &&
            (collapsed ? (
              <span aria-hidden className="absolute top-2 right-3 size-2.5 rounded-full bg-destructive ring-2 ring-card" />
            ) : (
              <CountBadge count={count} />
            ))}
        </>
      )}
    </NavLink>
  )
  return (
    <li>
      {collapsed ? (
        <Tooltip content={count > 0 ? `${item.label} (${navCountLabel(count)})` : item.label} side="right">
          {link}
        </Tooltip>
      ) : (
        link
      )}
      {count > 0 && (
        <span id={descriptionId} hidden>
          {navCountDescription(count)}
        </span>
      )}
    </li>
  )
}

function CountBadge({ count }: { count: number }) {
  return (
    <span aria-hidden className="relative min-w-5 rounded-full bg-destructive px-1.5 text-center text-2xs leading-5 font-bold tracking-normal text-destructive-foreground tabular-nums">
      {navCountLabel(count)}
    </span>
  )
}

interface NavGroupProps {
  section: NavSection
  open: boolean
  onToggle: () => void
  children: ReactNode
  counts: NavCountsViewModel
}

function NavGroup({ section, open, onToggle, children, counts }: NavGroupProps) {
  const listId = useId()
  const total = section.items.reduce((sum, item) => sum + counts.countOf(item.countKey), 0)
  const showTotal = !open && total > 0
  return (
    <div>
      <button
        type="button"
        onClick={onToggle}
        aria-expanded={open}
        aria-controls={open ? listId : undefined}
        aria-describedby={showTotal ? `${listId}-count` : undefined}
        className="flex h-11 w-full items-center gap-2 rounded-xl px-3 text-2xs font-bold tracking-wider text-muted-foreground uppercase transition-colors hover:bg-muted hover:text-foreground lg:h-9"
      >
        <span className="min-w-0 flex-1 truncate text-left">{section.title}</span>
        {showTotal && <CountBadge count={total} />}
        <ChevronDown aria-hidden className={cn('size-4 shrink-0 transition-transform', !open && '-rotate-90')} />
      </button>
      {showTotal && (
        <span id={`${listId}-count`} hidden>
          {navCountDescription(total)}
        </span>
      )}
      <AnimatePresence initial={false}>
        {open && (
          <motion.ul
            key="items"
            id={listId}
            initial={{ height: 0, opacity: 0 }}
            animate={{ height: 'auto', opacity: 1 }}
            exit={{ height: 0, opacity: 0 }}
            transition={{ duration: duration.base, ease: easeOut }}
            className="space-y-1 overflow-hidden"
          >
            {children}
          </motion.ul>
        )}
      </AnimatePresence>
    </div>
  )
}

interface NavListProps {
  sections: NavSection[]
  indicatorId: string
  counts: NavCountsViewModel
  groups: NavGroupsViewModel
  onNavigate?: () => void
  collapsed?: boolean
}

function NavList({ sections, indicatorId, counts, groups, onNavigate, collapsed = false }: NavListProps) {
  return (
    <nav aria-label="Điều hướng chính">
      {sections.map((section, index) => {
        const items = section.items.map((item) => <NavItemLink key={item.to} item={item} indicatorId={indicatorId} counts={counts} onNavigate={onNavigate} collapsed={collapsed} />)
        if (collapsed) {
          return (
            <div key={section.title} className={index > 0 ? 'mt-3' : undefined}>
              <p className="sr-only">{section.title}</p>
              {index > 0 && <div aria-hidden className="mx-2 mb-3 border-t" />}
              <ul className="space-y-1">{items}</ul>
            </div>
          )
        }
        if (section.collapsible) {
          return (
            <div key={section.title} className="mt-1">
              {section.items.length > 1 ? (
                <NavGroup section={section} open={groups.isOpen(section.title)} onToggle={() => groups.toggle(section.title)} counts={counts}>
                  {items}
                </NavGroup>
              ) : (
                <ul className="space-y-1">{items}</ul>
              )}
            </div>
          )
        }
        return (
          <div key={section.title} className={index > 0 ? 'mt-6' : undefined}>
            <p className="mb-2 truncate px-3 text-2xs font-bold tracking-wider text-muted-foreground uppercase">{section.title}</p>
            <ul className="space-y-1">{items}</ul>
          </div>
        )
      })}
    </nav>
  )
}

export function AppLayout() {
  const location = useLocation()
  const outlet = useOutlet()
  const restoreY = useBackScrollRestore()
  const clubMatch = useMatch('/clubs/:clubId/*')
  const routeClubId = clubMatch?.params.clubId
  const user = useCurrentUser()
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [collapsed, toggleCollapsed] = useSidebarCollapsed()
  // Người ngoài CLB đang làm BTC một sự kiện của CLB này là khách (FR-EVT-07); máy chủ vẫn tự kiểm từng trang.
  const guestClub = pickGuestClub(user.memberships, user.staffEvents, routeClubId)
  const clubName = guestClub?.clubName ?? user.memberships.find((membership) => membership.clubId === routeClubId)?.clubName
  // Dùng chung bộ nhớ đệm với trang CLB để menu biết mục quản lý nào được hiện.
  const memberClub = routeClubId !== undefined && !guestClub && user.accountType !== 'ADMIN' && user.memberships.some((membership) => membership.clubId === routeClubId)
  const club = useQuery({ queryKey: clubQueryKeys.detail(routeClubId ?? ''), queryFn: () => clubRepository.getClub(routeClubId ?? ''), enabled: memberClub })
  const sections = buildNavigation(routeClubId, clubName, user.accountType, guestClub ? 'EVENT_GUEST' : 'MEMBER', memberClub ? (club.data?.allowedActions ?? []) : [])
  const groups = useNavGroups(sections, location.pathname)
  const admin = user.accountType === 'ADMIN'
  const home = homeOf(user.accountType)
  const counts = useNavCounts(memberClub ? routeClubId : undefined, !admin)

  return (
    <div className="relative min-h-dvh">
      <ScrollRestoration />
      <a
        href="#main"
        className="sr-only z-60 rounded-lg bg-primary px-4 py-2 font-semibold text-primary-foreground focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
      >
        Bỏ qua điều hướng
      </a>

      <aside
        aria-label="Thanh bên"
        className={cn(
          'fixed inset-y-0 left-0 z-30 hidden flex-col border-r bg-card transition-[width] duration-200 motion-reduce:transition-none lg:flex',
          collapsed ? 'w-[4.5rem]' : 'w-64',
        )}
      >
        <Link
          to={home}
          className={cn('flex h-16 shrink-0 items-center', collapsed ? 'justify-center' : 'px-5')}
          aria-label={admin ? 'Clubee, về trang quản trị' : 'Clubee, về danh sách CLB'}
        >
          {collapsed ? <LogoMark /> : <Logo />}
        </Link>
        <div className={cn('flex-1 overflow-x-hidden overflow-y-auto py-4', collapsed ? 'px-2' : 'px-3')}>
          <NavList key={String(collapsed)} sections={sections} indicatorId={collapsed ? 'nav-rail' : 'nav-desktop'} counts={counts} groups={groups} collapsed={collapsed} />
        </div>
        <div className={cn('shrink-0 border-t p-2', collapsed && 'flex justify-center')}>
          {collapsed ? (
            <Tooltip content="Mở rộng thanh bên" side="right">
              <Button variant="ghost" size="icon" aria-label="Mở rộng thanh bên" aria-expanded={false} onClick={toggleCollapsed}>
                <PanelLeftOpen aria-hidden />
              </Button>
            </Tooltip>
          ) : (
            <Button variant="ghost" className="w-full justify-start text-muted-foreground" aria-label="Thu gọn thanh bên" aria-expanded onClick={toggleCollapsed}>
              <PanelLeftClose aria-hidden />
              Thu gọn
            </Button>
          )}
        </div>
      </aside>

      <div className={cn('relative transition-[padding] duration-200 motion-reduce:transition-none', collapsed ? 'lg:pl-[4.5rem]' : 'lg:pl-64')}>
        <header className="sticky top-0 z-20 border-b bg-card">
          <div className="mx-auto flex h-16 max-w-7xl items-center gap-2 px-4 sm:gap-3 sm:px-6 lg:px-8">
            <Button
              variant="ghost"
              size="icon"
              className="relative -ml-2 lg:hidden"
              aria-label="Mở menu"
              aria-describedby={counts.anyPending ? 'nav-menu-pending' : undefined}
              onClick={() => setDrawerOpen(true)}
            >
              <Menu aria-hidden />
              {counts.anyPending && <span aria-hidden className="absolute top-2 right-2 size-2.5 rounded-full bg-destructive ring-2 ring-card" />}
            </Button>
            {counts.anyPending && (
              <span id="nav-menu-pending" hidden>
                Có việc đang chờ bạn xử lý
              </span>
            )}
            {admin ? (
              <p className="truncate text-sm font-semibold">Quản trị hệ thống</p>
            ) : (
              <ClubSwitcher routeClubId={routeClubId} clubTotal={counts.clubTotal} className="w-full max-w-xs flex-1 sm:flex-none" />
            )}
            <div className="ml-auto flex shrink-0 items-center gap-1">
              {!admin && (
                <Tooltip content="Quét QR" side="bottom">
                  <Button asChild variant="ghost" size="icon">
                    <Link to="/scan" aria-label="Quét QR">
                      <ScanLine aria-hidden />
                    </Link>
                  </Button>
                </Tooltip>
              )}
              <NotificationBell />
              <ThemeToggle />
              <UserMenu />
            </div>
          </div>
        </header>

        <main id="main" className="mx-auto w-full max-w-7xl px-4 py-6 sm:px-6 sm:py-8 lg:px-8">
          <AnimatePresence mode="wait" initial={false}>
            <motion.div key={location.pathname} variants={pageVariants} initial="initial" animate="animate" exit="exit">
              <ScrollToOnMount y={restoreY} />
              {outlet}
            </motion.div>
          </AnimatePresence>
        </main>
      </div>

      <Sheet open={drawerOpen} onOpenChange={setDrawerOpen}>
        <SheetContent side="left" title="Menu" hideHeader>
          <div className="flex h-16 items-center border-b px-5">
            <Logo />
          </div>
          <div className="px-3 py-4">
            <NavList sections={sections} indicatorId="nav-mobile" counts={counts} groups={groups} onNavigate={() => setDrawerOpen(false)} />
          </div>
        </SheetContent>
      </Sheet>
    </div>
  )
}
