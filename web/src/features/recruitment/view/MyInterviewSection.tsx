import { CalendarClock, CalendarX2, MapPin } from 'lucide-react'
import { formatTimeRange } from '@/shared/format/formatDate'
import { cn } from '@/shared/lib/cn'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import type { InterviewSlotOption, MyApplication } from '../model/recruitmentTypes'
import { useMyInterviewViewModel } from '../viewModel/useInterviewViewModels'

function slotState(slot: InterviewSlotOption): { label: string; tone: 'success' | 'warning' | 'neutral' | 'info' } {
  if (slot.mine) return { label: 'Ca của bạn', tone: 'info' }
  if (slot.started) return { label: 'Đã bắt đầu', tone: 'neutral' }
  if (slot.full) return { label: 'Đủ chỗ', tone: 'warning' }
  return { label: `Còn ${slot.seatsLeft} chỗ`, tone: 'success' }
}

/** FR-REC-05: ứng viên chọn, đổi hoặc bỏ ca phỏng vấn của vòng đơn đang xét; ca đủ chỗ bị khóa. */
export function MyInterviewSection({ recruitmentId, application }: { recruitmentId: string; application: MyApplication }) {
  const vm = useMyInterviewViewModel(recruitmentId, application)
  if (!vm.shown) return null
  const interview = vm.interview
  return (
    <section aria-label="Ca phỏng vấn" className="space-y-3 rounded-2xl border bg-card p-5 shadow-sm">
      <div>
        <h2 className="text-base font-bold">Ca phỏng vấn{interview?.round ? ` - vòng ${interview.round.name}` : ''}</h2>
        <p className="text-sm text-muted-foreground">Chọn một ca; đổi hoặc bỏ được tới giờ bắt đầu ca.</p>
      </div>
      {vm.loading ? (
        <Skeleton role="status" aria-label="Đang tải ca phỏng vấn" className="h-24 rounded-xl" />
      ) : vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.refetch} />
      ) : interview ? (
        <>
          {interview.booking && (
            <div className="flex flex-col gap-2 rounded-xl bg-primary/5 p-3 sm:flex-row sm:items-center sm:justify-between">
              <p className="text-sm">
                <span className="font-semibold">Ca đã chọn:</span> {formatTimeRange(interview.booking.startsAt, interview.booking.endsAt)} - {interview.booking.location}
              </p>
              {interview.canChange && (
                <Button size="sm" variant="ghost" className="self-start sm:self-auto" onClick={vm.cancel} loading={vm.cancelPending} disabled={vm.pending}>
                  <CalendarX2 aria-hidden />
                  Bỏ chọn
                </Button>
              )}
            </div>
          )}
          {interview.blocker && <p className="rounded-xl bg-muted p-3 text-sm">{interview.blocker}</p>}
          {interview.slots.length === 0 ? (
            <p className="text-sm text-muted-foreground">Vòng này chưa có ca nào. CLB sẽ báo khi có ca.</p>
          ) : (
            <ul aria-label="Các ca" className="space-y-2">
              {interview.slots.map((slot) => {
                const state = slotState(slot)
                const time = formatTimeRange(slot.startsAt, slot.endsAt)
                const locked = slot.full || slot.started || !interview.canChange
                return (
                  <li key={slot.id} className={cn('flex flex-col gap-3 rounded-xl border p-3 sm:flex-row sm:items-center sm:justify-between', slot.mine && 'border-primary')}>
                    <div className="min-w-0 space-y-1">
                      <p className="flex items-center gap-1.5 text-sm font-semibold">
                        <CalendarClock aria-hidden className="size-4 shrink-0 text-muted-foreground" />
                        {time}
                      </p>
                      <p className="flex items-center gap-1.5 text-sm text-muted-foreground [overflow-wrap:anywhere]">
                        <MapPin aria-hidden className="size-4 shrink-0" />
                        {slot.location}
                      </p>
                    </div>
                    <div className="flex shrink-0 items-center gap-2">
                      <Badge tone={state.tone}>{state.label}</Badge>
                      {!slot.mine && (
                        <Button size="sm" variant={interview.booking ? 'outline' : 'primary'} disabled={locked || vm.pending} loading={vm.bookingSlotId === slot.id} onClick={() => vm.book(slot.id)} aria-label={`${interview.booking ? 'Đổi sang' : 'Chọn'} ca ${time}`}>
                          {interview.booking ? 'Đổi sang ca này' : 'Chọn ca'}
                        </Button>
                      )}
                    </div>
                  </li>
                )
              })}
            </ul>
          )}
        </>
      ) : null}
    </section>
  )
}
