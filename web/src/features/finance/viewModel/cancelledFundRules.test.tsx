import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { eventFundId, generalFundId } from '@/api/mocks/seed/financeSeed'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { eventRepository } from '@/features/event/model/eventRepository'
import { createTestWrapper, signInAs } from '@/testUtils'
import { advanceRepository } from '../model/advanceRepository'
import { financeRepository } from '../model/financeRepository'
import { useProposeExpenseViewModel } from './useProposeExpenseViewModel'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const acoustic = eventFundId('e-acoustic-sep')

describe('quỹ của sự kiện đã hủy (FR-EVT-15, FR-FIN-11)', () => {
  it('chỉ nhận khoản chi Hoàn trả, không nhận tạm ứng mới; Quỹ chung không bị ảnh hưởng', async () => {
    signInAs('u-anh')
    const fund = await financeRepository.fund('c-guitar', acoustic)
    expect(fund.refundOnly).toBe(true)
    expect(fund.allowedActions).toContain('PROPOSE_EXPENSE')
    expect(fund.allowedActions).not.toContain('PROPOSE_ADVANCE')
    expect((await financeRepository.fund('c-guitar', generalFundId('c-guitar'))).refundOnly).toBe(false)

    const venue = await fail(financeRepository.create('c-guitar', { fundId: acoustic, type: 'EXPENSE', amount: 100_000, category: 'VENUE', description: 'Thuê thêm loa', attachmentIds: [] }))
    expect(venue).toMatchObject({ status: 422, code: 'EVENT_CANCELLED' })
    const refund = await financeRepository.create('c-guitar', { fundId: acoustic, type: 'EXPENSE', amount: 200_000, category: 'REFUND', description: 'Hoàn tài trợ nhà sách Trẻ', attachmentIds: [] })
    expect(refund).toMatchObject({ status: 'PROPOSED', category: 'REFUND' })

    const advance = await fail(advanceRepository.propose('c-guitar', { fundId: acoustic, amount: 100_000, purpose: 'Mua nước cho buổi họp', category: 'FOOD', settleBy: vnDate(7) }))
    expect(advance).toMatchObject({ status: 422, code: 'EVENT_CANCELLED' })
  })

  it('hủy sự kiện đang mở đăng ký thì quỹ chuyển sang chỉ nhận Hoàn trả', async () => {
    signInAs('u-anh')
    const winter = await eventRepository.get('c-guitar', 'e-winter')
    expect((await financeRepository.fund('c-guitar', eventFundId('e-winter'))).refundOnly).toBe(false)
    await eventRepository.transition('c-guitar', 'e-winter', { action: 'CANCEL', reason: 'Hội trường bị thu hồi.', version: winter.version })
    expect((await financeRepository.fund('c-guitar', eventFundId('e-winter'))).refundOnly).toBe(true)
    expect(db.events.find((event) => event.id === 'e-winter')?.status).toBe('CANCELLED')
  })

  it('form ghi hoàn trả chọn sẵn và chỉ cho hạng mục Hoàn trả', async () => {
    signInAs('u-mai')
    const club = await clubRepository.getClub('c-guitar')
    const { wrapper: Base } = createTestWrapper('/clubs/c-guitar/finance')
    const wrapper = ({ children }: { children: ReactNode }) => (
      <Base>
        <ClubContext.Provider value={{ clubId: 'c-guitar', club }}>{children}</ClubContext.Provider>
      </Base>
    )
    let done = false
    const { result } = renderHook(() => useProposeExpenseViewModel({ id: acoustic, receiptThreshold: 200_000, refundOnly: true }, () => (done = true)), { wrapper })
    expect(result.current.categories).toEqual(['REFUND'])
    expect(result.current.form.getValues('category')).toBe('REFUND')
    act(() => {
      result.current.form.setValue('amount', '200.000')
      result.current.form.setValue('description', 'Hoàn tài trợ nhà sách Trẻ')
    })
    await act(() => result.current.submit())
    await waitFor(() => expect(done).toBe(true))
    expect(db.transactions.at(-1)).toMatchObject({ fundId: acoustic, category: 'REFUND', status: 'PROPOSED' })
  })
})
