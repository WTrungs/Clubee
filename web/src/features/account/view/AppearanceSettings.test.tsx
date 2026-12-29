import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { ThemeProvider } from '@/shared/theme/ThemeProvider'
import { AppearanceSettings } from './AppearanceSettings'

function renderSettings() {
  return render(
    <ThemeProvider>
      <AppearanceSettings />
    </ThemeProvider>,
  )
}

describe('AppearanceSettings', () => {
  afterEach(() => {
    localStorage.clear()
    const root = document.documentElement
    root.classList.remove('dark')
    delete root.dataset.shell
    delete root.dataset.accent
  })

  it('switches to the colorful mode and keeps the choice', async () => {
    const user = userEvent.setup()
    renderSettings()
    expect(screen.getByRole('radio', { name: /^Sáng/ })).toBeChecked()

    await user.click(screen.getByRole('radio', { name: /^Nhiều màu/ }))

    expect(screen.getByRole('radio', { name: /^Nhiều màu/ })).toBeChecked()
    expect(document.documentElement.dataset.shell).toBe('tinted')
    expect(localStorage.getItem('clubee.theme')).toBe('colorful')
  })

  it('changes the accent color', async () => {
    const user = userEvent.setup()
    renderSettings()
    expect(screen.getByRole('radio', { name: 'Xanh dương' })).toBeChecked()

    await user.click(screen.getByRole('radio', { name: 'Xanh lá' }))

    expect(screen.getByRole('radio', { name: 'Xanh lá' })).toBeChecked()
    expect(document.documentElement.dataset.accent).toBe('green')
    expect(localStorage.getItem('clubee.accent')).toBe('green')
  })

  it('uses the dark class for the dark mode', async () => {
    const user = userEvent.setup()
    renderSettings()

    await user.click(screen.getByRole('radio', { name: /^Tối/ }))

    expect(document.documentElement.classList.contains('dark')).toBe(true)
    expect(document.documentElement.dataset.shell).toBeUndefined()
  })
})
