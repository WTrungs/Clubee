/** Bảng màu phẳng Light/Dark copy trực tiếp từ web/src/shared/styles/theme.css (WCAG AA). */
export type ThemeMode = 'light' | 'dark'

export type Tone = 'neutral' | 'info' | 'progress' | 'warning' | 'success' | 'danger'

export interface ThemeColors {
  background: string
  foreground: string
  card: string
  cardForeground: string
  primary: string
  primaryForeground: string
  primarySoft: string
  onPrimarySoft: string
  secondary: string
  secondaryForeground: string
  muted: string
  mutedForeground: string
  destructive: string
  destructiveForeground: string
  border: string
  input: string
  brand: string
  brandForeground: string
  overlay: string
  status: Record<Tone, { fg: string; bg: string }>
}

export const LIGHT_COLORS: ThemeColors = {
  background: '#f4f6f9',
  foreground: '#0f1b33',
  card: '#ffffff',
  cardForeground: '#0f1b33',
  primary: '#0b5fbf',
  primaryForeground: '#ffffff',
  primarySoft: '#e7f0fb',
  onPrimarySoft: '#094c99',
  secondary: '#e9eef5',
  secondaryForeground: '#0f1b33',
  muted: '#eef1f5',
  mutedForeground: '#536072',
  destructive: '#dc2626',
  destructiveForeground: '#ffffff',
  border: '#dce1e8',
  input: '#7c899d',
  brand: '#0f1b33',
  brandForeground: '#ffffff',
  overlay: 'rgba(15, 27, 51, 0.5)',
  status: {
    neutral: { fg: '#334155', bg: '#eef1f5' },
    info: { fg: '#0a56ad', bg: '#e3edfa' },
    progress: { fg: '#6d28d9', bg: '#ede9fe' },
    warning: { fg: '#8a4b00', bg: '#fdf1d6' },
    success: { fg: '#166534', bg: '#dff3e7' },
    danger: { fg: '#b42318', bg: '#fde4e2' },
  },
}

export const DARK_COLORS: ThemeColors = {
  background: '#0b1424',
  foreground: '#e4e9f1',
  card: '#111c30',
  cardForeground: '#e4e9f1',
  primary: '#5b9be6',
  primaryForeground: '#0b1424',
  primarySoft: 'rgba(91, 155, 230, 0.16)',
  onPrimarySoft: '#a9cbf3',
  secondary: '#1a2740',
  secondaryForeground: '#d6e2f3',
  muted: '#172238',
  mutedForeground: '#97a3b6',
  destructive: '#f87171',
  destructiveForeground: '#0b1424',
  border: '#22304a',
  input: '#6b7a92',
  brand: '#1b3052',
  brandForeground: '#ffffff',
  overlay: 'rgba(2, 6, 23, 0.65)',
  status: {
    neutral: { fg: '#cbd5e1', bg: 'rgba(148, 163, 184, 0.16)' },
    info: { fg: '#93c5fd', bg: 'rgba(59, 130, 246, 0.18)' },
    progress: { fg: '#c4b5fd', bg: 'rgba(139, 92, 246, 0.2)' },
    warning: { fg: '#fcd34d', bg: 'rgba(245, 158, 11, 0.18)' },
    success: { fg: '#86efac', bg: 'rgba(34, 197, 94, 0.18)' },
    danger: { fg: '#fca5a5', bg: 'rgba(239, 68, 68, 0.18)' },
  },
}

export const FONT_FAMILY = {
  regular: 'BeVietnamPro_400Regular',
  medium: 'BeVietnamPro_500Medium',
  semibold: 'BeVietnamPro_600SemiBold',
  bold: 'BeVietnamPro_700Bold',
  extrabold: 'BeVietnamPro_800ExtraBold',
} as const
