import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocalSearchParams } from 'expo-router'
import { Building2, Link2, Send, UsersRound } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { Text, View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import { sessionQueryKey } from '@/api/queryClient'
import { memberStatusDisplay } from '@/features/account/viewModel/memberStatus'
import { clubRepository } from '@/features/club/model/clubRepository'
import type { ClubDirectoryEntry } from '@/features/club/model/clubTypes'
import { memberRepository } from '@/features/member/model/memberRepository'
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
  clubId: string
  clubName: string
  collectsStudentId: boolean
  invitationToken?: string
  invitedByName?: string
}

/** FR-MEM-02: Gửi yêu cầu gia nhập CLB (qua danh bạ CLB công khai hoặc mã/liên kết mời), kèm MSSV nếu CLB yêu cầu. */
export default function JoinClubScreen() {
  const { token: initialToken } = useLocalSearchParams<{ token?: string }>()
  const { colors } = useAppTheme()
  const toast = useToast()
  const queryClient = useQueryClient()

  const [keyword, setKeyword] = useState('')
  const [page, setPage] = useState(0)
  const [inviteCode, setInviteCode] = useState(initialToken ?? '')
  const [target, setTarget] = useState<JoinTarget | null>(null)
  const [intro, setIntro] = useState('')
  const [studentId, setStudentId] = useState('')
  const [fieldErr, setFieldErr] = useState<{ intro?: string; studentId?: string }>({})

  const directoryQuery = useQuery({
    queryKey: ['clubs', 'directory', { q: keyword.trim(), page }],
    queryFn: () => clubRepository.directory({ q: keyword.trim() || undefined, page, size: 20 }),
  })

  const lookupInvite = useMutation({
    mutationFn: (token: string) => memberRepository.invitationPreview(token.trim()),
    onSuccess: (preview) => {
      if (preview.blocker) {
        toast.error(preview.blocker)
        return
      }
      setTarget({
        clubId: preview.clubId,
        clubName: preview.clubName,
        collectsStudentId: preview.collectsStudentId,
        invitationToken: preview.token,
        invitedByName: preview.invitedBy.fullName,
      })
      setIntro('')
      setStudentId('')
      setFieldErr({})
      submitJoin.reset()
    },
    onError: (err) => toast.error(getErrorMessage(err)),
  })

  useEffect(() => {
    if (initialToken) {
      lookupInvite.mutate(initialToken)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialToken])

  const submitJoin = useMutation({
    mutationFn: () =>
      memberRepository.requestToJoin(target?.clubId ?? '', {
        introduction: intro.trim(),
        studentId: target?.collectsStudentId ? studentId.trim() : undefined,
        invitationToken: target?.invitationToken,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['clubs', 'directory'] })
      void queryClient.invalidateQueries({ queryKey: sessionQueryKey })
      void queryClient.invalidateQueries({ queryKey: ['notifications'] })
      toast.success(`Đã gửi yêu cầu gia nhập ${target?.clubName}. Ban chủ nhiệm sẽ xét duyệt.`)
      setTarget(null)
    },
  })

  const openForClub = (club: ClubDirectoryEntry) => {
    setTarget({ clubId: club.id, clubName: club.name, collectsStudentId: club.collectsStudentId })
    setIntro('')
    setStudentId('')
    setFieldErr({})
    submitJoin.reset()
  }

  const handleConfirmJoin = () => {
    const errs: { intro?: string; studentId?: string } = {}
    if (intro.trim().length < REASON_MIN || intro.trim().length > REASON_MAX) {
      errs.intro = `Lời giới thiệu cần từ ${REASON_MIN} đến ${REASON_MAX} ký tự.`
    }
    if (target?.collectsStudentId && studentId.trim().length < 4) {
      errs.studentId = 'Vui lòng nhập MSSV (CLB này bật thu thập MSSV).'
    }
    setFieldErr(errs)
    if (Object.keys(errs).length === 0) submitJoin.mutate()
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
              Có mã lời mời gia nhập?
            </Text>
          </View>
          <View className="flex-row items-center gap-2">
            <View className="flex-1">
              <Input
                placeholder={USE_MOCK ? 'Thử mã: DEMO-INVITE-PHOTO' : 'Nhập mã mời từ CLB'}
                autoCapitalize="characters"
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
        ) : directoryQuery.error ? (
          <ErrorState error={directoryQuery.error} onRetry={() => void directoryQuery.refetch()} />
        ) : clubs.length === 0 ? (
          <EmptyState icon={Building2} title="Không tìm thấy CLB phù hợp" description="Thử từ khóa khác." />
        ) : (
          <View className="gap-3">
            {clubs.map((club) => {
              const hasActiveStatus = club.myMemberStatus !== null && club.myMemberStatus !== 'LEFT'
              const badge = club.myMemberStatus ? memberStatusDisplay[club.myMemberStatus] : null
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
                    </View>
                  </View>
                  <View className="flex-row flex-wrap items-center justify-between gap-2 pt-2" style={{ borderTopWidth: 1, borderTopColor: colors.border }}>
                    <View className="flex-row items-center gap-1.5">
                      <UsersRound size={14} color={colors.mutedForeground} />
                      <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
                        {club.memberCount} thành viên
                      </Text>
                      {club.collectsStudentId && <Badge label="Cần MSSV" tone="neutral" />}
                    </View>
                    {hasActiveStatus && badge ? (
                      <Badge label={badge.label} tone={badge.tone} />
                    ) : (
                      <Button size="sm" onPress={() => openForClub(club)}>
                        Xin gia nhập
                      </Button>
                    )}
                  </View>
                </Card>
              )
            })}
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
        )}
      </View>

      <BottomSheet
        open={target !== null}
        onClose={() => !submitJoin.isPending && setTarget(null)}
        title={`Xin gia nhập ${target?.clubName ?? ''}`}
        description={target?.invitedByName ? `Được mời bởi ${target.invitedByName}.` : 'Ban chủ nhiệm sẽ xem xét yêu cầu của bạn.'}
        footer={
          <Button
            fullWidth
            loading={submitJoin.isPending}
            leftIcon={<Send size={16} color={colors.primaryForeground} />}
            onPress={handleConfirmJoin}
          >
            Gửi yêu cầu gia nhập
          </Button>
        }
      >
        <View className="gap-4">
          {target?.collectsStudentId && (
            <FormField label="Mã số sinh viên (MSSV)" required error={fieldErr.studentId}>
              <Input
                placeholder="Ví dụ: 23520123"
                value={studentId}
                onChangeText={setStudentId}
                hasError={!!fieldErr.studentId}
              />
            </FormField>
          )}
          <FormField
            label="Lời giới thiệu"
            required
            error={fieldErr.intro}
            hint={`Giới thiệu ngắn về bản thân và lý do muốn tham gia (${REASON_MIN}–${REASON_MAX} ký tự).`}
          >
            <Input
              multiline
              numberOfLines={4}
              maxLength={REASON_MAX}
              placeholder="Mình muốn tham gia CLB để rèn luyện kỹ năng và kết bạn…"
              value={intro}
              onChangeText={setIntro}
              hasError={!!fieldErr.intro}
            />
          </FormField>
          <FormAlert message={submitJoin.error ? getErrorMessage(submitJoin.error) : null} />
        </View>
      </BottomSheet>
    </ScreenContainer>
  )
}
