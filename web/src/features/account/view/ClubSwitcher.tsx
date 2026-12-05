import { CalendarHeart, Check, ChevronsUpDown, LayoutGrid } from 'lucide-react'
import { Link } from 'react-router'
import { cn } from '@/shared/lib/cn'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuLabel, DropdownMenuSeparator, DropdownMenuTrigger } from '@/shared/ui/DropdownMenu'
import { useClubSwitcherViewModel } from '../viewModel/useClubSwitcherViewModel'
import { ClubMonogram } from './ClubMonogram'

/** Tên CLB hiện hành luôn hiện ở đầu trang, bấm để chuyển CLB (FR-ACC-06, IF-01). */
export function ClubSwitcher({ routeClubId, clubTotal, className }: { routeClubId: string | undefined; clubTotal?: (clubId: string) => number; className?: string }) {
  const vm = useClubSwitcherViewModel(routeClubId)
  const pendingOf = (clubId: string) => (clubId !== vm.current?.clubId ? (clubTotal?.(clubId) ?? 0) : 0)
  const othersPending = vm.memberships.some((membership) => pendingOf(membership.clubId) > 0)

  return (
    <DropdownMenu>
      {othersPending && (
        <span id="club-switcher-pending" hidden>
          CLB khác đang có việc chờ bạn xử lý
        </span>
      )}
      <DropdownMenuTrigger
        aria-describedby={othersPending ? 'club-switcher-pending' : undefined}
        className={cn(
          'group flex h-11 min-w-0 items-center gap-2.5 rounded-xl border bg-card/70 py-1 pr-2 pl-1.5 text-left shadow-sm transition-colors hover:border-input/60 hover:bg-card',
          className,
        )}
        aria-label={
          vm.current
            ? `CLB hiện hành: ${vm.current.clubName}. Bấm để chuyển CLB`
            : vm.guestClub
              ? `Đang xem sự kiện của ${vm.guestClub.clubName} với tư cách khách ban tổ chức. Bấm để chuyển CLB`
              : 'Chọn CLB'
        }
      >
        {/* Dưới 400 px header còn chuông, nút giao diện, tài khoản nên bỏ biểu tượng để tên CLB đủ chỗ (IF-01). */}
        {vm.current ? (
          <ClubMonogram clubId={vm.current.clubId} shortName={vm.current.shortName} logoUrl={vm.current.logoUrl} className="size-8 rounded-lg text-2xs max-[399px]:hidden" />
        ) : (
          <span className="inline-flex size-8 items-center justify-center rounded-lg bg-muted text-muted-foreground max-[399px]:hidden">
            {vm.guestClub ? <CalendarHeart aria-hidden className="size-4" /> : <LayoutGrid aria-hidden className="size-4" />}
          </span>
        )}
        <span className="min-w-0 flex-1">
          <span className="hidden text-2xs leading-tight font-semibold text-muted-foreground sm:block">
            {vm.guestClub ? 'Khách ban tổ chức' : vm.inClubRoute ? 'CLB hiện hành' : 'CLB gần nhất'}
          </span>
          {/* Two lines on narrow screens so the current club name stays readable (IF-01). */}
          <span className="line-clamp-2 text-sm leading-tight font-bold sm:line-clamp-1">{vm.current?.clubName ?? vm.guestClub?.clubName ?? 'Chưa chọn CLB'}</span>
        </span>
        <span className="relative shrink-0">
          <ChevronsUpDown aria-hidden className="size-4 text-muted-foreground" />
          {othersPending && <span aria-hidden className="absolute -top-1.5 -right-1 size-2.5 rounded-full bg-destructive ring-2 ring-card" />}
        </span>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="start" className="w-72">
        <DropdownMenuLabel>Chuyển CLB</DropdownMenuLabel>
        {vm.memberships.map((membership) => (
          <DropdownMenuItem key={membership.clubId} onSelect={() => vm.select(membership.clubId)}>
            <ClubMonogram clubId={membership.clubId} shortName={membership.shortName} logoUrl={membership.logoUrl} className="size-7 rounded-lg text-2xs" />
            <span className="min-w-0 flex-1 truncate">{membership.clubName}</span>
            {pendingOf(membership.clubId) > 0 && (
              <span className="flex items-center">
                <span aria-hidden className="size-2.5 rounded-full bg-destructive" />
                <span className="sr-only">, có việc đang chờ</span>
              </span>
            )}
            {membership.clubId === vm.current?.clubId && <Check aria-label="Đang chọn" className="text-primary!" />}
          </DropdownMenuItem>
        ))}
        <DropdownMenuSeparator />
        <DropdownMenuItem asChild>
          <Link to="/clubs">
            <LayoutGrid aria-hidden />
            Tất cả CLB của tôi
          </Link>
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
