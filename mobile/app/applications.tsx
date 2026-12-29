import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CircleCheck, CircleX, ClipboardCheck } from 'lucide-react-native'
import { useState } from 'react'
import { Text, View } from 'react-native'
import { blockingError, isConflict } from '@/api/apiError'
import { sessionQueryKey } from '@/api/queryClient'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { recruitmentRepository } from '@/features/recruitment/model/recruitmentRepository'
import type { MyApplication } from '@/features/recruitment/model/recruitmentTypes'
import { applicationStatusDisplay, choicesText } from '@/features/recruitment/viewModel/recruitmentDisplay'
import { formatDateTime } from '@/shared/format/formatDate'
import { useSaveError } from '@/shared/hooks/useSaveError'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ConfirmDialog } from '@/shared/ui/Dialogs'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState, ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'

/** FR-REC-08: Ứng viên xem kết quả tuyển thành viên và xác nhận Nhận / Từ chối kết quả Trúng tuyển. */
export default function ApplicationsScreen() {
  const { colors } = useAppTheme()
  const toast = useToast()
  const queryClient = useQueryClient()
  const { refreshSession } = useSession()
  const [respondTarget, setRespondTarget] = useState<{ application: MyApplication; decision: 'ACCEPT' | 'DECLINE' } | null>(null)

  const appsQuery = useQuery({
    queryKey: ['recruitment', 'myApplications'],
    queryFn: recruitmentRepository.myApplications,
  })

  const onSaveError = useSaveError(appsQuery.refetch)

  const respond = useMutation({
    mutationFn: ({ application, decision }: { application: MyApplication; decision: 'ACCEPT' | 'DECLINE' }) =>
      recruitmentRepository.respond(application.id, { decision, version: application.version }),
    onSuccess: async (updated, vars) => {
      setRespondTarget(null)
      await queryClient.invalidateQueries({ queryKey: ['recruitment', 'myApplications'] })
      await queryClient.invalidateQueries({ queryKey: sessionQueryKey })
      await refreshSession()
      toast.success(
        vars.decision === 'ACCEPT'
          ? `Chúc mừng! Bạn đã trở thành thành viên ${updated.recruitment.clubName}.`
          : 'Đã ghi nhận từ chối nhận kết quả.',
      )
    },
    onError: async (err) => {
      await onSaveError(err)
      // Hộp xác nhận đang giữ đơn cũ. Đóng lại để người dùng xem kết quả mới trước khi quyết định.
      if (isConflict(err)) setRespondTarget(null)
    },
  })

  const apps = appsQuery.data ?? []

  return (
    <ScreenContainer
      edges={['bottom', 'left', 'right']}
      refreshing={appsQuery.isRefetching}
      onRefresh={() => void appsQuery.refetch()}
    >
      {appsQuery.isPending ? (
        <LoadingBlock label="Đang tải đơn ứng tuyển…" />
      ) : blockingError(appsQuery) ? (
        <ErrorState error={appsQuery.error} onRetry={() => void appsQuery.refetch()} />
      ) : apps.length === 0 ? (
        <EmptyState
          icon={ClipboardCheck}
          title="Chưa có đơn ứng tuyển nào"
          description="Khi bạn nộp đơn ở các đợt tuyển thành viên của CLB, kết quả sẽ hiển thị tại đây để bạn xác nhận."
        />
      ) : (
        <View className="gap-3 pb-6">
          {apps.map((app) => {
            const status = applicationStatusDisplay[app.status]
            return (
              <Card key={app.id} className="gap-2.5">
                <View className="flex-row items-start justify-between gap-2">
                  <View className="flex-1 min-w-0 gap-0.5">
                    <Text className="font-bold text-base" style={{ color: colors.foreground }}>
                      {app.recruitment.name}
                    </Text>
                    <Text className="font-medium text-xs" style={{ color: colors.primary }}>
                      {app.recruitment.clubName}
                    </Text>
                  </View>
                  <Badge label={status.label} tone={status.tone} />
                </View>

                <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
                  <Text className="font-semibold" style={{ color: colors.foreground }}>
                    Nguyện vọng:
                  </Text>{' '}
                  {choicesText(app.choices)}
                </Text>

                {app.outcome?.departmentName && (
                  <View className="rounded-xl p-3" style={{ backgroundColor: colors.muted }}>
                    <Text className="font-semibold text-xs leading-5" style={{ color: colors.foreground }}>
                      {app.outcome.reserveOrder !== null
                        ? `Dự bị ban ${app.outcome.departmentName}, thứ tự ${app.outcome.reserveOrder}.`
                        : `Trúng tuyển ban ${app.outcome.departmentName}${
                            app.status === 'ADMITTED' && app.outcome.respondBy
                              ? `. Xác nhận trước ${formatDateTime(app.outcome.respondBy)}`
                              : ''
                          }.`}
                    </Text>
                  </View>
                )}

                <Text className="font-sans text-[11px]" style={{ color: colors.mutedForeground }}>
                  Nộp lúc {formatDateTime(app.submittedAt)}
                </Text>

                {app.allowedActions.includes('RESPOND') && (
                  <View className="flex-row flex-wrap gap-2 pt-1">
                    <View className="flex-1 min-w-[130px]">
                      <Button
                        size="sm"
                        fullWidth
                        leftIcon={<CircleCheck size={15} color={colors.primaryForeground} />}
                        onPress={() => setRespondTarget({ application: app, decision: 'ACCEPT' })}
                      >
                        Nhận kết quả
                      </Button>
                    </View>
                    <View className="flex-1 min-w-[110px]">
                      <Button
                        size="sm"
                        variant="outline"
                        fullWidth
                        leftIcon={<CircleX size={15} color={colors.foreground} />}
                        onPress={() => setRespondTarget({ application: app, decision: 'DECLINE' })}
                      >
                        Từ chối
                      </Button>
                    </View>
                  </View>
                )}
              </Card>
            )
          })}
        </View>
      )}

      <ConfirmDialog
        open={respondTarget !== null}
        onClose={() => setRespondTarget(null)}
        title={respondTarget?.decision === 'ACCEPT' ? 'Xác nhận nhận kết quả?' : 'Từ chối nhận kết quả?'}
        description={
          respondTarget?.decision === 'ACCEPT'
            ? `Bạn sẽ chính thức gia nhập ${respondTarget.application.recruitment.clubName}, ban ${respondTarget.application.outcome?.departmentName ?? ''}.`
            : `Ban chủ nhiệm có thể gọi người dự bị kế tiếp vào suất ở ban ${respondTarget?.application.outcome?.departmentName ?? ''}. Thao tác không thể hoàn tác.`
        }
        confirmLabel={respondTarget?.decision === 'ACCEPT' ? 'Nhận kết quả' : 'Từ chối'}
        confirmVariant={respondTarget?.decision === 'ACCEPT' ? 'primary' : 'destructive'}
        pending={respond.isPending}
        onConfirm={() => respondTarget && respond.mutate(respondTarget)}
      />
    </ScreenContainer>
  )
}
