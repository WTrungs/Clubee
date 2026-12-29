import { Text, View } from 'react-native'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import type { Tone } from '@/shared/theme/tokens'

interface BadgeProps {
  label: string
  tone?: Tone
}

export function Badge({ label, tone = 'neutral' }: BadgeProps) {
  const { colors } = useAppTheme()
  const palette = colors.status[tone]
  return (
    <View
      style={{
        backgroundColor: palette.bg,
        borderRadius: 999,
        paddingHorizontal: 10,
        paddingVertical: 4,
        alignSelf: 'flex-start',
        maxWidth: '100%',
      }}
    >
      <Text
        className="font-semibold text-xs"
        style={{ color: palette.fg }}
        numberOfLines={1}
        maxFontSizeMultiplier={1.25}
      >
        {label}
      </Text>
    </View>
  )
}
