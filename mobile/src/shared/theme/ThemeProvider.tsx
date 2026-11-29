import * as SecureStore from 'expo-secure-store'
import { useColorScheme as useNativeWindColorScheme } from 'nativewind'
import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useColorScheme as useSystemColorScheme } from 'react-native'
import { DARK_COLORS, LIGHT_COLORS, type ThemeColors, type ThemeMode } from './tokens'

const THEME_STORAGE_KEY = 'clubee_theme_mode'

interface ThemeContextValue {
  mode: ThemeMode
  isDark: boolean
  colors: ThemeColors
  setMode: (mode: ThemeMode) => void
  toggleTheme: () => void
}

const ThemeContext = createContext<ThemeContextValue | null>(null)

export function ThemeProvider({ children }: { children: ReactNode }) {
  const system = useSystemColorScheme()
  const { setColorScheme } = useNativeWindColorScheme()
  const [mode, setModeState] = useState<ThemeMode>(system === 'dark' ? 'dark' : 'light')

  useEffect(() => {
    void SecureStore.getItemAsync(THEME_STORAGE_KEY)
      .then((saved) => {
        if (saved === 'light' || saved === 'dark') {
          setModeState(saved)
          setColorScheme(saved)
        } else {
          setColorScheme(system === 'dark' ? 'dark' : 'light')
        }
      })
      .catch(() => {
        setColorScheme(system === 'dark' ? 'dark' : 'light')
      })
  }, [setColorScheme, system])

  const setMode = (next: ThemeMode) => {
    setModeState(next)
    setColorScheme(next)
    void SecureStore.setItemAsync(THEME_STORAGE_KEY, next).catch(() => {})
  }

  const value = useMemo<ThemeContextValue>(
    () => ({
      mode,
      isDark: mode === 'dark',
      colors: mode === 'dark' ? DARK_COLORS : LIGHT_COLORS,
      setMode,
      toggleTheme: () => setMode(mode === 'dark' ? 'light' : 'dark'),
    }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [mode],
  )

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>
}

export function useAppTheme(): ThemeContextValue {
  const ctx = useContext(ThemeContext)
  if (!ctx) throw new Error('useAppTheme must be used inside ThemeProvider')
  return ctx
}
