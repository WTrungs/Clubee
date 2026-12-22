import { createContext, useContext } from 'react'

export type ThemeMode = 'light' | 'dark' | 'colorful'
export type Accent = 'blue' | 'teal' | 'green' | 'violet' | 'orange' | 'rose'
export type ColorScheme = 'light' | 'dark'

export const THEME_MODES: readonly ThemeMode[] = ['light', 'dark', 'colorful']
export const ACCENTS: readonly Accent[] = ['blue', 'teal', 'green', 'violet', 'orange', 'rose']
export const DEFAULT_MODE: ThemeMode = 'light'
export const DEFAULT_ACCENT: Accent = 'blue'

export const THEME_STORAGE_KEY = 'clubee.theme'
export const ACCENT_STORAGE_KEY = 'clubee.accent'

export interface ThemeContextValue {
  mode: ThemeMode
  accent: Accent
  scheme: ColorScheme
  setMode: (mode: ThemeMode) => void
  setAccent: (accent: Accent) => void
}

export const ThemeContext = createContext<ThemeContextValue | null>(null)

export function useTheme(): ThemeContextValue {
  const value = useContext(ThemeContext)
  if (!value) throw new Error('useTheme must be used inside ThemeProvider')
  return value
}

export const isThemeMode = (value: unknown): value is ThemeMode => THEME_MODES.includes(value as ThemeMode)
export const isAccent = (value: unknown): value is Accent => ACCENTS.includes(value as Accent)

function readStored<T>(key: string, guard: (value: unknown) => value is T, fallback: T): T {
  try {
    const value = localStorage.getItem(key)
    return guard(value) ? value : fallback
  } catch {
    return fallback
  }
}

export const readStoredMode = (): ThemeMode => readStored(THEME_STORAGE_KEY, isThemeMode, DEFAULT_MODE)
export const readStoredAccent = (): Accent => readStored(ACCENT_STORAGE_KEY, isAccent, DEFAULT_ACCENT)

export const schemeOf = (mode: ThemeMode): ColorScheme => (mode === 'dark' ? 'dark' : 'light')

export function applyTheme(root: HTMLElement, mode: ThemeMode, accent: Accent) {
  root.classList.toggle('dark', mode === 'dark')
  root.dataset.accent = accent
  if (mode === 'colorful') root.dataset.shell = 'tinted'
  else delete root.dataset.shell
}
