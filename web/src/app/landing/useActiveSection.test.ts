import { describe, expect, it } from 'vitest'
import { pickActiveSection } from './useActiveSection'

const viewport = { headerBottom: 64, height: 864, atEnd: false }

describe('pickActiveSection', () => {
  it('starts on the first section at the top of the page', () => {
    expect(pickActiveSection([64, 740, 1600, 2050], viewport)).toBe(0)
  })

  it('moves on once a section passes the reading line, not when it first shows up', () => {
    expect(pickActiveSection([-300, 500, 1300, 1750], viewport)).toBe(0)
    expect(pickActiveSection([-436, 304, 1100, 1550], viewport)).toBe(1)
    expect(pickActiveSection([-1500, -800, 64, 510], viewport)).toBe(2)
  })

  it('picks the last section at the end of the page, even on a screen too tall to scroll it up', () => {
    expect(pickActiveSection([-1055, -380, 480, 906], { headerBottom: 64, height: 2000, atEnd: true })).toBe(3)
  })

  it('keeps the first section when every section is still below the line or missing', () => {
    expect(pickActiveSection([700, 1400], viewport)).toBe(0)
    expect(pickActiveSection([Number.POSITIVE_INFINITY], viewport)).toBe(0)
  })
})
