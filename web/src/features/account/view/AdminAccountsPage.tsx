import { motion } from 'motion/react'
import { Eye, KeyRound, Lock, LockOpen, SearchX } from 'lucide-react'
import { memberStatusDisplay } from '@/features/account/viewModel/memberStatus'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { useMediaQuery } from '@/shared/hooks/useMediaQuery'
import { cn } from '@/shared/lib/cn'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Avatar } from '@/shared/ui/Avatar'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { FilterBar, FilterSelect, type ActiveFilter } from '@/shared/ui/FilterMenu'
import { Pagination, SearchInput } from '@/shared/ui/ListControls'
import { PageHeader } from '@/shared/ui/PageHeader'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { AccountType } from '../model/accountTypes'
import type { AccountStatus, AdminAccount, AdminAccountDetail } from '../model/adminTypes'
import { ACCOUNT_STATUSES, accountStatusDisplay, accountTypeLabel, clubCountText, lastLoginText, lockLine } from '../viewModel/adminDisplay'
import { useAdminAccountsViewModel, type AdminAccountsViewModel } from '../viewModel/useAdminAccountsViewModel'

function AccountActions({ account, vm, onDetail }: { account: AdminAccount; vm: AdminAccountsViewModel; onDetail?: () => void }) {
  return (
    <div className="flex flex-wrap justify-end gap-2">
      {onDetail && (
        <Button size="sm" variant="outline" onClick={onDetail}>
          <Eye aria-hidden />
          Xem chi tiết
        </Button>
      )}
      {account.allowedActions.includes('SEND_PASSWORD_RESET') && (
        <Button size="sm" variant="outline" disabled={vm.pending} onClick={() => vm.openDialog(account, 'SEND_PASSWORD_RESET')}>
          <KeyRound aria-hidden />
          Gửi liên kết đặt mật khẩu
        </Button>
      )}
      {account.allowedActions.includes('LOCK') && (
        <Button size="sm" variant="outline" className="text-destructive" disabled={vm.pending} onClick={() => vm.openDialog(account, 'LOCK')}>
          <Lock aria-hidden />
          Khóa
        </Button>
      )}
      {account.allowedActions.includes('UNLOCK') && (
        <Button size="sm" disabled={vm.pending} onClick={() => vm.openDialog(account, 'UNLOCK')}>
          <LockOpen aria-hidden />
          Mở khóa
        </Button>
      )}
    </div>
  )
}

function AccountSummary({ account }: { account: AdminAccount }) {
  const display = accountStatusDisplay[account.status]
  const lock = lockLine(account)
  return (
    <div className="min-w-0 space-y-1">
      <div className="flex flex-wrap items-center gap-2">
        <p className="font-semibold">{account.fullName}</p>
        <Badge tone={display.tone}>{display.label}</Badge>
        {account.accountType === 'ADMIN' && <Badge tone="info">Quản trị</Badge>}
      </div>
      <p className="text-sm break-all">{account.email}</p>
      <p className="text-xs text-muted-foreground">
        Tạo ngày {formatDate(account.createdAt)} - {lastLoginText(account.lastLoginAt)} - {clubCountText(account.clubCount)}
      </p>
      {lock && <p className="text-xs text-status-danger">{lock}</p>}
    </div>
  )
}

function DetailRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="grid grid-cols-1 gap-0.5 sm:grid-cols-[9rem_minmax(0,1fr)] sm:gap-3">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className="text-sm font-medium [overflow-wrap:anywhere]">{value}</dd>
    </div>
  )
}

function AccountDetail({ account, vm }: { account: AdminAccountDetail; vm: AdminAccountsViewModel }) {
  const display = accountStatusDisplay[account.status]
  const lock = lockLine(account)
  return (
    <div className="space-y-6 p-5">
      <div className="flex items-center gap-3">
        <Avatar name={account.fullName} imageUrl={account.avatarUrl} size="lg" />
        <div className="min-w-0">
          <p className="font-bold [overflow-wrap:anywhere]">{account.fullName}</p>
          <p className="mt-1 flex flex-wrap gap-1.5">
            <Badge tone={display.tone}>{display.label}</Badge>
            <Badge tone="neutral">{accountTypeLabel[account.accountType]}</Badge>
          </p>
        </div>
      </div>
      {lock && <p className="rounded-xl bg-status-danger-soft p-3 text-sm text-status-danger">{lock}</p>}
      <section aria-labelledby="account-profile" className="space-y-3">
        <h3 id="account-profile" className="text-sm font-bold">
          Hồ sơ
        </h3>
        <dl className="space-y-2">
          <DetailRow label="Email" value={account.email} />
          {account.pendingEmail && <DetailRow label="Email chờ xác thực" value={account.pendingEmail} />}
          <DetailRow label="Số điện thoại" value={account.phone ?? 'Chưa cung cấp'} />
          <DetailRow label="Ngày sinh" value={account.birthDate ? formatDate(account.birthDate) : 'Chưa cung cấp'} />
          {account.studentInfo && (
            <>
              <DetailRow label="MSSV" value={account.studentInfo.studentId} />
              <DetailRow label="Khoa, lớp" value={`${account.studentInfo.facultyName} - ${account.studentInfo.className}`} />
            </>
          )}
          <DetailRow label="Ngày tạo" value={formatDateTime(account.createdAt)} />
          <DetailRow label="Đăng nhập gần nhất" value={account.lastLoginAt ? formatDateTime(account.lastLoginAt) : 'Chưa đăng nhập lần nào'} />
        </dl>
      </section>
      <section aria-labelledby="account-clubs" className="space-y-3">
        <h3 id="account-clubs" className="text-sm font-bold">
          CLB đã và đang tham gia
        </h3>
        {account.memberships.length === 0 ? (
          <p className="text-sm text-muted-foreground">Chưa tham gia CLB nào.</p>
        ) : (
          <ul className="space-y-2">
            {account.memberships.map((membership, index) => (
              <li key={`${membership.clubId}-${index}`} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border p-3 text-sm">
                <span className="min-w-0 font-semibold [overflow-wrap:anywhere]">{membership.clubName}</span>
                <span className="flex flex-wrap items-center gap-2 text-muted-foreground">
                  <Badge tone={memberStatusDisplay[membership.status].tone}>{memberStatusDisplay[membership.status].label}</Badge>
                  {membership.joinedOn && <span>{membership.leftOn ? `${formatDate(membership.joinedOn)} – ${formatDate(membership.leftOn)}` : `Từ ${formatDate(membership.joinedOn)}`}</span>}
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>
      <section aria-labelledby="account-locks" className="space-y-3">
        <h3 id="account-locks" className="text-sm font-bold">
          Lịch sử khóa, mở khóa
        </h3>
        {account.lockHistory.length === 0 ? (
          <p className="text-sm text-muted-foreground">Chưa khóa lần nào.</p>
        ) : (
          <ul className="space-y-2">
            {account.lockHistory.map((event) => (
              <li key={`${event.action}-${event.at}`} className="rounded-xl bg-muted/50 p-3 text-sm">
                <p className="font-semibold">
                  {event.action === 'LOCK' ? 'Khóa' : 'Mở khóa'} lúc {formatDateTime(event.at)}
                  {event.by && <span className="font-normal text-muted-foreground"> - {event.by.fullName}</span>}
                </p>
                {event.reason && <p className="text-muted-foreground">Lý do: {event.reason}</p>}
              </li>
            ))}
          </ul>
        )}
      </section>
      <AccountActions account={account} vm={vm} />
    </div>
  )
}

/** FR-ACC-09: mọi tài khoản của hệ thống; Admin xem được mọi thông tin trừ mật khẩu, mỗi lần xem chi tiết được ghi nhật ký. */
export function AdminAccountsPage() {
  const vm = useAdminAccountsViewModel()
  const wide = useMediaQuery('(min-width: 768px)')
  // Chữ của hộp thoại lấy theo lần mở gần nhất để không đổi giữa lúc đang đóng.
  const shown = vm.shownDialog
  const transitionMode = shown && shown.mode !== 'SEND_PASSWORD_RESET' ? shown.mode : 'LOCK'
  const active: ActiveFilter[] = [
    ...(vm.status ? [{ key: 'status', label: accountStatusDisplay[vm.status].label, onRemove: () => vm.setStatus('') }] : []),
    ...(vm.type ? [{ key: 'type', label: accountTypeLabel[vm.type], onRemove: () => vm.setType('') }] : []),
  ]

  return (
    <div>
      <PageHeader eyebrow="Quản trị hệ thống" title="Tài khoản" />
      <FilterBar
        className="mb-3"
        search={<SearchInput label="Tìm tài khoản" placeholder="Tìm theo tên hoặc email…" value={vm.keyword} onValueChange={vm.setKeyword} />}
        active={active}
        onClear={vm.clearFilters}
      >
        <FilterSelect label="Trạng thái" value={vm.status} onValueChange={(value) => vm.setStatus(value as AccountStatus | '')}>
          <option value="">Mọi trạng thái</option>
          {ACCOUNT_STATUSES.map((status) => (
            <option key={status} value={status}>
              {accountStatusDisplay[status].label}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect label="Loại tài khoản" value={vm.type} onValueChange={(value) => vm.setType(value as AccountType | '')}>
          <option value="">Mọi loại</option>
          <option value="USER">{accountTypeLabel.USER}</option>
          <option value="ADMIN">{accountTypeLabel.ADMIN}</option>
        </FilterSelect>
      </FilterBar>
      {!vm.loading && !vm.error && <p className="mb-3 text-sm text-muted-foreground">{vm.totalElements} tài khoản</p>}
      <ConflictBanner show={vm.conflict} onReload={vm.reloadAfterConflict} message="Tài khoản vừa được thay đổi ở nơi khác. Tải lại để xem trạng thái mới nhất." />

      {vm.loading && (
        <div className="space-y-3" role="status" aria-label="Đang tải tài khoản">
          <Skeleton className="h-24 rounded-2xl" />
          <Skeleton className="h-24 rounded-2xl" />
        </div>
      )}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {!vm.loading && !vm.error && vm.accounts.length === 0 && <EmptyState icon={SearchX} title="Không có tài khoản phù hợp" />}
      {vm.accounts.length > 0 && (
        <motion.ul
          key={vm.page}
          variants={listVariants}
          initial="initial"
          animate="animate"
          aria-label="Danh sách tài khoản"
          aria-busy={vm.refreshing || undefined}
          className={cn('space-y-3 transition-opacity duration-200', vm.refreshing && 'pointer-events-none opacity-60')}
        >
          {vm.accounts.map((account) => (
            <motion.li
              key={account.id}
              variants={itemVariants}
              className={wide ? 'flex items-start justify-between gap-4 rounded-2xl border bg-card p-5 shadow-sm' : 'space-y-3 rounded-2xl border bg-card p-4 shadow-sm'}
            >
              <AccountSummary account={account} />
              <AccountActions account={account} vm={vm} onDetail={() => vm.openDetail(account)} />
            </motion.li>
          ))}
        </motion.ul>
      )}
      {!vm.error && (
        <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} className="mt-5" />
      )}

      <Sheet open={vm.openedId !== null} onOpenChange={(open) => !open && vm.closeDetail()}>
        <SheetContent title={vm.detail?.fullName ?? 'Thông tin tài khoản'}>
          {vm.detailLoading && <Skeleton role="status" aria-label="Đang tải thông tin tài khoản" className="m-5 h-64 rounded-2xl" />}
          {vm.detailError && <ErrorState error={vm.detailError} onRetry={vm.retryDetail} className="m-5" />}
          {vm.detail && <AccountDetail account={vm.detail} vm={vm} />}
        </SheetContent>
      </Sheet>

      <ReasonDialog
        open={vm.dialog !== null && vm.dialog.mode !== 'SEND_PASSWORD_RESET'}
        onOpenChange={(open) => !open && vm.closeDialog()}
        title={transitionMode === 'LOCK' ? 'Khóa tài khoản' : 'Mở khóa tài khoản'}
        description={
          transitionMode === 'LOCK'
            ? `${shown?.account.email ?? ''} bị đăng xuất ngay và không đăng nhập được tới khi mở khóa. Lý do được ghi nhật ký.`
            : `${shown?.account.email ?? ''} đăng nhập lại được ngay. Lý do được ghi nhật ký.`
        }
        confirmLabel={transitionMode === 'LOCK' ? 'Khóa' : 'Mở khóa'}
        confirmVariant={transitionMode === 'LOCK' ? 'destructive' : 'primary'}
        pending={vm.pending}
        onConfirm={vm.confirmTransition}
      />
      <ConfirmDialog
        open={vm.dialog?.mode === 'SEND_PASSWORD_RESET'}
        onOpenChange={(open) => !open && vm.closeDialog()}
        title="Gửi liên kết đặt mật khẩu"
        description={`Hệ thống gửi thư có liên kết đặt lại mật khẩu tới ${shown?.account.email ?? ''}. Mật khẩu hiện tại vẫn dùng được tới khi người dùng đặt mật khẩu mới.`}
        confirmLabel="Gửi"
        pending={vm.pending}
        onConfirm={vm.confirmReset}
      />
    </div>
  )
}
