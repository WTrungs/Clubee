import { afterEach, describe, expect, it } from 'vitest'
import { ACCENT_STORAGE_KEY, applyTheme, readStoredAccent, readStoredMode, schemeOf, THEME_STORAGE_KEY } from './themeContext'

describe('stored theme', () => {
  afterEach(() => localStorage.clear())

  it('reads the saved mode and accent', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'colorful')
    localStorage.setItem(ACCENT_STORAGE_KEY, 'rose')
    expect(readStoredMode()).toBe('colorful')
    expect(readStoredAccent()).toBe('rose')
  })

  it('falls back to light and blue for missing or unknown values', () => {
    expect(readStoredMode()).toBe('light')
    expect(readStoredAccent()).toBe('blue')
    localStorage.setItem(THEME_STORAGE_KEY, 'sepia')
    localStorage.setItem(ACCENT_STORAGE_KEY, 'gold')
    expect(readStoredMode()).toBe('light')
    expect(readStoredAccent()).toBe('blue')
  })

  it('keeps reading the value saved before the colorful mode existed', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'dark')
    expect(readStoredMode()).toBe('dark')
  })

  it('maps every mode to the light or dark scheme that libraries understand', () => {
    expect(schemeOf('light')).toBe('light')
    expect(schemeOf('dark')).toBe('dark')
    expect(schemeOf('colorful')).toBe('light')
  })
})

describe('applyTheme', () => {
  it('sets the dark class, the accent and the tinted shell on the root element', () => {
    const root = document.createElement('html')
    applyTheme(root, 'colorful', 'green')
    expect(root.dataset.shell).toBe('tinted')
    expect(root.dataset.accent).toBe('green')
    expect(root.classList.contains('dark')).toBe(false)

    applyTheme(root, 'dark', 'blue')
    expect(root.dataset.shell).toBeUndefined()
    expect(root.dataset.accent).toBe('blue')
    expect(root.classList.contains('dark')).toBe(true)

    applyTheme(root, 'light', 'teal')
    expect(root.classList.contains('dark')).toBe(false)
    expect(root.dataset.shell).toBeUndefined()
  })
})
