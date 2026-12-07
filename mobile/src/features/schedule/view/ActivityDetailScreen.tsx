import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocalSearchParams } from 'expo-router'
import { useState } from 'react'
import { Text, View } from 'react-native'
import { ApiError, getErrorMessage } from '@/api/apiError'
import { firstRouteParam } from '@/shared/lib/firstRouteParam'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { eventRepository } from '@/features/event/model/eventRepository'
import type { EventDetail } from '@/features/event/model/eventTypes'
import { formatDateTime } from '@/shared/format/formatDate'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ConfirmDialog, ReasonDialog } from '@/shared/ui/Dialogs'
import { FormAlert } from '@/shared/ui/Input'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'
import { scheduleRepository } from '../model/scheduleRepository'
import type { SessionDetail } from '../model/scheduleTypes'

const eventLabels: Record<EventDetail['status'], string> = { DRAFT: 'Dự thảo', PENDING_APPROVAL: 'Chờ duyệt', APPROVED: 'Đã duyệt', REGISTRATION_OPEN: 'Mở đăng ký', ONGOING: 'Đang diễn ra', ENDED: 'Đã kết thúc', SETTLED: 'Đã quyết toán', CLOSED: 'Đã đóng', CANCELLED: 'Đã hủy' }
const absenceLabels = { PENDING: 'Chờ duyệt', APPROVED: 'Đã duyệt', REJECTED: 'Bị từ chối', WITHDRAWN: 'Đã rút' }
const absenceTone = { PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger', WITHDRAWN: 'neutral' } as const

export function ActivityDetailScreen({ kind }: { kind: 'SESSION' | 'EVENT' }) {
  const params = useLocalSearchParams<{ id?: string | string[]; clubId?: string | string[] }>()
  const { user, activeClubId } = useSession()
  const id = firstRouteParam(params.id)
  const clubId = firstRouteParam(params.clubId) || activeClubId

  if (!id || !clubId) {
    return <ScreenContainer edges={['left', 'right', 'bottom']}>
      <ErrorState error={new ApiError(400, { detail: 'Thiếu mã hoạt động hoặc CLB để mở chi tiết.' })} />
    </ScreenContainer>
  }
  return <ActivityContent key={`${kind}-${clubId}-${id}-${user?.id}`} kind={kind} clubId={clubId} id={id} />
}
function ActivityContent({ kind, clubId, id }: { kind: 'SESSION' | 'EVENT'; clubId: string; id: string }) {
  const { user } = useSession(), { colors } = useAppTheme(), toast = useToast(), cache = useQueryClient()
  const [confirm, setConfirm] = useState<'CANCEL' | 'WITHDRAW' | null>(null), [absenceOpen, setAbsenceOpen] = useState(false)
  const key = ['member', 'activity', kind, clubId, id, user?.id]
  const detail = useQuery<EventDetail | SessionDetail>({ queryKey: key, queryFn: () => kind === 'EVENT' ? eventRepository.get(clubId, id) : scheduleRepository.session(clubId, id), enabled: Boolean(clubId && id && user), refetchInterval: 30000 })
  const data = detail.data, session = kind === 'SESSION' ? data as SessionDetail | undefined : undefined, event = kind === 'EVENT' ? data as EventDetail | undefined : undefined
  const reg = data?.myRegistration
  const mutation = useMutation({
    mutationFn: async ({ action, reason }: { action: 'REGISTER' | 'CANCEL' | 'RECONFIRM' | 'ABSENCE' | 'WITHDRAW'; reason?: string }) => {
      if (action === 'REGISTER') return kind === 'EVENT' ? eventRepository.register(clubId, id) : scheduleRepository.register(clubId, id)
      if (action === 'CANCEL' && reg) return kind === 'EVENT' ? eventRepository.cancel(clubId, id, reg.id) : scheduleRepository.cancel(clubId, id, reg.id)
      if (action === 'RECONFIRM' && reg) return eventRepository.reconfirm(clubId, id, reg.id)
      if (action === 'ABSENCE') return scheduleRepository.absence(clubId, id, reason!)
      if (action === 'WITHDRAW' && session?.myAbsenceRequest) return scheduleRepository.withdraw(clubId, id, session.myAbsenceRequest.id, session.myAbsenceRequest.version)
      throw new Error('Thao tác không còn hợp lệ.')
    },
    onSuccess: async (_saved, input) => {
      setConfirm(null); setAbsenceOpen(false)
      await Promise.all([cache.invalidateQueries({ queryKey: key }), cache.invalidateQueries({ queryKey: ['member', 'calendar'] }), cache.invalidateQueries({ queryKey: ['notifications'] })])
      toast.success(input.action === 'REGISTER' ? 'Đã ghi nhận đăng ký. Kiểm tra trạng thái nhận chỗ bên dưới.' : input.action === 'ABSENCE' ? 'Đã gửi đơn xin phép, chờ duyệt.' : input.action === 'RECONFIRM' ? 'Đã xác nhận vẫn tham dự.' : input.action === 'WITHDRAW' ? 'Đã rút đơn xin phép.' : 'Đã hủy đăng ký.')
    },
    onError: (error, input) => {
      toast.error(getErrorMessage(error))
      if (input.action === 'ABSENCE' && (!(error instanceof ApiError) || ![403, 409, 422].includes(error.status))) return
      setConfirm(null)
      setAbsenceOpen(false)
      void cache.invalidateQueries({ queryKey: key })
    },
  })
  const pending = mutation.isPending, cancelled = event?.status === 'CANCELLED' || session?.cancelled
  const cancellationReason = session?.cancellation?.reason ?? event?.cancellationReason
  const canCancel = Boolean(reg?.allowedActions.includes('CANCEL') && Date.parse(reg.cancelDeadline) > Date.now())
  const canRegister = Boolean(data?.allowedActions.includes('REGISTER') && Date.parse(data.registrationDeadline ?? data.startAt) > Date.now())
  const count = event?.confirmedCount ?? session?.seats?.taken ?? 0, waitlist = event?.waitlistCount ?? session?.seats?.waitlist ?? 0
  return <ScreenContainer edges={['left', 'right', 'bottom']} refreshing={detail.isRefetching} onRefresh={() => { void detail.refetch() }}>
    {detail.isPending ? <LoadingBlock /> : detail.error ? <ErrorState error={detail.error} onRetry={() => { void detail.refetch() }} /> : data ? <View className="gap-4 pb-4">
      {cancelled && Boolean(cancellationReason) && <FormAlert message={cancellationReason} />}
      <Card className="gap-3">
        <Badge label={event ? eventLabels[event.status] : cancelled ? 'Đã hủy' : session?.attendanceClosed ? 'Đã chốt điểm danh' : 'Buổi sinh hoạt'} tone={cancelled ? 'danger' : 'info'} />
        <Text className="font-bold text-xl" style={{ color: colors.foreground }}>{event?.name ?? session?.title}</Text>
        <Text className="font-medium text-sm" style={{ color: colors.primary }}>{user?.memberships.find((m) => m.clubId === clubId)?.clubName ?? user?.staffEvents.find((e) => e.clubId === clubId)?.clubName}</Text>
        <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{formatDateTime(data.startAt)} – {formatDateTime(data.endAt)}</Text>
        <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>{data.location ?? 'Trực tuyến'}</Text>
        <Text className="font-sans text-sm leading-6" style={{ color: colors.foreground }}>{data.description}</Text>
        {event?.format === 'ONLINE' && Boolean(event.onlineUrl) && <Text selectable className="font-sans text-sm" style={{ color: colors.primary }}>{event.onlineUrl}</Text>}
      </Card>
      {Boolean(event?.lastScheduleChange) && <Card className="gap-2"><Badge label="Sự kiện đã dời lịch" tone="warning" /><Text className="font-sans text-sm" style={{ color: colors.foreground }}>Lịch cũ: {formatDateTime(event!.lastScheduleChange!.fromStartAt)}{'\n'}Lịch mới: {formatDateTime(event!.lastScheduleChange!.toStartAt)}</Text><Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>{event!.lastScheduleChange!.reason}</Text></Card>}
      <Card className="gap-3">
        <Text className="font-bold text-base" style={{ color: colors.foreground }}>Đăng ký tham dự</Text>
        <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{data.capacity === null ? 'Không giới hạn chỗ' : `${count}/${data.capacity} chỗ đã nhận · ${waitlist} người chờ`}</Text>
        {(event || data.capacity !== null) && <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>Hạn đăng ký: {formatDateTime(data.registrationDeadline ?? data.startAt)}</Text>}
        {reg ? <>
          <Badge label={reg.status === 'CONFIRMED' ? 'Đã nhận chỗ' : reg.status === 'WAITLISTED' ? `Danh sách chờ · vị trí ${reg.waitlistPosition ?? '—'}` : reg.status === 'RECONFIRM_PENDING' ? 'Cần xác nhận lại' : 'Đã hủy'} tone={reg.status === 'CONFIRMED' ? 'success' : 'warning'} />
          <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>Đăng ký lúc {formatDateTime(reg.registeredAt)}</Text>
          {Boolean(reg.promotedAt) && <Text className="font-sans text-xs" style={{ color: colors.primary }}>Được đôn nhận chỗ lúc {formatDateTime(reg.promotedAt!)}</Text>}
          {reg.status === 'RECONFIRM_PENDING' && reg.reconfirmDeadline != null && <Text className="font-medium text-sm" style={{ color: colors.status.warning.fg }}>Xác nhận trước {formatDateTime(reg.reconfirmDeadline)} để giữ chỗ.</Text>}
          {!cancelled && <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{canCancel ? 'Có thể hủy đến' : 'Đã qua hạn hủy'} {formatDateTime(reg.cancelDeadline)}</Text>}
          {reg.allowedActions.includes('RECONFIRM') && Boolean(reg.reconfirmDeadline && Date.parse(reg.reconfirmDeadline) > Date.now()) && <Button loading={pending} onPress={() => mutation.mutate({ action: 'RECONFIRM' })}>Xác nhận vẫn tham dự</Button>}
          {canCancel && <Button variant="outline" disabled={pending} onPress={() => setConfirm('CANCEL')}>Hủy đăng ký</Button>}
        </> : canRegister ? <Button loading={pending} onPress={() => mutation.mutate({ action: 'REGISTER' })}>{data.capacity !== null && count >= data.capacity ? 'Vào danh sách chờ' : 'Đăng ký tham dự'}</Button> : <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>{cancelled ? 'Hoạt động đã hủy.' : session && data.capacity === null ? 'Buổi không giới hạn chỗ; thành viên thuộc đối tượng có thể tham dự trực tiếp.' : 'Hiện không thể đăng ký: hoạt động chưa mở, đã hết hạn hoặc bạn không thuộc đối tượng.'}</Text>}
      </Card>
      {session && (session.myAbsenceRequest || session.allowedActions.includes('REQUEST_ABSENCE')) && <Card className="gap-3">
        <Text className="font-bold text-base" style={{ color: colors.foreground }}>Xin phép vắng</Text>
        {session.myAbsenceRequest && <><Badge label={absenceLabels[session.myAbsenceRequest.status]} tone={absenceTone[session.myAbsenceRequest.status]} /><Text className="font-sans text-sm" style={{ color: colors.foreground }}>{session.myAbsenceRequest.reason}</Text>
          {Boolean(session.myAbsenceRequest.decision) && <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>{session.myAbsenceRequest.decision!.by.fullName} · {formatDateTime(session.myAbsenceRequest.decision!.at)}{session.myAbsenceRequest.decision!.note ? `\n${session.myAbsenceRequest.decision!.note}` : ''}</Text>}
          {session.myAbsenceRequest.allowedActions.includes('WITHDRAW') && <Button variant="outline" disabled={pending} onPress={() => setConfirm('WITHDRAW')}>Rút đơn xin phép</Button>}</>}
        {session.allowedActions.includes('REQUEST_ABSENCE') && Date.parse(session.startAt) > Date.now() && <Button variant="outline" disabled={pending} onPress={() => setAbsenceOpen(true)}>Gửi đơn xin phép vắng</Button>}
      </Card>}
    </View> : null}
    <ConfirmDialog open={confirm !== null} onClose={() => { if (!pending) setConfirm(null) }} title={confirm === 'WITHDRAW' ? 'Rút đơn xin phép?' : 'Hủy đăng ký tham dự?'} description={confirm === 'WITHDRAW' ? 'Sau khi rút đơn, bạn được tính là tham gia buổi bình thường.' : 'Chỗ trống sẽ được chuyển cho người đầu danh sách chờ.'} confirmLabel={confirm === 'WITHDRAW' ? 'Rút đơn' : 'Hủy đăng ký'} confirmVariant="destructive" pending={pending} onConfirm={() => { if (confirm) mutation.mutate({ action: confirm }) }} />
    <ReasonDialog open={absenceOpen} onClose={() => { if (!pending) setAbsenceOpen(false) }} title="Xin phép vắng" description="Gửi trước giờ bắt đầu; chỉ đơn được duyệt mới được tính Vắng có phép." confirmLabel="Gửi đơn" pending={pending} onConfirm={(reason) => mutation.mutate({ action: 'ABSENCE', reason })} />
  </ScreenContainer>
}
