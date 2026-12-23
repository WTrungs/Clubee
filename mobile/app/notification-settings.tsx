import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { BellRing, Save, Settings } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { Linking, Switch, Text, View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { notificationRepository } from '@/features/notification/model/notificationRepository'
import type { NotificationChannelPreference } from '@/features/notification/model/notificationTypes'
import { notificationCategoryDisplay } from '@/features/notification/viewModel/notificationDisplay'
import { registerAndroidPushToken, type PushRegistrationState } from '@/features/notification/viewModel/pushService'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'

/** FR-ACC-07 & FR-NOT-04: Tùy chọn nhận Email và Push Android cho 10 loại thông báo + kiểm tra đăng ký FCM. */
export default function NotificationSettingsScreen() {
  const { colors } = useAppTheme()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [draft, setDraft] = useState<NotificationChannelPreference[]>([])
  const [dirty, setDirty] = useState(false)
  const [baseVersion, setBaseVersion] = useState<number | null>(null)
  const [pushStatus, setPushStatus] = useState<PushRegistrationState | null>(null)

  const prefsQuery = useQuery({
    queryKey: ['notifications', 'preferences'],
    queryFn: notificationRepository.preferences,
  })

  useEffect(() => {
    if (prefsQuery.data && !dirty) {
      setDraft(prefsQuery.data.categories)
    }
  }, [prefsQuery.data, dirty])

  useEffect(() => {
    void registerAndroidPushToken().then(setPushStatus)
  }, [])

  const save = useMutation({
    mutationFn: () =>
      notificationRepository.updatePreferences({
        categories: draft,
        version: baseVersion ?? prefsQuery.data?.version ?? 0,
      }),
    onSuccess: (updated) => {
      queryClient.setQueryData(['notifications', 'preferences'], updated)
      setDraft(updated.categories)
      setDirty(false)
      setBaseVersion(null)
      toast.success('Đã lưu tùy chọn thông báo.')
    },
    onError: (err) => {
      toast.error(getErrorMessage(err))
      void prefsQuery.refetch()
      setDirty(false)
      setBaseVersion(null)
    },
  })

  const toggle = (index: number, channel: 'email' | 'push', value: boolean) => {
    if (baseVersion === null) setBaseVersion(prefsQuery.data?.version ?? 0)
    setDraft((prev) => prev.map((item, i) => (i === index ? { ...item, [channel]: value } : item)))
    setDirty(true)
  }

  return (
    <ScreenContainer
      edges={['bottom', 'left', 'right']}
      footer={
        dirty ? (
          <View
            className="px-4 py-3"
            style={{ backgroundColor: colors.card, borderTopWidth: 1, borderTopColor: colors.border }}
          >
            <Button
              fullWidth
              loading={save.isPending}
              leftIcon={<Save size={17} color={colors.primaryForeground} />}
              onPress={() => save.mutate()}
            >
              Lưu thay đổi
            </Button>
          </View>
        ) : undefined
      }
    >
      <View className="gap-4 pb-6">
        <Card className="gap-2.5">
          <View className="flex-row items-center justify-between gap-2">
            <View className="flex-row items-center gap-2">
              <BellRing size={18} color={colors.primary} />
              <Text className="font-bold text-sm" style={{ color: colors.foreground }}>
                Thông báo đẩy Android (FCM)
              </Text>
            </View>
            <Badge
              label={pushStatus?.granted ? 'Đã bật' : 'Chưa bật'}
              tone={pushStatus?.granted ? 'success' : 'warning'}
              dot
            />
          </View>
          <Text className="font-sans text-xs leading-5" style={{ color: colors.mutedForeground }}>
            {pushStatus?.note ?? 'Đang kiểm tra quyền thông báo trên thiết bị…'}
          </Text>
          {pushStatus && !pushStatus.granted && (
            <Button
              size="sm"
              variant="outline"
              leftIcon={<Settings size={15} color={colors.foreground} />}
              onPress={() => void Linking.openSettings()}
            >
              Mở Cài đặt thông báo Android
            </Button>
          )}
          <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
            Thông báo trong hộp thư ứng dụng luôn bật. Tùy chọn bên dưới áp dụng cho Email và Push Android.
          </Text>
        </Card>

        {prefsQuery.isPending ? (
          <LoadingBlock label="Đang tải tùy chọn…" />
        ) : prefsQuery.error ? (
          <ErrorState error={prefsQuery.error} onRetry={() => void prefsQuery.refetch()} />
        ) : (
          <View className="gap-2.5">
            {draft.map((pref, index) => {
              const info = notificationCategoryDisplay[pref.category]
              return (
                <Card key={pref.category} className="gap-3">
                  <View className="gap-0.5">
                    <Text className="font-bold text-sm" style={{ color: colors.foreground }}>
                      {info.label}
                    </Text>
                    <Text className="font-sans text-xs leading-4" style={{ color: colors.mutedForeground }}>
                      {info.description}
                    </Text>
                  </View>
                  <View className="flex-row items-center justify-between gap-4 pt-1" style={{ borderTopWidth: 1, borderTopColor: colors.border }}>
                    <View className="flex-row items-center gap-2">
                      <Text className="font-semibold text-xs" style={{ color: colors.foreground }}>
                        Email
                      </Text>
                      <Switch
                        value={pref.email}
                        onValueChange={(v) => toggle(index, 'email', v)}
                        trackColor={{ false: colors.border, true: colors.primary }}
                        thumbColor="#ffffff"
                      />
                    </View>
                    <View className="flex-row items-center gap-2">
                      <Text className="font-semibold text-xs" style={{ color: colors.foreground }}>
                        Push Android
                      </Text>
                      <Switch
                        value={pref.push}
                        onValueChange={(v) => toggle(index, 'push', v)}
                        trackColor={{ false: colors.border, true: colors.primary }}
                        thumbColor="#ffffff"
                      />
                    </View>
                  </View>
                </Card>
              )
            })}
          </View>
        )}
      </View>
    </ScreenContainer>
  )
}
