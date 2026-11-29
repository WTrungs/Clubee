import { useRouter } from 'expo-router'
import { Building2, CalendarDays, Check, PlusCircle } from 'lucide-react-native'
import { Pressable, Text, View } from 'react-native'
import { memberStatusDisplay } from '@/features/account/viewModel/memberStatus'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Avatar } from '@/shared/ui/Avatar'
import { Badge } from '@/shared/ui/Badge'
import { BottomSheet } from '@/shared/ui/BottomSheet'
import { Button } from '@/shared/ui/Button'
import { useSession } from '../viewModel/ClubContext'

/** FR-ACC-06: Chọn CLB đang làm việc hoặc sự kiện đang làm BTC ở CLB khác. */
export function ClubSwitcherSheet({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { user, activeWorkspace, selectClub, selectStaffEvent } = useSession()
  const { colors } = useAppTheme()
  const router = useRouter()

  const memberships = user?.memberships ?? []
  const staffEvents = user?.staffEvents ?? []

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      title="Chọn CLB làm việc"
      description="Tên CLB đang chọn luôn hiển thị ở đầu màn hình; mọi thao tác ghi gắn vào CLB này."
      footer={
        <Button
          variant="outline"
          fullWidth
          leftIcon={<PlusCircle size={18} color={colors.primary} />}
          onPress={() => {
            onClose()
            router.push('/join-club')
          }}
        >
          Tìm & xin gia nhập CLB mới
        </Button>
      }
    >
      <View className="gap-4">
        <View className="gap-2">
          <View className="flex-row items-center gap-1.5">
            <Building2 size={15} color={colors.mutedForeground} />
            <Text className="font-bold text-xs uppercase tracking-wider" style={{ color: colors.mutedForeground }}>
              CLB bạn tham gia ({memberships.length})
            </Text>
          </View>
          {memberships.length === 0 ? (
            <Text className="font-sans text-sm py-2" style={{ color: colors.mutedForeground }}>
              Bạn chưa thuộc CLB nào. Bấm nút bên dưới để tìm CLB và gửi yêu cầu gia nhập.
            </Text>
          ) : (
            <View className="gap-2">
              {memberships.map((m) => {
                const selected = activeWorkspace?.kind === 'CLUB' && activeWorkspace.club.clubId === m.clubId
                const badge = memberStatusDisplay[m.memberStatus]
                return (
                  <Pressable
                    key={m.clubId}
                    onPress={() => {
                      selectClub(m.clubId)
                      onClose()
                    }}
                    accessibilityRole="button"
                    accessibilityState={{ selected }}
                    style={{
                      flexDirection: 'row',
                      alignItems: 'center',
                      gap: 12,
                      padding: 12,
                      borderRadius: 14,
                      borderWidth: 1.5,
                      borderColor: selected ? colors.primary : colors.border,
                      backgroundColor: selected ? colors.primarySoft : colors.card,
                    }}
                  >
                    <Avatar name={m.shortName || m.clubName} uri={m.logoUrl} size="md" />
                    <View className="flex-1 min-w-0 gap-1">
                      <Text className="font-bold text-sm" style={{ color: colors.foreground }} numberOfLines={1}>
                        {m.clubName}
                      </Text>
                      <View className="flex-row flex-wrap items-center gap-1.5">
                        <Badge label={badge.label} tone={badge.tone} dot />
                        {m.departmentName && (
                          <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }} numberOfLines={1}>
                            Ban {m.departmentName}
                          </Text>
                        )}
                      </View>
                      {m.positionTitles.length > 0 && (
                        <Text className="font-medium text-xs" style={{ color: colors.primary }} numberOfLines={1}>
                          {m.positionTitles.join(' · ')}
                        </Text>
                      )}
                    </View>
                    {selected && <Check size={20} color={colors.primary} />}
                  </Pressable>
                )
              })}
            </View>
          )}
        </View>

        {staffEvents.length > 0 && (
          <View className="gap-2">
            <View className="flex-row items-center gap-1.5">
              <CalendarDays size={15} color={colors.mutedForeground} />
              <Text className="font-bold text-xs uppercase tracking-wider" style={{ color: colors.mutedForeground }}>
                Sự kiện làm BTC ở CLB khác ({staffEvents.length})
              </Text>
            </View>
            <View className="gap-2">
              {staffEvents.map((ev) => {
                const selected = activeWorkspace?.kind === 'STAFF_EVENT' && activeWorkspace.event.eventId === ev.eventId
                return (
                  <Pressable
                    key={ev.eventId}
                    onPress={() => {
                      selectStaffEvent(ev.eventId)
                      onClose()
                    }}
                    accessibilityRole="button"
                    accessibilityState={{ selected }}
                    style={{
                      flexDirection: 'row',
                      alignItems: 'center',
                      gap: 12,
                      padding: 12,
                      borderRadius: 14,
                      borderWidth: 1.5,
                      borderColor: selected ? colors.primary : colors.border,
                      backgroundColor: selected ? colors.primarySoft : colors.card,
                    }}
                  >
                    <View className="flex-1 min-w-0 gap-0.5">
                      <Text className="font-bold text-sm" style={{ color: colors.foreground }} numberOfLines={1}>
                        {ev.eventName}
                      </Text>
                      <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }} numberOfLines={1}>
                        {ev.clubName} · {ev.roleTitle}
                      </Text>
                    </View>
                    {selected && <Check size={20} color={colors.primary} />}
                  </Pressable>
                )
              })}
            </View>
          </View>
        )}
      </View>
    </BottomSheet>
  )
}
