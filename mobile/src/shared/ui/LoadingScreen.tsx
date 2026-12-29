import { ActivityIndicator, StyleSheet, View } from 'react-native'
import { LIGHT_COLORS } from '@/shared/theme/tokens'
import { LogoMark, Wordmark } from './LogoMark'

const LOGO_SIZE = 150

export function LoadingScreen() {
  return (
    <View
      accessibilityRole="progressbar"
      accessibilityLabel="Đang mở Clubee"
      style={[StyleSheet.absoluteFill, { backgroundColor: LIGHT_COLORS.brand, alignItems: 'center', justifyContent: 'center' }]}
    >
      <LogoMark size={LOGO_SIZE} />
      <View style={{ position: 'absolute', top: '50%', marginTop: LOGO_SIZE / 2 - 14, alignItems: 'center', gap: 28 }}>
        <Wordmark fontSize={32} />
        <ActivityIndicator size="small" color={LIGHT_COLORS.brandForeground} />
      </View>
    </View>
  )
}
