import { describe, expect, it } from 'vitest'
import { presidencyTransferSchema } from './presidencyTransferSchema'

describe('presidencyTransferSchema', () => {
  it('trims and accepts the inclusive reason limits', () => {
    expect(presidencyTransferSchema.parse({ reason: '  abcde  ' }).reason).toBe('abcde')
    expect(presidencyTransferSchema.safeParse({ reason: 'a'.repeat(500) }).success).toBe(true)
  })
  it('rejects blank, too short and too long reasons', () => {
    for (const reason of ['', '    ', 'abcd', 'a'.repeat(501)]) expect(presidencyTransferSchema.safeParse({ reason }).success).toBe(false)
  })
})
