import { Image, StyleSheet, Text, View } from 'react-native'
import { useSafeAreaInsets } from 'react-native-safe-area-context'
import Svg, { Defs, LinearGradient, Rect, Stop } from 'react-native-svg'
import { LIGHT_COLORS } from '@/shared/theme/tokens'
import { LogoMark, Wordmark } from '@/shared/ui/LogoMark'

export const LOGIN_BANNER_OVERLAP = 24

export function LoginBanner() {
  const insets = useSafeAreaInsets()
  return (
    <View style={{ minHeight: 232 + insets.top, justifyContent: 'flex-end', backgroundColor: LIGHT_COLORS.brand, overflow: 'hidden' }}>
      <Image
        source={require('../../../../assets/loginBanner.webp')}
        resizeMode="cover"
        accessibilityIgnoresInvertColors
        style={[StyleSheet.absoluteFill, { width: '100%', height: '100%' }]}
      />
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
    </View>
  )
}
