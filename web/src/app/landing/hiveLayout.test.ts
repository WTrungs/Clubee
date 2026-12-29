import { describe, expect, it } from 'vitest'
import { buildHive, damp, IDLE_LIFT, IDLE_SWAY, idleLift, idleSway, introProgress, introTotal, isSettled, MAX_TILT, pointerTilt, scrollProgress } from './hiveLayout'

describe('buildHive', () => {
  const spacing = 1.2
  const cells = buildHive(2, spacing)

  it('builds one centre cell, six in the first ring and twelve in the second', () => {
    expect(cells).toHaveLength(19)
    expect(cells.filter((cell) => cell.ring === 0)).toHaveLength(1)
    expect(cells.filter((cell) => cell.ring === 1)).toHaveLength(6)
    expect(cells.filter((cell) => cell.ring === 2)).toHaveLength(12)
  })

  it('puts the centre cell at the origin and no two cells in the same place', () => {
    expect(cells[0]).toMatchObject({ x: 0, z: 0, ring: 0 })
    const keys = new Set(cells.map((cell) => `${cell.x.toFixed(4)}:${cell.z.toFixed(4)}`))
    expect(keys.size).toBe(cells.length)
  })

  it('keeps every first-ring cell exactly one neighbour step from the centre', () => {
    for (const cell of cells.filter((item) => item.ring === 1)) {
      expect(Math.hypot(cell.x, cell.z)).toBeCloseTo(spacing * Math.sqrt(3), 6)
    }
  })

  it('gives every cell at least two neighbours one step away, so the hive has no loose cells', () => {
    const step = spacing * Math.sqrt(3)
    for (const cell of cells) {
      const neighbours = cells.filter((other) => other !== cell && Math.abs(Math.hypot(other.x - cell.x, other.z - cell.z) - step) < 1e-6)
      expect(neighbours.length).toBeGreaterThanOrEqual(2)
    }
  })
})

describe('intro', () => {
  const cells = buildHive(2, 1)

  it('raises the centre first and finishes every cell by the total time', () => {
    const centre = cells.find((cell) => cell.ring === 0)
    const outer = cells.findLast((cell) => cell.ring === 2)
    if (!centre || !outer) throw new Error('hive is missing a ring')
    expect(introProgress(centre, 0)).toBe(0)
    expect(introProgress(centre, 0.2)).toBeGreaterThan(introProgress(outer, 0.2))
    for (const cell of cells) expect(introProgress(cell, introTotal(cells))).toBe(1)
  })
})

describe('scrollProgress', () => {
  it('stays between 0 and 1', () => {
    expect(scrollProgress(100, 600)).toBe(0)
    expect(scrollProgress(0, 600)).toBe(0)
    expect(scrollProgress(-300, 600)).toBe(0.5)
    expect(scrollProgress(-5000, 600)).toBe(1)
    expect(scrollProgress(-100, 0)).toBe(0)
  })
})

describe('pointerTilt', () => {
  const rect = { left: 100, top: 50, width: 400, height: 200 }

  it('is level at the centre and never passes the maximum angle', () => {
    expect(pointerTilt(300, 150, rect)).toEqual({ x: 0, y: 0 })
    expect(pointerTilt(500, 250, rect)).toEqual({ x: MAX_TILT, y: MAX_TILT })
    expect(pointerTilt(-2000, -2000, rect)).toEqual({ x: -MAX_TILT, y: -MAX_TILT })
    expect(pointerTilt(0, 0, { ...rect, width: 0 })).toEqual({ x: 0, y: 0 })
  })
})

describe('idle motion', () => {
  const cells = buildHive(2, 1.08)
  const times = Array.from({ length: 200 }, (_, index) => index * 0.1)

  it('never lifts a cell or turns the hive past its limit', () => {
    for (const time of times) {
      expect(Math.abs(idleSway(time))).toBeLessThanOrEqual(IDLE_SWAY)
      for (const cell of cells) expect(Math.abs(idleLift(cell, time))).toBeLessThanOrEqual(IDLE_LIFT)
    }
  })

  it('starts level and spreads from the centre, so each ring rises at its own time', () => {
    const [centre, inner] = [cells.find((cell) => cell.ring === 0), cells.find((cell) => cell.ring === 1)]
    if (!centre || !inner) throw new Error('hive is missing a ring')
    expect(idleSway(0)).toBe(0)
    expect(idleLift(centre, 0)).toBeCloseTo(0, 10)
    const peakOf = (cell: typeof centre) => times.reduce((best, time) => (time < 4.5 && idleLift(cell, time) > idleLift(cell, best) ? time : best), 0)
    expect(peakOf(centre)).toBeLessThan(peakOf(inner))
  })
})

describe('damp', () => {
  it('moves toward the target and settles', () => {
    let value = 0
    for (let frame = 0; frame < 240; frame++) value = damp(value, 1, 6, 1 / 60)
    expect(isSettled(value, 1)).toBe(true)
    expect(damp(0, 1, 6, 1 / 60)).toBeGreaterThan(0)
    expect(damp(0, 1, 6, 1 / 60)).toBeLessThan(1)
  })
})
