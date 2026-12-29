import { Animated, StyleSheet, Text, View } from 'react-native'
import { useSafeAreaInsets } from 'react-native-safe-area-context'
import Svg, { Defs, LinearGradient, Rect, Stop } from 'react-native-svg'
import { useCrossfade } from '@/shared/hooks/useCrossfade'
import { LIGHT_COLORS } from '@/shared/theme/tokens'
import { LogoMark, Wordmark } from '@/shared/ui/LogoMark'
import { ThemeToggle } from '@/shared/ui/ThemeToggle'

export const LOGIN_BANNER_OVERLAP = 24

const slides = [
  require('../../../../assets/loginBanner/musicNight.webp'),
  require('../../../../assets/loginBanner/campfire.webp'),
  require('../../../../assets/loginBanner/beachCleanup.webp'),
  require('../../../../assets/loginBanner/footballHuddle.webp'),
]

export function LoginBanner({ active }: { active: boolean }) {
  const insets = useSafeAreaInsets()
  const opacities = useCrossfade(slides.length, { active, holdMs: 5000, fadeMs: 1000 })
  return (
    <View style={{ minHeight: 232 + insets.top, justifyContent: 'flex-end', backgroundColor: LIGHT_COLORS.brand, overflow: 'hidden' }}>
      {slides.map((source, index) => (
        <Animated.Image
          key={index}
          source={source}
          resizeMode="cover"
          fadeDuration={0}
          accessibilityIgnoresInvertColors
          style={[StyleSheet.absoluteFill, { width: '100%', height: '100%', opacity: opacities[index] }]}
        />
      ))}
      <Svg width="100%" height="100%" style={StyleSheet.absoluteFill}>
        <Defs>
          <LinearGradient id="loginBannerShade" x1="0" y1="0" x2="0" y2="1">
            <Stop offset="0" stopColor={LIGHT_COLORS.brand} stopOpacity={0.2} />
            <Stop offset="0.5" stopColor={LIGHT_COLORS.brand} stopOpacity={0.55} />
            <Stop offset="1" stopColor={LIGHT_COLORS.brand} stopOpacity={0.92} />
          </LinearGradient>
        </Defs>
        <Rect width="100%" height="100%" fill="url(#loginBannerShade)" />
      </Svg>
      <View style={{ paddingHorizontal: 20, paddingTop: insets.top + 16, paddingBottom: LOGIN_BANNER_OVERLAP + 20, gap: 6 }}>
        <View className="flex-row items-center" style={{ gap: 4, marginLeft: -7 }}>
          <LogoMark size={48} />
          <Wordmark fontSize={24} />
        </View>
        <Text
          className="font-extrabold text-2xl"
          style={{ color: LIGHT_COLORS.brandForeground, lineHeight: 33 }}
          maxFontSizeMultiplier={1.25}
        >
          Mọi hoạt động của CLB trong một nơi
        </Text>
      </View>
      <View style={{ position: 'absolute', top: insets.top + 12, right: 16 }}>
        <ThemeToggle onImage />
      </View>
    </View>
  )
}
