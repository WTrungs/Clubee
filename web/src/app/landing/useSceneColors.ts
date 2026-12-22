import { useMemo, useSyncExternalStore } from 'react'

export interface SceneColors {
  core: number
  inner: number
  outer: number
  edge: number
}

const TOKENS: Record<keyof SceneColors, string> = {
  core: '--hive-core',
  inner: '--hive-inner',
  outer: '--hive-outer',
  edge: '--hive-edge',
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
  const [core, inner, outer, edge] = values.map(parseHexColor)
  if (core == null || inner == null || outer == null || edge == null) return null
  return { core, inner, outer, edge }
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
