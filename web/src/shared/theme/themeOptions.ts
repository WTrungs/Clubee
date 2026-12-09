import type { Accent, ThemeMode } from './themeContext'

export const themeModeLabels: Record<ThemeMode, string> = {
  light: 'Sáng',
  dark: 'Tối',
  colorful: 'Nhiều màu',
}

export const themeModeDescriptions: Record<ThemeMode, string> = {
  light: 'Nền sáng, thanh bên trắng',
  dark: 'Nền tối, dịu mắt khi thiếu sáng',
  colorful: 'Thanh bên và thanh trên mang màu nhấn',
}

export const accentLabels: Record<Accent, string> = {
  blue: 'Xanh dương',
  teal: 'Xanh ngọc',
  green: 'Xanh lá',
  violet: 'Tím',
  orange: 'Cam',
  rose: 'Hồng',
}

export const accentSwatchClass: Record<Accent, string> = {
  blue: 'bg-swatch-blue',
  teal: 'bg-swatch-teal',
  green: 'bg-swatch-green',
  violet: 'bg-swatch-violet',
  orange: 'bg-swatch-orange',
  rose: 'bg-swatch-rose',
}
