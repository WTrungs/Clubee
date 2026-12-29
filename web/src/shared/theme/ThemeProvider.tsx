import { useEffect, useMemo, useState, type ReactNode } from 'react'
import {
  ACCENT_STORAGE_KEY,
  applyTheme,
  readStoredAccent,
  readStoredMode,
  schemeOf,
  THEME_STORAGE_KEY,
  ThemeContext,
  type Accent,
  type ThemeMode,
} from './themeContext'

export function ThemeProvider({ children }: { children: ReactNode }) {
  const [mode, setMode] = useState<ThemeMode>(readStoredMode)
  const [accent, setAccent] = useState<Accent>(readStoredAccent)

  useEffect(() => {
    applyTheme(document.documentElement, mode, accent)
    try {
      localStorage.setItem(THEME_STORAGE_KEY, mode)
      localStorage.setItem(ACCENT_STORAGE_KEY, accent)
    } catch {
      // Private mode may block storage; the theme still applies for this visit.
    }
  }, [mode, accent])

  const value = useMemo(() => ({ mode, accent, scheme: schemeOf(mode), setMode, setAccent }), [mode, accent])

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>
}
