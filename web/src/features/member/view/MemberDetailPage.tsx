import { ArrowRight, ArrowRightLeft, History, Inbox, LogOut, Mail, NotebookPen, PencilLine, Phone } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { MemberPositions } from '@/features/org/view/MemberPositions'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { useGoBack } from '@/shared/hooks/useReturnNavigation'
import { Avatar } from '@/shared/ui/Avatar'
import { BackButton } from '@/shared/ui/BackButton'
import { Button } from '@/shared/ui/Button'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { PageHeader } from '@/shared/ui/PageHeader'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import type { MemberDetail } from '../model/memberTypes'
import { describeInfoChange, exitKindLabel, memberActionDisplay, memberStatusDisplay, memberSubtitle, stintRange } from '../viewModel/memberDisplay'
import { backlogPath, membersPath } from '../viewModel/memberPaths'
import { useMemberDetailViewModel } from '../viewModel/useMemberDetailViewModel'
import { MemberInfoSheet } from './MemberInfoSheet'
import { MemberStatusBadge } from './MemberTable'
import { PastMemberships } from './PastMemberships'
import { TransferDepartmentDialog } from './TransferDepartmentDialog'

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="space-y-1">
      <dt className="text-xs font-semibold text-muted-foreground">{label}</dt>
      <dd className="text-sm">{children}</dd>
    </div>
  )
}

function Section({ title, icon: Icon, children }: { title: string; icon: typeof History; children: ReactNode }) {
  return (
    <section aria-label={title} className="space-y-3 rounded-2xl border bg-card p-4 sm:p-5">
      <h2 className="flex items-center gap-2 text-sm font-bold">
        <Icon aria-hidden className="size-4 text-muted-foreground" />
        {title}
      </h2>
      {children}
    </section>
  )
}

function MembershipFacts({ member }: { member: MemberDetail }) {
  return (
    <section aria-label="Tư cách thành viên" className="space-y-4 rounded-2xl border bg-card p-4 sm:p-5">
      <h2 className="text-sm font-bold">Tư cách thành viên</h2>
      <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <Field label="Trạng thái">
          <MemberStatusBadge status={member.status} />
        </Field>
        <Field label="Ban chính">{member.department?.name ?? 'Chưa có ban'}</Field>
        <Field label="Ngày gia nhập">{member.joinedOn ? formatDate(member.joinedOn) : '—'}</Field>
        {member.leftOn && <Field label="Ngày rời">{formatDate(member.leftOn)}</Field>}
        {member.exitKind && (
          <>
            <Field label="Hình thức">{exitKindLabel[member.exitKind]}</Field>
            {member.leaveReason && (
              <div className="sm:col-span-2">
                <Field label="Lý do rời">{member.leaveReason}</Field>
              </div>
            )}
          </>
        )}
      </dl>
    </section>
  )
}

function MainColumn({ member, onOpenBacklog }: { member: MemberDetail; onOpenBacklog?: () => void }) {
  return (
    <div className="min-w-0 space-y-5">
      <MembershipFacts member={member} />

      {member.status !== 'LEFT' && (
        <div className="rounded-2xl border bg-card p-4 sm:p-5">
          <MemberPositions userId={member.person.id} fullName={member.person.fullName} canAssign={member.allowedActions.includes('ASSIGN_POSITION')} />
        </div>
      )}

      {(member.contact || member.studentId) && (
        <Section title="Liên hệ" icon={Mail}>
          <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            {member.contact && (
              <>
                <Field label="Email">
                  <span className="break-all">{member.contact.email}</span>
                </Field>
                <Field label="Số điện thoại">
                  <span className="inline-flex items-center gap-1.5">
                    <Phone aria-hidden className="size-3.5 text-muted-foreground" />
                    {member.contact.phone ?? '—'}
                  </span>
                </Field>
              </>
            )}
            {member.studentId && <Field label="MSSV">{member.studentId}</Field>}
            {member.className && (
              <Field label="Khoa, lớp">
                {member.facultyName} - {member.className}
              </Field>
            )}
          </dl>
        </Section>
      )}

      {member.backlogCount !== null && member.backlogCount > 0 && (
        <div className="space-y-2 rounded-xl bg-status-warning-soft p-3 text-sm text-status-warning">
          <p className="flex items-start gap-2">
            <Inbox aria-hidden className="mt-0.5 size-4 shrink-0" />
            {member.backlogCount} mục tồn đọng (công việc, việc chờ nghiệm thu, chức vụ) đang chờ ban chủ nhiệm gán lại.
          </p>
          {onOpenBacklog && (
            <Button variant="outline" size="sm" onClick={onOpenBacklog}>
              Xử lý tồn đọng
            </Button>
          )}
        </div>
      )}

      {member.infoHistory !== null && (
        <Section title="Ghi chú nội bộ (chỉ ban chủ nhiệm xem được)" icon={NotebookPen}>
          {member.internalNote ? <p className="text-sm whitespace-pre-line">{member.internalNote}</p> : <p className="text-sm text-muted-foreground">Chưa có ghi chú.</p>}
        </Section>
      )}
    </div>
  )
}

function HistoryColumn({ member }: { member: MemberDetail }) {
  const hasStatus = member.history !== null && member.history.length > 0
  const hasDepartments = member.departmentHistory !== null && member.departmentHistory.length > 1
  const hasInfo = member.infoHistory !== null && member.infoHistory.length > 0
  const hasPast = member.pastMemberships !== null && member.pastMemberships.length > 0
  if (!hasStatus && !hasDepartments && !hasInfo && !hasPast) return null
  return (
    <div className="min-w-0 space-y-5">
      {hasStatus && (
        <Section title="Lịch sử trạng thái" icon={History}>
          <ol className="space-y-3 border-l pl-4">
            {member.history?.map((change) => (
              <li key={`${change.at}-${change.toStatus}`} className="space-y-0.5">
                <p className="flex flex-wrap items-center gap-1.5 text-sm font-semibold">
                  {change.fromStatus ? memberStatusDisplay[change.fromStatus].label : change.toStatus === 'PENDING' ? 'Gửi yêu cầu' : 'Lập CLB'}
                  <ArrowRight aria-hidden className="size-3.5 text-muted-foreground" />
                  {memberStatusDisplay[change.toStatus].label}
                </p>
                <p className="text-xs text-muted-foreground">
                  {formatDateTime(change.at)} - {change.actor.fullName}
                </p>
                {change.reason && <p className="text-sm">{change.reason}</p>}
              </li>
            ))}
          </ol>
        </Section>
      )}

      {hasDepartments && (
        <Section title="Lịch sử ban chính" icon={ArrowRightLeft}>
          <ol className="space-y-2 border-l pl-4">
            {member.departmentHistory?.map((stint) => (
              <li key={`${stint.department.id}-${stint.fromOn}`} className="space-y-0.5">
                <p className="text-sm font-semibold">Ban {stint.department.name}</p>
                <p className="text-xs text-muted-foreground">
                  {stintRange(stint)}
                  {stint.changedBy && ` - ${stint.changedBy.fullName}`}
                </p>
              </li>
            ))}
          </ol>
        </Section>
      )}

      {hasInfo && (
        <Section title="Lịch sử chỉnh sửa thông tin" icon={PencilLine}>
          <ol className="space-y-3 border-l pl-4">
            {member.infoHistory?.map((change) => {
              const shown = describeInfoChange(change)
              return (
                <li key={`${change.at}-${change.field}`} className="space-y-0.5">
                  <p className="text-sm font-semibold">{shown.label}</p>
                  <p className="flex flex-wrap items-center gap-1.5 text-sm break-words">
                    <span className="line-clamp-2 text-muted-foreground">{shown.from}</span>
                    <ArrowRight aria-hidden className="size-3.5 shrink-0 text-muted-foreground" />
                    <span className="sr-only">thành</span>
                    <span className="line-clamp-2">{shown.to}</span>
                  </p>
                  <p className="text-xs text-muted-foreground">
                    {formatDateTime(change.at)} - {change.actor.fullName}
                  </p>
                </li>
              )
            })}
          </ol>
        </Section>
      )}

      {hasPast && member.pastMemberships && (
        <Section title="Các lần sinh hoạt trước" icon={LogOut}>
          <PastMemberships items={member.pastMemberships} />
        </Section>
      )}
    </div>
  )
}

/** Chi tiết thành viên; trường riêng tư chỉ có khi máy chủ trả về (SRS 3.5). Chuyển trạng thái theo ST-MEM (FR-MEM-06, 08). */
export function MemberDetailPage() {
  const { clubId, club } = useCurrentClub()
  const { membershipId = '' } = useParams()
  const navigate = useNavigate()
  const vm = useMemberDetailViewModel(membershipId)
  const member = vm.member
  const goBack = useGoBack(membersPath(clubId))
  const dialogDisplay = vm.dialog ? memberActionDisplay[vm.dialog] : null
  const [panel, setPanel] = useState<{ membershipId: string; kind: 'edit' | 'transfer' } | null>(null)
  if (panel !== null && panel.membershipId !== membershipId) setPanel(null)
  const openPanel = (kind: 'edit' | 'transfer') => setPanel(member ? { membershipId: member.membershipId, kind } : null)
  const panelOpen = (kind: 'edit' | 'transfer') => panel !== null && panel.kind === kind && panel.membershipId === member?.membershipId
  const canEdit = member?.allowedActions.includes('EDIT_INFO') ?? false
  const canTransfer = member?.allowedActions.includes('TRANSFER_DEPARTMENT') ?? false
  const canManage = club.allowedActions.includes('MANAGE_MEMBERS')
  const hasActions = member !== null && (vm.actions.length > 0 || canEdit || canTransfer)

  return (
    <div>
      <BackButton onClick={goBack} disabled={vm.pending} className="mb-3" />
      {vm.loading && (
        <div className="space-y-4" role="status" aria-label="Đang tải thông tin thành viên">
          <Skeleton className="h-14 w-72" />
          <Skeleton className="h-40 w-full rounded-2xl" />
          <Skeleton className="h-40 w-full rounded-2xl" />
        </div>
      )}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {member && (
        <>
          <PageHeader
            eyebrow={club.name}
            className="mb-5"
            title={
              <span className="flex items-center gap-3">
                <Avatar name={member.person.fullName} size="lg" />
                <span className="min-w-0 break-words">{member.person.fullName}</span>
              </span>
            }
            actions={
              hasActions && (
                <div className="flex w-full flex-col gap-2 sm:w-auto sm:flex-row sm:flex-wrap sm:justify-end">
                  {canEdit && (
                    <Button variant="outline" disabled={vm.pending} onClick={() => openPanel('edit')}>
                      <PencilLine aria-hidden />
                      Sửa thông tin
                    </Button>
                  )}
                  {canTransfer && (
                    <Button variant="outline" disabled={vm.pending} onClick={() => openPanel('transfer')}>
                      <ArrowRightLeft aria-hidden />
                      Chuyển ban
                    </Button>
                  )}
                  {vm.actions.map((action) => (
                    <Button key={action} variant={memberActionDisplay[action].variant} disabled={vm.pending} onClick={() => vm.requestAction(action)}>
                      {memberActionDisplay[action].label}
                    </Button>
                  ))}
                </div>
              )
            }
          />
          <p className="-mt-2 mb-5 text-sm font-medium text-muted-foreground">{memberSubtitle(member)}</p>
          <ConflictBanner show={vm.conflict} onReload={vm.reloadAfterConflict} />
          <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,24rem)] lg:items-start">
            <MainColumn member={member} onOpenBacklog={canManage ? () => void navigate(backlogPath(clubId, member.person.id)) : undefined} />
            <HistoryColumn member={member} />
          </div>
        </>
      )}

      <ReasonDialog
        open={dialogDisplay !== null}
        onOpenChange={(open) => !open && vm.closeDialog()}
        title={dialogDisplay?.dialogTitle ?? ''}
        description={dialogDisplay ? `${member?.person.fullName ?? ''}: ${dialogDisplay.dialogDescription}` : undefined}
        confirmLabel={dialogDisplay?.confirmLabel ?? ''}
        confirmVariant={vm.dialog === 'REMOVE' || vm.dialog === 'PUT_ON_LEAVE' ? 'destructive' : 'primary'}
        pending={vm.pending}
        onConfirm={vm.confirm}
      />
      <MemberInfoSheet member={member} open={panelOpen('edit')} onClose={() => setPanel(null)} />
      <TransferDepartmentDialog member={member} open={panelOpen('transfer')} onClose={() => setPanel(null)} />
    </div>
  )
}
