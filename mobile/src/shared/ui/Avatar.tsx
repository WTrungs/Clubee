import { useState } from 'react'
import { Image, Text, View } from 'react-native'
import { assetSource } from '@/api/assetUrl'
import { useAppTheme } from '@/shared/theme/ThemeProvider'

interface AvatarProps {
  name: string
  uri?: string | null
  size?: 'sm' | 'md' | 'lg'
}

const SIZES = { sm: 34, md: 44, lg: 68 } as const
const FONT_SIZES = { sm: 13, md: 15, lg: 24 } as const

function initialsOf(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'C'
  if (parts.length === 1) return (parts[0]?.[0] ?? 'C').toUpperCase()
  return `${parts[0]?.[0] ?? ''}${parts[parts.length - 1]?.[0] ?? ''}`.toUpperCase()
}

export function Avatar({ name, uri, size = 'md' }: AvatarProps) {
  const { colors } = useAppTheme()
  const dim = SIZES[size]
  const [failedUri, setFailedUri] = useState<string | null>(null)

  if (uri && uri !== 'mock-avatar' && uri !== failedUri) {
    return (
      <Image
        source={assetSource(uri)}
        onError={() => setFailedUri(uri)}
        style={{ width: dim, height: dim, borderRadius: dim / 2, backgroundColor: colors.primarySoft }}
        accessibilityLabel={`Ảnh đại diện ${name}`}
      />
    )
  }

  return (
    <View
      style={{
        width: dim,
        height: dim,
        borderRadius: dim / 2,
        backgroundColor: colors.primarySoft,
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <Text
        className="font-bold"
        style={{ color: colors.onPrimarySoft, fontSize: FONT_SIZES[size] }}
        maxFontSizeMultiplier={1.2}
      >
        {initialsOf(name)}
      </Text>
    </View>
  )
}
