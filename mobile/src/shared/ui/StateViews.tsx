import { AlertTriangle, RefreshCw, type LucideIcon } from 'lucide-react-native'
import type { ReactNode } from 'react'
import { ActivityIndicator, Text, View } from 'react-native'
import { blockingError, getErrorMessage } from '@/api/apiError'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Button } from './Button'

export function EmptyState({
  icon: Icon,
  title,
  description,
  action,
}: {
  icon: LucideIcon
  title: string
  description?: string
  action?: ReactNode
}) {
  const { colors } = useAppTheme()
  return (
    <View
      className="items-center justify-center rounded-2xl p-6 gap-2.5"
      style={{ backgroundColor: colors.card, borderWidth: 1, borderColor: colors.border }}
    >
      <View
        style={{
          width: 48,
          height: 48,
          borderRadius: 24,
          backgroundColor: colors.muted,
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <Icon size={22} color={colors.mutedForeground} />
      </View>
      <Text className="font-bold text-base text-center" style={{ color: colors.foreground }}>
        {title}
      </Text>
      {Boolean(description) && (
        <Text className="font-sans text-sm text-center leading-5" style={{ color: colors.mutedForeground }}>
          {description}
        </Text>
      )}
      {action && <View className="mt-1.5">{action}</View>}
    </View>
  )
}

export function ErrorState({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const { colors } = useAppTheme()
  return (
    <View
      className="items-center justify-center rounded-2xl p-6 gap-2.5"
      style={{ backgroundColor: colors.card, borderWidth: 1, borderColor: colors.border }}
    >
      <View
        style={{
          width: 48,
          height: 48,
          borderRadius: 24,
          backgroundColor: colors.status.danger.bg,
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <AlertTriangle size={22} color={colors.status.danger.fg} />
      </View>
      <Text className="font-bold text-base text-center" style={{ color: colors.foreground }}>
        Không tải được dữ liệu
      </Text>
      <Text className="font-sans text-sm text-center leading-5" style={{ color: colors.mutedForeground }}>
        {getErrorMessage(error)}
      </Text>
      {onRetry && (
        <View className="mt-1">
          <Button variant="outline" size="sm" onPress={onRetry} leftIcon={<RefreshCw size={15} color={colors.foreground} />}>
            Thử lại
          </Button>
        </View>
      )}
    </View>
  )
}

/** Báo nhẹ khi lần tải lại không tới được máy chủ mà màn hình vẫn còn dữ liệu cũ để xem. */
export function RefreshNotice({ query }: { query: { data: unknown; error: Error | null } }) {
  const { colors } = useAppTheme()
  if (!query.error || blockingError(query)) return null
  return (
    <View className="rounded-xl px-3 py-2.5" style={{ backgroundColor: colors.status.warning.bg }}>
      <Text className="font-medium text-xs" style={{ color: colors.status.warning.fg }}>
        Chưa cập nhật được, đang hiện dữ liệu tải lần trước. Kéo xuống để thử lại.
      </Text>
    </View>
  )
}

export function LoadingBlock({ label = 'Đang tải…' }: { label?: string }) {
  const { colors } = useAppTheme()
  return (
    <View className="items-center justify-center py-10 gap-2.5" accessibilityRole="progressbar">
      <ActivityIndicator size="small" color={colors.primary} />
      <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
        {label}
      </Text>
    </View>
  )
}

export function SectionHeader({ title, action }: { title: string; action?: ReactNode }) {
  const { colors } = useAppTheme()
  return (
    <View className="flex-row items-center justify-between gap-2 mb-2.5">
      <Text className="font-bold text-[15px] flex-1" style={{ color: colors.foreground }} numberOfLines={1}>
        {title}
      </Text>
      {action}
    </View>
  )
}
