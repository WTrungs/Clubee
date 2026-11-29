import { Text, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import type { Tone } from '@/shared/theme/tokens'

interface BadgeProps {
  label: string
  tone?: Tone
  dot?: boolean
}

export function Badge({ label, tone = 'neutral', dot = false }: BadgeProps) {
  const { colors } = useAppTheme()
  const palette = colors.status[tone]
  return (
    <View
      style={{
        backgroundColor: palette.bg,
        borderRadius: 999,
        paddingHorizontal: 10,
        paddingVertical: 4,
        flexDirection: 'row',
        alignItems: 'center',
        gap: 6,
        alignSelf: 'flex-start',
        maxWidth: '100%',
      }}
    >
      {dot && <View style={{ width: 6, height: 6, borderRadius: 3, backgroundColor: palette.fg }} />}
      <Text
        className="font-semibold text-xs"
        style={{ color: palette.fg, flexShrink: 1 }}
        numberOfLines={1}
        maxFontSizeMultiplier={1.25}
      >
        {label}
      </Text>
    </View>
  )
}
