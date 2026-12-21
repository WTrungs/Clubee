export interface HiveCell {
  q: number
  r: number
  ring: number
  index: number
  x: number
  z: number
}

const AXIAL_DIRECTIONS: readonly (readonly [number, number])[] = [
  [1, 0],
  [1, -1],
  [0, -1],
  [-1, 0],
  [-1, 1],
  [0, 1],
]

export function axialToPoint(q: number, r: number, spacing: number): { x: number; z: number } {
  return { x: spacing * Math.sqrt(3) * (q + r / 2), z: spacing * 1.5 * r }
}

export function buildHive(rings: number, spacing: number): HiveCell[] {
  const cells: HiveCell[] = [{ q: 0, r: 0, ring: 0, index: 0, ...axialToPoint(0, 0, spacing) }]
  for (let ring = 1; ring <= rings; ring++) {
    let q = -ring
    let r = ring
    let index = 0
    for (const [dq, dr] of AXIAL_DIRECTIONS) {
      for (let step = 0; step < ring; step++) {
        cells.push({ q, r, ring, index, ...axialToPoint(q, r, spacing) })
        index++
        q += dq
        r += dr
      }
    }
  }
  return cells
}

export const clamp = (value: number, min = 0, max = 1) => Math.min(max, Math.max(min, value))

export const easeOutCubic = (t: number) => 1 - (1 - clamp(t)) ** 3

export const INTRO_DURATION = 0.55
const RING_DELAY = 0.14
const STEP_DELAY = 0.012

export const introDelay = (cell: Pick<HiveCell, 'ring' | 'index'>) => cell.ring * RING_DELAY + cell.index * STEP_DELAY

export const introProgress = (cell: Pick<HiveCell, 'ring' | 'index'>, elapsed: number) =>
  easeOutCubic((elapsed - introDelay(cell)) / INTRO_DURATION)

export const introTotal = (cells: readonly Pick<HiveCell, 'ring' | 'index'>[]) =>
  Math.max(0, ...cells.map(introDelay)) + INTRO_DURATION

export function scrollProgress(heroTop: number, heroHeight: number): number {
  if (heroHeight <= 0) return 0
  return clamp(-heroTop / heroHeight)
}

export const MAX_TILT = (8 * Math.PI) / 180

export function pointerTilt(pointerX: number, pointerY: number, rect: { left: number; top: number; width: number; height: number }) {
  if (rect.width <= 0 || rect.height <= 0) return { x: 0, y: 0 }
  const nx = clamp(((pointerX - rect.left) / rect.width) * 2 - 1, -1, 1)
  const ny = clamp(((pointerY - rect.top) / rect.height) * 2 - 1, -1, 1)
  return { x: ny * MAX_TILT, y: nx * MAX_TILT }
}

export const damp = (current: number, target: number, lambda: number, dt: number) => current + (target - current) * (1 - Math.exp(-lambda * dt))

export const SETTLE_EPSILON = 1e-4

export const isSettled = (current: number, target: number) => Math.abs(current - target) < SETTLE_EPSILON
