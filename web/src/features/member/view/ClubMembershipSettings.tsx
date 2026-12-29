import { CalendarClock, DoorOpen, KeyRound, PauseCircle, PlayCircle, ShieldCheck, Undo2 } from 'lucide-react'
import { Link } from 'react-router'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import type { MyMembership } from '../model/memberTypes'
import { leaveRequestStatusDisplay } from '../viewModel/memberDisplay'
import { useClubMembershipSettingsViewModel } from '../viewModel/useClubMembershipSettingsViewModel'
import { MemberStatusBadge } from './MemberTable'
import { ResignDialog } from './ResignDialog'

const sectionClass = 'space-y-3 rounded-2xl border bg-card p-4 shadow-sm sm:p-5'

/** Yêu cầu tạm nghỉ gần nhất: đang chờ, hoặc bị từ chối kèm lý do; yêu cầu đã duyệt, đã rút thì không cần nhắc. */
function LeaveRequestNote({ membership }: { membership: MyMembership }) {
  const request = membership.leaveRequest
  if (!request || (request.status !== 'PENDING' && request.status !== 'REJECTED')) return null
  const display = leaveRequestStatusDisplay[request.status]
  return (
    <div className="space-y-1 rounded-xl bg-muted/50 p-3 text-sm">
      <p className="flex flex-wrap items-center gap-2 font-semibold">
        Yêu cầu tạm nghỉ
        <Badge tone={display.tone}>{display.label}</Badge>
      </p>
      <p className="text-muted-foreground">
        Gửi lúc {formatDateTime(request.createdAt)}: {request.reason}
      </p>
      {request.status === 'REJECTED' && request.decisionNote && (
        <p>
          {request.decidedBy?.fullName ?? 'Ban chủ nhiệm'} từ chối: {request.decisionNote}
        </p>
      )}
    </div>
  )
}

export function ClubMembershipSettings({ club }: { club: { id: string; name: string } }) {
  const vm = useClubMembershipSettingsViewModel(club)
  const membership = vm.membership

  if (vm.loading) return <Skeleton role="status" aria-label="Đang tải tư cách thành viên" className="h-72 rounded-2xl" />
  if (vm.error) return <ErrorState error={vm.error} onRetry={vm.refetch} />
  if (!membership) return null
  const leaveBlocked = membership.leaveBlockers.length > 0
  const hasLeaveActions = vm.can('RETURN') || vm.can('REQUEST_LEAVE') || vm.can('WITHDRAW_LEAVE_REQUEST')

  return (
    <div className="space-y-4">
      <section aria-labelledby="club-membership-title" className={sectionClass}>
        <h2 id="club-membership-title" className="text-base font-semibold">
          Tư cách thành viên
        </h2>
        <p className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-muted-foreground">
          <MemberStatusBadge status={membership.status} />
          <span>{membership.department ? `Ban ${membership.department.name}` : 'Chưa có ban'}</span>
          {membership.joinedOn && (
            <span className="inline-flex items-center gap-1">
              <CalendarClock aria-hidden className="size-3.5" />
              Gia nhập {formatDate(membership.joinedOn)}
            </span>
          )}
        </p>
        <LeaveRequestNote membership={membership} />
        {hasLeaveActions && (
          <div className="flex flex-wrap gap-2">
            {vm.can('RETURN') && (
              <Button size="sm" disabled={vm.pending} onClick={() => vm.open('return')}>
                <PlayCircle aria-hidden />
                Quay lại sinh hoạt
              </Button>
            )}
            {vm.can('REQUEST_LEAVE') && (
              <Button size="sm" variant="outline" disabled={vm.pending || leaveBlocked} onClick={() => vm.open('leave')}>
                <PauseCircle aria-hidden />
                Xin tạm nghỉ
              </Button>
            )}
            {vm.can('WITHDRAW_LEAVE_REQUEST') && (
              <Button size="sm" variant="outline" disabled={vm.pending} onClick={() => vm.open('withdraw')}>
                <Undo2 aria-hidden />
                Rút yêu cầu tạm nghỉ
              </Button>
            )}
          </div>
        )}
        {vm.can('REQUEST_LEAVE') && leaveBlocked && <p className="text-sm text-muted-foreground">Chưa xin tạm nghỉ được: {membership.leaveBlockers.join('; ')}.</p>}
      </section>

      <section aria-labelledby="club-permissions-title" className={sectionClass}>
        <h2 id="club-permissions-title" className="text-base font-semibold">
          Quyền
        </h2>
        <p className="text-sm text-muted-foreground">Role bạn đang giữ và các quyền nhỏ đang có hiệu lực ở {club.name}.</p>
        <div className="flex flex-wrap gap-2">
          <Button asChild size="sm" variant="outline">
            <Link to={vm.myPermissionsPath}>
              <KeyRound aria-hidden />
              Xem quyền của tôi
            </Link>
          </Button>
          {vm.managePermissionsPath && (
            <Button asChild size="sm" variant="outline">
              <Link to={vm.managePermissionsPath}>
                <ShieldCheck aria-hidden />
                Quản lý phân quyền
              </Link>
            </Button>
          )}
        </div>
      </section>

      {vm.can('RESIGN') && (
        <section aria-labelledby="club-danger-title" className="space-y-3 rounded-2xl border border-destructive/40 bg-card p-4 shadow-sm sm:p-5">
          <h2 id="club-danger-title" className="text-base font-semibold text-destructive">
            Vùng nguy hiểm
          </h2>
          <p className="text-sm text-muted-foreground">
            Rời CLB thì mọi chức vụ và quyền của bạn ở {club.name} hết hiệu lực ngay. Chỉ rời được khi đã bàn giao hết việc, chức vụ, tạm ứng và tài sản đang mượn.
          </p>
          <Button size="sm" variant="destructive" disabled={vm.pending} onClick={() => vm.open('resign')}>
            <DoorOpen aria-hidden />
            Xin rời CLB
          </Button>
        </section>
      )}

      <ReasonDialog
        open={vm.dialog === 'leave'}
        onOpenChange={(open) => !open && vm.close()}
        title="Xin tạm nghỉ"
        description="Bạn sẽ không sinh hoạt trong thời gian tạm nghỉ. Bạn có thể quay lại bất cứ lúc nào"
        confirmLabel="Gửi yêu cầu"
        pending={vm.pending}
        onConfirm={vm.confirm}
      />
      <ConfirmDialog
        open={vm.dialog === 'withdraw'}
        onOpenChange={(open) => !open && vm.close()}
        title="Rút yêu cầu tạm nghỉ"
        description="Bạn sẽ tiếp tục sinh hoạt bình thường. Bạn có thể gửi lại yêu cầu tạm nghỉ sau"
        confirmLabel="Rút yêu cầu"
        pending={vm.pending}
        onConfirm={() => vm.confirm()}
      />
      <ConfirmDialog
        open={vm.dialog === 'return'}
        onOpenChange={(open) => !open && vm.close()}
        title="Quay lại sinh hoạt"
        description="Bạn sẽ tiếp tục sinh hoạt bình thường"
        confirmLabel="Quay lại"
        pending={vm.pending}
        onConfirm={() => vm.confirm()}
      />
      <ResignDialog
        open={vm.dialog === 'resign'}
        clubName={club.name}
        blockers={membership.resignBlockers}
        checking={vm.checking}
        pending={vm.pending}
        errorMessage={vm.errorMessage}
        onClose={vm.close}
        onConfirm={vm.confirm}
      />
    </div>
  )
}
