import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocalSearchParams, useRouter } from 'expo-router'
import { Building2, Link2, Send } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { Text, View } from 'react-native'
import { ApiError, blockingError, getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import { sessionQueryKey } from '@/api/queryClient'
import { memberStatusDisplay } from '@/features/account/viewModel/memberStatus'
import { clubRepository } from '@/features/club/model/clubRepository'
import type { ClubPublicInfo } from '@/features/club/model/clubTypes'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { memberRepository } from '@/features/member/model/memberRepository'
import { currentStatus, invitationMessage, invitationState, rejectionNote } from '@/features/member/viewModel/joinState'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { extractToken } from '@/shared/lib/extractToken'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Avatar } from '@/shared/ui/Avatar'
import { Badge } from '@/shared/ui/Badge'
import { BottomSheet } from '@/shared/ui/BottomSheet'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { FormAlert, FormField, Input } from '@/shared/ui/Input'
import { LoadMoreFooter, SearchInput } from '@/shared/ui/ListControls'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState, ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'

interface JoinTarget {
  club: ClubPublicInfo
  invitationToken?: string
  invitedByName?: string
}

/** FR-MEM-02: Gửi yêu cầu gia nhập CLB (qua danh bạ CLB công khai hoặc mã/liên kết mời). MSSV lấy từ hồ sơ cá nhân. */
export default function JoinClubScreen() {
  const { token: initialToken } = useLocalSearchParams<{ token?: string }>()
  const { colors } = useAppTheme()
  const { user } = useSession()
  const router = useRouter()
  const toast = useToast()
  const queryClient = useQueryClient()

  const [keyword, setKeyword] = useState('')
  const [page, setPage] = useState(0)
  const [inviteCode, setInviteCode] = useState(initialToken ?? '')
  const [target, setTarget] = useState<JoinTarget | null>(null)
  const [intro, setIntro] = useState('')
  const [introError, setIntroError] = useState<string | undefined>()
  const search = useDebouncedValue(keyword.trim())

  const directoryQuery = useQuery({
    queryKey: ['clubs', 'directory', { q: search, page }],
    queryFn: () => clubRepository.directory({ q: search || undefined, page, size: 20 }),
  })

  const lookupInvite = useMutation({
    mutationFn: (link: string) => memberRepository.invitationPreview(extractToken(link)),
    onSuccess: (preview) => {
      if (invitationState(preview) === 'JOIN') {
        openJoinForm({ club: preview.club, invitationToken: preview.token, invitedByName: preview.invitedBy.fullName })
      }
    },
    onError: (err) => toast.error(getErrorMessage(err)),
  })
  const inviteState = lookupInvite.data ? invitationState(lookupInvite.data) : 'JOIN'
  const inviteNotice = inviteState === 'JOIN' ? null : invitationMessage[inviteState]

  useEffect(() => {
    if (initialToken) {
      lookupInvite.mutate(initialToken)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialToken])

  const submitJoin = useMutation({
    mutationFn: () =>
      memberRepository.requestToJoin(target?.club.id ?? '', {
        introduction: intro.trim(),
        invitationToken: target?.invitationToken,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['clubs', 'directory'] })
      void queryClient.invalidateQueries({ queryKey: sessionQueryKey })
      void queryClient.invalidateQueries({ queryKey: ['notifications'] })
      toast.success(`Đã gửi yêu cầu gia nhập ${target?.club.name}. Ban chủ nhiệm sẽ xét duyệt.`)
      setTarget(null)
      lookupInvite.reset()
      setInviteCode('')
    },
  })

  // Hồ sơ thiếu MSSV thì máy chủ từ chối, nên chỉ đường sang hồ sơ thay vì để gõ lời giới thiệu rồi mới báo.
  const needsStudentInfo =
    (target?.club.collectsStudentId === true && user?.studentInfo === null) ||
    (submitJoin.error instanceof ApiError && submitJoin.error.code === 'STUDENT_INFO_MISSING')

  const openJoinForm = (next: JoinTarget) => {
    setTarget(next)
    setIntro('')
    setIntroError(undefined)
    submitJoin.reset()
  }

  const handleConfirmJoin = () => {
    const length = intro.trim().length
    const valid = length >= REASON_MIN && length <= REASON_MAX
    setIntroError(valid ? undefined : `Lời giới thiệu cần từ ${REASON_MIN} đến ${REASON_MAX} ký tự.`)
    if (valid) submitJoin.mutate()
  }

  const clubs = directoryQuery.data?.content ?? []

  return (
    <ScreenContainer
      keyboard
      edges={['bottom', 'left', 'right']}
      refreshing={directoryQuery.isRefetching}
      onRefresh={() => void directoryQuery.refetch()}
    >
      <View className="gap-4 pb-6">
        {/* Nhập mã lời mời (FR-MEM-01/02) */}
        <Card className="gap-3">
          <View className="flex-row items-center gap-2">
            <Link2 size={17} color={colors.primary} />
            <Text className="font-bold text-sm" style={{ color: colors.foreground }}>
              Có lời mời gia nhập?
            </Text>
          </View>
          <View className="flex-row items-center gap-2">
            <View className="flex-1">
              <Input
                placeholder={USE_MOCK ? 'Thử mã: DEMO-INVITE-PHOTO' : 'Dán liên kết hoặc mã mời'}
                autoCapitalize="none"
                autoCorrect={false}
                value={inviteCode}
                onChangeText={setInviteCode}
              />
            </View>
            <Button
              size="md"
              variant="secondary"
              disabled={!inviteCode.trim()}
              loading={lookupInvite.isPending}
              onPress={() => lookupInvite.mutate(inviteCode)}
            >
              Mở
            </Button>
          </View>
          {inviteNotice && (
            <View className="rounded-xl p-3 gap-1" style={{ backgroundColor: colors.status.warning.bg }}>
              <Text className="font-bold text-xs" style={{ color: colors.status.warning.fg }}>
                {lookupInvite.data?.club.name}: {inviteNotice.title}
              </Text>
              <Text className="font-sans text-xs leading-5" style={{ color: colors.status.warning.fg }}>
                {inviteNotice.description}
              </Text>
            </View>
          )}
        </Card>

        <SearchInput
          value={keyword}
          onChangeText={(t) => {
            setKeyword(t)
            setPage(0)
          }}
          placeholder="Tìm CLB theo tên, lĩnh vực…"
        />

        {directoryQuery.isPending ? (
          <LoadingBlock label="Đang tải danh bạ CLB…" />
        ) : blockingError(directoryQuery) ? (
          <ErrorState error={directoryQuery.error} onRetry={() => void directoryQuery.refetch()} />
        ) : clubs.length === 0 ? (
          <EmptyState icon={Building2} title="Không tìm thấy CLB phù hợp" description="Thử từ khóa khác." />
        ) : (
          <View className="gap-3">
            {clubs.map((club) => {
              const status = currentStatus(club.myMembership)
              const badge = status ? memberStatusDisplay[status] : null
              const rejected = rejectionNote(club.myMembership)
              return (
                <Card key={club.id} className="gap-3">
                  <View className="flex-row items-start gap-3">
                    <Avatar name={club.shortName || club.name} uri={club.logoUrl} size="md" />
                    <View className="flex-1 min-w-0 gap-1">
                      <Text className="font-bold text-base" style={{ color: colors.foreground }}>
                        {club.name}
                      </Text>
                      <Text className="font-medium text-xs" style={{ color: colors.primary }}>
                        {club.field}
                      </Text>
                      <Text className="font-sans text-xs leading-5" style={{ color: colors.mutedForeground }} numberOfLines={2}>
                        {club.description}
                      </Text>
                      {rejected && (
                        <Text className="font-medium text-xs leading-5" style={{ color: colors.status.warning.fg }}>
                          {rejected}
                        </Text>
                      )}
                    </View>
                  </View>
                  <View className="flex-row flex-wrap items-center justify-between gap-2 pt-2" style={{ borderTopWidth: 1, borderTopColor: colors.border }}>
                    <Text className="flex-1 min-w-0 font-sans text-xs" style={{ color: colors.mutedForeground }} numberOfLines={1}>
                      {club.contactEmail ?? club.contactPhone ?? club.contactUrl ?? club.shortName}
                    </Text>
                    {club.collectsStudentId && <Badge label="Cần MSSV" tone="neutral" />}
                    {badge ? (
                      <Badge label={badge.label} tone={badge.tone} />
                    ) : club.allowedActions.includes('REQUEST_TO_JOIN') ? (
                      <Button size="sm" onPress={() => openJoinForm({ club })}>
                        Xin gia nhập
                      </Button>
                    ) : null}
                  </View>
                </Card>
              )
            })}
          </View>
        )}
        {directoryQuery.data && (
          <LoadMoreFooter
            page={directoryQuery.data.page}
            totalPages={directoryQuery.data.totalPages}
            totalElements={directoryQuery.data.totalElements}
            onPrevPage={() => setPage((p) => Math.max(0, p - 1))}
            onLoadMore={() => setPage((p) => p + 1)}
          />
        )}
      </View>

      <BottomSheet
        open={target !== null}
        onClose={() => !submitJoin.isPending && setTarget(null)}
        title={`Xin gia nhập ${target?.club.name ?? ''}`}
        description={target?.invitedByName ? `Được mời bởi ${target.invitedByName}.` : 'Ban chủ nhiệm sẽ xem xét yêu cầu của bạn.'}
        footer={
          needsStudentInfo ? (
            <Button
              fullWidth
              onPress={() => {
                setTarget(null)
                router.push('/profile-edit')
              }}
            >
              Cập nhật hồ sơ
            </Button>
          ) : (
            <Button
              fullWidth
              loading={submitJoin.isPending}
              leftIcon={<Send size={16} color={colors.primaryForeground} />}
              onPress={handleConfirmJoin}
            >
              Gửi yêu cầu gia nhập
            </Button>
          )
        }
      >
        {needsStudentInfo ? (
          <FormAlert message="CLB này dùng MSSV của thành viên. Bổ sung MSSV, khoa, lớp trong hồ sơ rồi quay lại gửi yêu cầu." />
        ) : (
          <View className="gap-4">
            {target?.club.collectsStudentId && user?.studentInfo && (
              <Text className="font-sans text-xs leading-5" style={{ color: colors.mutedForeground }}>
                Ban chủ nhiệm sẽ thấy MSSV {user.studentInfo.studentId} trong hồ sơ của bạn.
              </Text>
            )}
            <FormField
              label="Lời giới thiệu"
              required
              error={introError}
              hint={`Giới thiệu ngắn về bản thân và lý do muốn tham gia (${REASON_MIN}–${REASON_MAX} ký tự).`}
            >
              <Input
                multiline
                numberOfLines={4}
                maxLength={REASON_MAX}
                placeholder="Mình muốn tham gia CLB để rèn luyện kỹ năng và kết bạn…"
                value={intro}
                onChangeText={setIntro}
                hasError={!!introError}
              />
            </FormField>
            <FormAlert message={submitJoin.error ? getErrorMessage(submitJoin.error) : null} />
          </View>
        )}
      </BottomSheet>
    </ScreenContainer>
  )
}
