import { Text } from 'react-native'
import Svg, { Circle, Path } from 'react-native-svg'
import { DARK_COLORS, LIGHT_COLORS } from '@/shared/theme/tokens'

export function LogoMark({ size = 40, color = LIGHT_COLORS.brandForeground }: { size?: number; color?: string }) {
  return (
    <Svg width={size} height={size} viewBox="0 0 32 32" fill={color}>
      <Circle cx={12} cy={12.5} r={4} />
      <Circle cx={21} cy={12.5} r={3} opacity={0.75} />
      <Path d="M5.5 25c.9-4 3.6-6.2 6.5-6.2s5.6 2.2 6.5 6.2z" />
      <Path
        d="M18.6 19.4c.8-.4 1.6-.6 2.4-.6 2.3 0 4.4 1.8 5.1 5.2h-6.3c-.2-1.8-.6-3.3-1.2-4.6z"
        opacity={0.75}
      />
    </Svg>
  )
}

export function Wordmark({ fontSize = 24 }: { fontSize?: number }) {
  return (
    <Text
      className="font-extrabold"
      style={{ fontSize, lineHeight: fontSize * 1.35, color: LIGHT_COLORS.brandForeground }}
      maxFontSizeMultiplier={1.2}
    >
      Club<Text style={{ color: DARK_COLORS.onPrimarySoft }}>ee</Text>
    </Text>
  )
}
