import { describe, expect, it } from 'vitest'
import { legacyTransactionRedirect, transactionPath } from './financePaths'

describe('đường dẫn trang chi tiết giao dịch', () => {
  it('kèm quỹ đang xem khi có', () => {
    expect(transactionPath('c-guitar', 'tx-1')).toBe('/clubs/c-guitar/finance/transactions/tx-1')
    expect(transactionPath('c-guitar', 'tx-1', 'f-winter')).toBe('/clubs/c-guitar/finance/transactions/tx-1?fund=f-winter')
  })

  it('link cũ ?tx= ở tab Quỹ của sự kiện chuyển sang trang giao dịch, quay lại đúng tab', () => {
    expect(legacyTransactionRedirect('c-guitar', '/clubs/c-guitar/events/e-winter', '?tab=fund&tx=tx-9', 'f-winter')).toEqual({
      to: '/clubs/c-guitar/finance/transactions/tx-9?fund=f-winter',
      returnTo: '/clubs/c-guitar/events/e-winter?tab=fund',
    })
    expect(legacyTransactionRedirect('c-guitar', '/clubs/c-guitar/finance', '?tx=tx-2', null)).toEqual({
      to: '/clubs/c-guitar/finance/transactions/tx-2',
      returnTo: '/clubs/c-guitar/finance',
    })
    expect(legacyTransactionRedirect('c-guitar', '/clubs/c-guitar/finance', '?view=dues', null)).toBeNull()
  })
})
