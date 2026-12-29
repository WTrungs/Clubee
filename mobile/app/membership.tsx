import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useRouter } from 'expo-router'
import { AlertTriangle, Building2, Clock, LogOut, PauseCircle, PlayCircle, Undo2 } from 'lucide-react-native'
import { useCallback, useState } from 'react'
import { Text, View } from 'react-native'
import { blockingError } from '@/api/apiError'
import { memberStatusDisplay } from '@/features/account/viewModel/memberStatus'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { memberRepository } from '@/features/member/model/memberRepository'
import type { ResignBlocker } from '@/features/member/model/memberTypes'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { useSaveError } from '@/shared/hooks/useSaveError'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ConfirmDialog, ReasonDialog } from '@/shared/ui/Dialogs'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState, ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'

const BLOCKER_LABEL: Record<ResignBlocker['kind'], string> = {
  POSITION: 'Chức vụ đang giữ',
  TASK: 'Công việc chưa hoàn thành',
  TASK_REVIEW: 'Công việc chờ nghiệm thu',
  APPOINTMENT: 'Kết quả bầu nhiệm kỳ mới',
  ADVANCE: 'Tạm ứng chưa quyết toán',
  ASSET_LOAN: 'Tài sản đang mượn chưa trả',
}

/** FR-MEM-07 & BR-MEM-03: Xem tư cách thành viên, xin tạm nghỉ / rút đơn / quay lại, xin rời CLB (chặn và liệt kê tồn đọng). */
export default function MembershipScreen() {
  const { activeClub, refreshSession } = useSession()
  const { colors } = useAppTheme()
  const router = useRouter()
  const toast = useToast()
  const queryClient = useQueryClient()

  const [leaveOpen, setLeaveOpen] = useState(false)
  const [resignOpen, setResignOpen] = useState(false)
  const [returnOpen, setReturnOpen] = useState(false)

  const clubId = activeClub?.clubId ?? ''
  const awaitingApproval = activeClub?.memberStatus === 'PENDING'

  const memQuery = useQuery({
    queryKey: ['member', 'myMembership', clubId],
    queryFn: () => memberRepository.myMembership(clubId),
    enabled: clubId !== '' && !awaitingApproval,
  })

  const refreshAll = useCallback(async () => {
    await queryClient.invalidateQueries({ queryKey: ['member', 'myMembership', clubId] })
    await refreshSession()
  }, [queryClient, clubId, refreshSession])
  const reloadAfterConflict = useCallback(async () => {
    await refreshAll()
    // Tư cách vừa đổi ở nơi khác: đóng hộp để người dùng xem lại trước khi xác nhận lần nữa.
    setLeaveOpen(false)
    setReturnOpen(false)
    setResignOpen(false)
  }, [refreshAll])
  const onSaveError = useSaveError(reloadAfterConflict)

  const requestLeave = useMutation({
    mutationFn: (reason: string) => memberRepository.requestLeave(clubId, reason),
    onSuccess: async () => {
      setLeaveOpen(false)
      await refreshAll()
      toast.success('Đã gửi đơn xin tạm nghỉ. Ban chủ nhiệm sẽ xem xét.')
    },
    onError: onSaveError,
  })

  const withdrawLeave = useMutation({
    mutationFn: () => {
      const req = memQuery.data?.leaveRequest
      return memberRepository.withdrawLeave(clubId, req?.id ?? '', req?.version ?? 1)
    },
    onSuccess: async () => {
      await refreshAll()
      toast.success('Đã rút đơn xin tạm nghỉ.')
    },
    onError: onSaveError,
  })

  const returnActive = useMutation({
    mutationFn: () => memberRepository.transitionMine(clubId, { action: 'RETURN', version: memQuery.data?.version ?? 1 }),
    onSuccess: async () => {
      setReturnOpen(false)
      await refreshAll()
      toast.success('Chào mừng bạn quay lại sinh hoạt Chính thức!')
    },
    onError: onSaveError,
  })

  const resign = useMutation({
    mutationFn: (reason: string) =>
      memberRepository.transitionMine(clubId, { action: 'RESIGN', reason, version: memQuery.data?.version ?? 1 }),
    onSuccess: async () => {
      setResignOpen(false)
      toast.success(`Bạn đã rời ${activeClub?.clubName}. Lịch sử tham gia của bạn vẫn được giữ nguyên.`)
      // Rời màn hình trước rồi mới tải lại, để không hỏi tiếp tư cách ở CLB vừa rời.
      router.replace('/(tabs)')
      await refreshSession()
      for (const queryKey of [['member'], ['clubs', 'directory'], ['notifications']]) {
        void queryClient.invalidateQueries({ queryKey })
      }
    },
    onError: onSaveError,
  })

  if (!activeClub) {
    return (
      <ScreenContainer edges={['bottom', 'left', 'right']}>
        <EmptyState
          icon={Building2}
          title="Chưa chọn CLB"
          description="Hãy chọn một CLB bạn đang tham gia để xem tư cách thành viên."
          action={<Button onPress={() => router.push('/join-club')}>Tìm CLB</Button>}
        />
      </ScreenContainer>
    )
  }

  if (awaitingApproval) {
    return (
      <ScreenContainer edges={['bottom', 'left', 'right']} onRefresh={() => void refreshSession()}>
        <EmptyState
          icon={Clock}
          title="Yêu cầu gia nhập đang chờ duyệt"
          description={`Ban chủ nhiệm ${activeClub.clubName} sẽ xem lời giới thiệu và gửi thông báo khi có kết quả.`}
          action={<Button variant="outline" onPress={() => void refreshSession()}>Kiểm tra lại</Button>}
        />
      </ScreenContainer>
    )
  }

  const data = memQuery.data
  const statusInfo = data ? memberStatusDisplay[data.status] : null

  return (
    <ScreenContainer
      edges={['bottom', 'left', 'right']}
      refreshing={memQuery.isRefetching}
      onRefresh={() => void memQuery.refetch()}
    >
      {memQuery.isPending ? (
        <LoadingBlock label="Đang tải tư cách thành viên…" />
      ) : blockingError(memQuery) || !data || !statusInfo ? (
        <ErrorState error={memQuery.error} onRetry={() => void memQuery.refetch()} />
      ) : (
        <View className="gap-4 pb-6">
          <Card className="gap-3">
            <View className="flex-row items-center justify-between gap-2">
              <Text className="font-bold text-base flex-1" style={{ color: colors.foreground }}>
                {activeClub.clubName}
              </Text>
              <Badge label={statusInfo.label} tone={statusInfo.tone} />
            </View>
            <View className="gap-1">
              <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
                Ban chuyên môn: <Text className="font-semibold" style={{ color: colors.foreground }}>{data.department?.name ?? 'Chưa phân ban'}</Text>
              </Text>
              {data.joinedOn && (
                <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
                  Ngày gia nhập: <Text className="font-semibold" style={{ color: colors.foreground }}>{formatDate(data.joinedOn)}</Text>
                </Text>
              )}
            </View>
          </Card>

          {/* Mục Xin tạm nghỉ / Quay lại */}
          <Card className="gap-3">
            <Text className="font-bold text-base" style={{ color: colors.foreground }}>
              Tạm nghỉ sinh hoạt
            </Text>
            <Text className="font-sans text-xs leading-5" style={{ color: colors.mutedForeground }}>
              Khi tạm nghỉ, lịch sử của bạn được giữ nguyên, không bị tính sĩ số điểm danh và có thể quay lại Chính thức bất cứ lúc nào.
            </Text>

            {data.leaveBlockers.length > 0 && (
              <View className="rounded-xl p-3 gap-1" style={{ backgroundColor: colors.status.warning.bg }}>
                {data.leaveBlockers.map((reason) => (
                  <Text key={reason} className="font-medium text-xs" style={{ color: colors.status.warning.fg }}>
                    {reason}
                  </Text>
                ))}
              </View>
            )}

            {data.leaveRequest && data.leaveRequest.status === 'PENDING' && (
              <View className="rounded-xl p-3 gap-2" style={{ backgroundColor: colors.muted }}>
                <Badge label="Đơn xin tạm nghỉ đang chờ BCN duyệt" tone="warning" />
                <Text className="font-sans text-sm" style={{ color: colors.foreground }}>
                  Lý do: {data.leaveRequest.reason}
                </Text>
                <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
                  Gửi lúc {formatDateTime(data.leaveRequest.createdAt)}
                </Text>
                {data.allowedActions.includes('WITHDRAW_LEAVE_REQUEST') && (
                  <Button
                    size="sm"
                    variant="outline"
                    loading={withdrawLeave.isPending}
                    leftIcon={<Undo2 size={15} color={colors.foreground} />}
                    onPress={() => withdrawLeave.mutate()}
                  >
                    Rút đơn xin tạm nghỉ
                  </Button>
                )}
              </View>
            )}

            {data.leaveRequest?.status === 'REJECTED' && data.status === 'ACTIVE' && (
              <View className="rounded-xl p-3 gap-2" style={{ backgroundColor: colors.muted }}>
                <Badge label="Đơn xin tạm nghỉ gần nhất bị từ chối" tone="danger" />
                {data.leaveRequest.decisionNote && (
                  <Text className="font-sans text-sm" style={{ color: colors.foreground }}>
                    Lý do từ chối: {data.leaveRequest.decisionNote}
                  </Text>
                )}
                {data.leaveRequest.decidedAt && (
                  <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
                    {data.leaveRequest.decidedBy ? `${data.leaveRequest.decidedBy.fullName}, ` : ''}
                    {formatDateTime(data.leaveRequest.decidedAt)}
                  </Text>
                )}
              </View>
            )}

            {data.allowedActions.includes('REQUEST_LEAVE') && (
              <Button
                variant="outline"
                disabled={data.leaveBlockers.length > 0}
                leftIcon={<PauseCircle size={17} color={colors.foreground} />}
                onPress={() => setLeaveOpen(true)}
              >
                Gửi đơn xin tạm nghỉ
              </Button>
            )}

            {data.allowedActions.includes('RETURN') && (
              <Button
                leftIcon={<PlayCircle size={17} color={colors.primaryForeground} />}
                onPress={() => setReturnOpen(true)}
              >
                Quay lại hoạt động Chính thức
              </Button>
            )}
          </Card>

          {/* Mục Tự xin rời CLB + Tồn đọng chặn (BR-MEM-03) */}
          <Card className="gap-3">
            <Text className="font-bold text-base" style={{ color: colors.foreground }}>
              Rời câu lạc bộ
            </Text>
            <Text className="font-sans text-xs leading-5" style={{ color: colors.mutedForeground }}>
              Bạn chỉ có thể tự xin rời khi đã hoàn tất bàn giao chức vụ, công việc, tạm ứng và tài sản đang mượn.
            </Text>

            {data.resignBlockers.length > 0 ? (
              <View className="rounded-xl p-3.5 gap-2" style={{ backgroundColor: colors.status.danger.bg }}>
                <View className="flex-row items-center gap-2">
                  <AlertTriangle size={17} color={colors.status.danger.fg} />
                  <Text className="font-bold text-xs flex-1" style={{ color: colors.status.danger.fg }}>
                    Chưa thể tự xin rời ({data.resignBlockers.length} khoản còn tồn đọng)
                  </Text>
                </View>
                {data.resignBlockers.map((b) => (
                  <View key={`${b.kind}-${b.refId}`}>
                    <Text className="font-semibold text-xs" style={{ color: colors.status.danger.fg }}>
                      {BLOCKER_LABEL[b.kind]}
                    </Text>
                    <Text className="font-sans text-xs" style={{ color: colors.status.danger.fg }}>
                      {b.title}
                    </Text>
                  </View>
                ))}
              </View>
            ) : data.allowedActions.includes('RESIGN') ? (
              <Button
                variant="destructive"
                leftIcon={<LogOut size={16} color={colors.destructiveForeground} />}
                onPress={() => setResignOpen(true)}
              >
                {`Xin rời ${activeClub.shortName}`}
              </Button>
            ) : null}
          </Card>
        </View>
      )}

      <ReasonDialog
        open={leaveOpen}
        onClose={() => setLeaveOpen(false)}
        title="Xin tạm nghỉ sinh hoạt"
        description="Ban chủ nhiệm sẽ nhận lý do và duyệt yêu cầu tạm nghỉ của bạn."
        confirmLabel="Gửi yêu cầu"
        pending={requestLeave.isPending}
        onConfirm={(reason) => requestLeave.mutate(reason)}
      />

      <ReasonDialog
        open={resignOpen}
        onClose={() => setResignOpen(false)}
        title={`Xác nhận rời ${activeClub.clubName}`}
        description="Tư cách thành viên sẽ chuyển sang Đã rời ngay lập tức. Tài khoản và lịch sử tham gia của bạn vẫn được giữ lại."
        confirmLabel="Xác nhận rời CLB"
        confirmVariant="destructive"
        pending={resign.isPending}
        onConfirm={(reason) => resign.mutate(reason)}
      />

      <ConfirmDialog
        open={returnOpen}
        onClose={() => setReturnOpen(false)}
        title="Quay lại sinh hoạt Chính thức?"
        description="Bạn sẽ chuyển từ Tạm nghỉ về Chính thức ngay lập tức mà không cần gia nhập lại."
        confirmLabel="Quay lại ngay"
        pending={returnActive.isPending}
        onConfirm={() => returnActive.mutate()}
      />
    </ScreenContainer>
  )
}
