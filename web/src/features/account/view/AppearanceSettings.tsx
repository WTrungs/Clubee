import { Check } from 'lucide-react'
import { cn } from '@/shared/lib/cn'
import { ACCENTS, THEME_MODES, useTheme, type ThemeMode } from '@/shared/theme/themeContext'
import { accentLabels, accentSwatchClass, themeModeDescriptions, themeModeLabels } from '@/shared/theme/themeOptions'

const optionFrame =
  'cursor-pointer rounded-xl border bg-card transition-colors hover:bg-muted/60 has-[:checked]:border-primary has-[:checked]:ring-1 has-[:checked]:ring-primary has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-ring'

const previewTone: Record<ThemeMode, { page: string; bar: string; card: string; line: string }> = {
  light: { page: 'bg-preview-light-page', bar: 'bg-preview-light-surface', card: 'bg-preview-light-surface', line: 'border-preview-light-line' },
  dark: { page: 'bg-preview-dark-page', bar: 'bg-preview-dark-surface', card: 'bg-preview-dark-surface', line: 'border-preview-dark-line' },
  colorful: { page: 'bg-preview-light-page', bar: 'bg-shell', card: 'bg-preview-light-surface', line: 'border-preview-light-line' },
}

function ModePreview({ mode }: { mode: ThemeMode }) {
  const tone = previewTone[mode]
  return (
    <span aria-hidden className={cn('flex h-20 overflow-hidden rounded-lg border', tone.page, tone.line)}>
      <span className={cn('w-1/4 border-r', tone.bar, tone.line)} />
      <span className="flex flex-1 flex-col">
        <span className={cn('h-4 border-b', tone.bar, tone.line)} />
        <span className="flex flex-1 flex-col gap-1.5 p-2">
          <span className={cn('h-6 rounded-md', tone.card)} />
          <span className="h-2 w-1/2 rounded-full bg-primary" />
        </span>
      </span>
    </span>
  )
}

export function AppearanceSettings() {
  const { mode, accent, setMode, setAccent } = useTheme()
  return (
    <div className="space-y-8">
      <section aria-labelledby="appearance-mode-title">
        <h2 id="appearance-mode-title" className="text-base font-semibold">
          Chế độ
        </h2>
        <p className="mt-1 text-sm text-muted-foreground">Lưu trên trình duyệt này, không đổi trên máy khác.</p>
        <div role="radiogroup" aria-labelledby="appearance-mode-title" className="mt-4 grid gap-3 sm:grid-cols-3">
          {THEME_MODES.map((option) => (
            <label key={option} className={cn(optionFrame, 'flex flex-col gap-3 p-3')}>
              <input type="radio" name="theme-mode" value={option} checked={mode === option} onChange={() => setMode(option)} className="sr-only" />
              <ModePreview mode={option} />
              <span className="flex items-start justify-between gap-2">
                <span className="min-w-0">
                  <span className="block text-sm font-semibold">{themeModeLabels[option]}</span>
                  <span className="block text-xs text-muted-foreground">{themeModeDescriptions[option]}</span>
                </span>
                {mode === option && <Check aria-hidden className="size-4 shrink-0 text-primary" />}
              </span>
            </label>
          ))}
        </div>
      </section>

      <section aria-labelledby="appearance-accent-title">
        <h2 id="appearance-accent-title" className="text-base font-semibold">
          Màu nhấn
        </h2>
        <p className="mt-1 text-sm text-muted-foreground">Màu của nút chính, mục đang chọn và viền khi dùng bàn phím.</p>
        <div role="radiogroup" aria-labelledby="appearance-accent-title" className="mt-4 grid grid-cols-3 gap-3 sm:grid-cols-6">
          {ACCENTS.map((option) => (
            <label key={option} className={cn(optionFrame, 'flex flex-col items-center gap-2 px-2 py-3 text-center text-sm font-medium')}>
              <input type="radio" name="theme-accent" value={option} checked={accent === option} onChange={() => setAccent(option)} className="sr-only" />
              <span aria-hidden className={cn('inline-flex size-8 items-center justify-center rounded-full text-primary-foreground', accentSwatchClass[option])}>
                {accent === option && <Check className="size-4" />}
              </span>
              {accentLabels[option]}
            </label>
          ))}
        </div>
      </section>
    </div>
  )
}
