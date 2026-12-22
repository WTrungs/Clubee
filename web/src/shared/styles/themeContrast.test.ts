import { describe, expect, it } from 'vitest'
import { ACCENTS, type Accent } from '@/shared/theme/themeContext'
import css from './theme.css?raw'

interface Rgba {
  r: number
  g: number
  b: number
  a: number
}

type Tokens = Record<string, string>

function blockOf(selector: string): Tokens {
  const start = css.indexOf(`${selector} {`)
  if (start < 0) throw new Error(`Missing block ${selector}`)
  const body = css.slice(css.indexOf('{', start) + 1, css.indexOf('}', start))
  return Object.fromEntries([...body.matchAll(/(--[\w-]+):\s*([^;]+);/g)].map((match) => [match[1] ?? '', (match[2] ?? '').trim()]))
}

function resolve(tokens: Tokens, name: string): string {
  const value = tokens[name]
  if (value === undefined) throw new Error(`Missing token ${name}`)
  const reference = /^var\((--[\w-]+)\)$/.exec(value)
  return reference?.[1] ? resolve(tokens, reference[1]) : value
}

function parse(value: string): Rgba {
  const hex = /^#([0-9a-f]{6})$/i.exec(value)
  if (hex?.[1]) {
    const number = Number.parseInt(hex[1], 16)
    return { r: (number >> 16) & 255, g: (number >> 8) & 255, b: number & 255, a: 1 }
  }
  const rgb = /^rgb\((\d+) (\d+) (\d+)(?: \/ ([\d.]+))?\)$/.exec(value)
  if (rgb) return { r: Number(rgb[1]), g: Number(rgb[2]), b: Number(rgb[3]), a: rgb[4] ? Number(rgb[4]) : 1 }
  throw new Error(`Unsupported color ${value}`)
}

const color = (tokens: Tokens, name: string) => parse(resolve(tokens, name))

function over(top: Rgba, bottom: Rgba): Rgba {
  const mix = (front: number, back: number) => front * top.a + back * (1 - top.a)
  return { r: mix(top.r, bottom.r), g: mix(top.g, bottom.g), b: mix(top.b, bottom.b), a: 1 }
}

function luminance({ r, g, b }: Rgba): number {
  const channel = (value: number) => {
    const scaled = value / 255
    return scaled <= 0.03928 ? scaled / 12.92 : ((scaled + 0.055) / 1.055) ** 2.4
  }
  return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
}

function contrast(first: Rgba, second: Rgba): number {
  const one = luminance(first)
  const two = luminance(second)
  return (Math.max(one, two) + 0.05) / (Math.min(one, two) + 0.05)
}

const lightBase = blockOf(':root')
const darkBase = { ...lightBase, ...blockOf('.dark') }
const shellBlock = blockOf(":root[data-shell='tinted'] .shell-surface")

const lightTokens = (accent: Accent): Tokens => (accent === 'blue' ? lightBase : { ...lightBase, ...blockOf(`:root[data-accent='${accent}']`) })
const darkTokens = (accent: Accent): Tokens =>
  accent === 'blue' ? darkBase : { ...darkBase, ...blockOf(`:root[data-accent='${accent}']`), ...blockOf(`.dark[data-accent='${accent}']`) }

describe.each(ACCENTS)('accent %s', (accent) => {
  it('keeps text readable in the light mode', () => {
    const tokens = lightTokens(accent)
    expect(contrast(color(tokens, '--primary-foreground'), color(tokens, '--primary'))).toBeGreaterThanOrEqual(4.5)
    expect(contrast(color(tokens, '--primary'), color(tokens, '--background'))).toBeGreaterThanOrEqual(4.5)
    expect(contrast(color(tokens, '--on-primary-soft'), color(tokens, '--primary-soft'))).toBeGreaterThanOrEqual(4.5)
  })

  it('keeps text readable in the dark mode', () => {
    const tokens = darkTokens(accent)
    const card = color(tokens, '--card')
    expect(contrast(color(tokens, '--primary-foreground'), color(tokens, '--primary'))).toBeGreaterThanOrEqual(4.5)
    expect(contrast(color(tokens, '--primary'), card)).toBeGreaterThanOrEqual(4.5)
    expect(contrast(color(tokens, '--on-primary-soft'), over(color(tokens, '--primary-soft'), card))).toBeGreaterThanOrEqual(4.5)
  })

  it('keeps every hive cell apart from the dark page and from its own outline', () => {
    const tokens = darkTokens(accent)
    for (const cell of ['--hive-core', '--hive-inner', '--hive-outer']) {
      expect(contrast(color(tokens, cell), color(tokens, '--background'))).toBeGreaterThanOrEqual(3)
      expect(contrast(color(tokens, cell), color(tokens, '--hive-edge'))).toBeGreaterThanOrEqual(3)
    }
  })

  it('keeps the tinted sidebar and header readable in the colorful mode', () => {
    const tokens = { ...lightTokens(accent), ...shellBlock }
    const shell = color(tokens, '--card')
    expect(contrast(color(tokens, '--foreground'), shell)).toBeGreaterThanOrEqual(7)
    expect(contrast(over(color(tokens, '--muted-foreground'), shell), shell)).toBeGreaterThanOrEqual(4.5)
    expect(contrast(color(tokens, '--on-primary-soft'), over(color(tokens, '--primary-soft'), shell))).toBeGreaterThanOrEqual(4.5)
    expect(contrast(color(tokens, '--primary-foreground'), color(tokens, '--primary'))).toBeGreaterThanOrEqual(7)
    expect(contrast(color(tokens, '--destructive'), shell)).toBeGreaterThanOrEqual(3)
    expect(contrast(color(tokens, '--destructive-foreground'), color(tokens, '--destructive'))).toBeGreaterThanOrEqual(4.5)
  })
})
