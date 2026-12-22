import { describe, expect, it } from 'vitest'
import { parseHexColor, parseSceneColors } from './useSceneColors'

describe('parseHexColor', () => {
  it('reads six and three digit hex tokens', () => {
    expect(parseHexColor(' #0b5fbf ')).toBe(0x0b5fbf)
    expect(parseHexColor('#FFF')).toBe(0xffffff)
  })

  it('refuses values the scene cannot paint', () => {
    expect(parseHexColor('rgb(255 255 255 / 0.12)')).toBeNull()
    expect(parseHexColor('')).toBeNull()
  })
})

describe('parseSceneColors', () => {
  it('maps the core, inner, outer and edge colours in order', () => {
    expect(parseSceneColors('#0f1b33|#0b5fbf|#eef1f5|#dce1e8')).toEqual({ core: 0x0f1b33, inner: 0x0b5fbf, outer: 0xeef1f5, edge: 0xdce1e8 })
  })

  it('gives up when any token is missing so the scene keeps its last colours', () => {
    expect(parseSceneColors('#0f1b33|#0b5fbf||#dce1e8')).toBeNull()
    expect(parseSceneColors('')).toBeNull()
  })
})
