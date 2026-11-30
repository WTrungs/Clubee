import { CalendarClock, MapPin, Pencil, Plus, XCircle } from 'lucide-react'
import { cn } from '@/shared/lib/cn'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { FilterChip } from '@/shared/ui/ListControls'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { InterviewSlot, RecruitmentDetail } from '../model/recruitmentTypes'
import { slotSeatsText, useInterviewSlotsViewModel, type InterviewSlotsViewModel } from '../viewModel/useInterviewViewModels'
import { InterviewSlotSheet } from './InterviewSlotSheet'

function SlotCard({ slot, vm }: { slot: InterviewSlot; vm: InterviewSlotsViewModel }) {
  const cancelled = slot.status === 'CANCELLED'
  const full = !cancelled && slot.booked >= slot.capacity
  const time = vm.timeText(slot)
  return (
    <li className={cn('space-y-3 p-4', cancelled && 'opacity-70')}>
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0 space-y-1">
          <p className="flex items-center gap-1.5 font-semibold">
            <CalendarClock aria-hidden className="size-4 shrink-0 text-muted-foreground" />
            {time}
          </p>
          <p className="flex items-center gap-1.5 text-sm text-muted-foreground [overflow-wrap:anywhere]">
            <MapPin aria-hidden className="size-4 shrink-0" />
            {slot.location}
          </p>
        </div>
        <Badge tone={cancelled ? 'neutral' : full ? 'warning' : 'success'}>{slotSeatsText(slot)}</Badge>
      </div>
      <p className="text-sm">
        <span className="font-semibold">Giám khảo:</span> {slot.judges.length > 0 ? slot.judges.map((judge) => judge.fullName).join(', ') : 'Chưa phân'}
      </p>
      {slot.bookings.length > 0 && (
        <ul aria-label={`Ứng viên ca ${time}`} className="flex flex-wrap gap-2">
          {slot.bookings.map((booking) => (
            <li key={booking.applicationId}>
              <Badge tone="neutral">{booking.applicant.fullName}</Badge>
            </li>
          ))}
        </ul>
      )}
      {slot.allowedActions.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {slot.allowedActions.includes('EDIT') && (
            <Button size="sm" variant="outline" onClick={() => vm.openEdit(slot)} aria-label={`Sửa ca ${time}`}>
              <Pencil aria-hidden />
              Sửa
            </Button>
          )}
          {slot.allowedActions.includes('CANCEL') && (
            <Button size="sm" variant="outline" onClick={() => vm.askCancel(slot)} aria-label={`Hủy ca ${time}`}>
              <XCircle aria-hidden />
              Hủy ca
            </Button>
          )}
        </div>
      )}
    </li>
  )
}

/** FR-REC-05: ca phỏng vấn theo vòng; ban chủ nhiệm thấy ai đã chọn ca nào. */
export function InterviewSlotsPanel({ clubId, recruitment, active }: { clubId: string; recruitment: RecruitmentDetail; active: boolean }) {
  const vm = useInterviewSlotsViewModel(clubId, recruitment, active)
  const editing = vm.formTarget !== 'new' ? vm.formTarget : null
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div role="group" aria-label="Chọn vòng" className="flex flex-wrap gap-2">
          {vm.rounds.map((round) => (
            <FilterChip key={round.id} label={round.label} count={round.count} selected={vm.roundId === round.id} onToggle={() => vm.setRoundId(round.id)} />
          ))}
        </div>
        {vm.canManage && (
          <Button onClick={vm.openCreate}>
            <Plus aria-hidden />
            Thêm ca
          </Button>
        )}
      </div>
      {!vm.canManage && <p className="text-sm text-muted-foreground">Đợt tuyển đã chốt kết quả nên không đổi ca được nữa.</p>}
      {vm.loading ? (
        <Skeleton role="status" aria-label="Đang tải ca phỏng vấn" className="h-40 rounded-2xl" />
      ) : vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.refetch} />
      ) : vm.rows.length === 0 ? (
        <EmptyState icon={CalendarClock} title={`Vòng ${vm.roundName} chưa có ca phỏng vấn`} description={vm.canManage ? 'Thêm ca để ứng viên ở vòng này tự chọn giờ.' : undefined} />
      ) : (
        <ul aria-label="Ca phỏng vấn" className="divide-y rounded-2xl border bg-card shadow-sm">
          {vm.rows.map((slot) => (
            <SlotCard key={slot.id} slot={slot} vm={vm} />
          ))}
        </ul>
      )}
      {vm.canManage && (
        <InterviewSlotSheet clubId={clubId} recruitment={recruitment} roundId={vm.roundId} roundName={vm.roundName} open={vm.formTarget !== null} editing={editing} onClose={vm.closeForm} />
      )}
      <ConfirmDialog
        open={vm.cancelTarget !== null}
        onOpenChange={(open) => !open && vm.closeCancel()}
        title="Hủy ca phỏng vấn"
        description={
          vm.cancelTarget && vm.cancelTarget.bookings.length > 0
            ? `${vm.cancelTarget.bookings.length} ứng viên đã chọn ca này sẽ được báo để chọn ca khác. Ca đã hủy không mở lại được.`
            : 'Ca đã hủy không mở lại được.'
        }
        confirmLabel="Hủy ca"
        confirmVariant="destructive"
        pending={vm.cancelPending}
        onConfirm={vm.confirmCancel}
      />
    </div>
  )
}
