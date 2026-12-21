import { useMemo, useSyncExternalStore } from 'react'

export interface SceneColors {
  brand: number
  primary: number
  muted: number
  border: number
}

const TOKENS: Record<keyof SceneColors, string> = {
  brand: '--brand',
  primary: '--primary',
  muted: '--muted',
  border: '--border',
}

const WATCHED_ATTRIBUTES = ['class', 'data-accent', 'data-shell']

export function parseHexColor(value: string): number | null {
  const hex = value.trim().replace(/^#/, '')
  if (/^[0-9a-f]{6}$/i.test(hex)) return Number.parseInt(hex, 16)
  if (/^[0-9a-f]{3}$/i.test(hex)) return Number.parseInt([...hex].map((digit) => digit + digit).join(''), 16)
  return null
}

export function parseSceneColors(snapshot: string): SceneColors | null {
  const values = snapshot.split('|')
  if (values.length !== 4) return null
  const [brand, primary, muted, border] = values.map(parseHexColor)
  if (brand == null || primary == null || muted == null || border == null) return null
  return { brand, primary, muted, border }
}

function readSnapshot(): string {
  const style = getComputedStyle(document.documentElement)
  return Object.values(TOKENS)
    .map((token) => style.getPropertyValue(token).trim())
    .join('|')
}

function subscribe(onChange: () => void): () => void {
  const observer = new MutationObserver(onChange)
  observer.observe(document.documentElement, { attributes: true, attributeFilter: WATCHED_ATTRIBUTES })
  return () => observer.disconnect()
}

export function useSceneColors(): SceneColors | null {
  const snapshot = useSyncExternalStore(subscribe, readSnapshot, () => '')
  return useMemo(() => parseSceneColors(snapshot), [snapshot])
}
