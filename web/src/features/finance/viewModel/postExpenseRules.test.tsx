import { act, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import type { ReactNode } from 'react'
import { describe, expect, it, vi } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { fundBalance } from '@/api/mocks/mockFinance'
import { vnDate } from '@/api/mocks/mockTime'
import { eventFundId, generalFundId } from '@/api/mocks/seed/financeSeed'
import { server } from '@/api/mocks/server'
import { notificationRepository } from '@/features/notification/model/notificationRepository'
import { createTestWrapper, signInAs } from '@/testUtils'
import { financeRepository } from '../model/financeRepository'
import { financeQueryKeys } from './financeQueryKeys'
import { postExpenseSchema, postingOutcome } from './financeSchemas'
import { usePostExpenseViewModel } from './usePostExpenseViewModel'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const guitar = generalFundId('c-guitar')
const receiptFor = (userId: string, id = `r-${userId}`) => {
  db.attachments.push({ id, name: `${id}.pdf`, size: 1000, contentType: 'application/pdf', uploadedBy: userId, uploadedAt: vnDate(0), voucherClubId: 'c-guitar' })
  return id
}
const titlesOf = async (userId: string) => {
  signInAs(userId)
  return (await notificationRepository.list({ category: 'FINANCE', size: 50 })).content.map((item) => item.title)
}

describe('số ghi sổ theo số thực chi (FR-FIN-04)', () => {
  it('ghi đúng số thực chi khi bằng hoặc ít hơn; vượt thì ghi số đã duyệt, phần vượt tách riêng', () => {
    expect(postingOutcome(180_000, 180_000)).toEqual({ kind: 'EXACT', recorded: 180_000, excess: 0 })
    expect(postingOutcome(180_000, 150_000)).toEqual({ kind: 'UNDER', recorded: 150_000, excess: 0 })
    expect(postingOutcome(180_000, 260_000)).toEqual({ kind: 'OVER', recorded: 180_000, excess: 80_000 })
  })

  it('ngày chi từ ngày đề xuất tới hôm nay', () => {
    const schema = postExpenseSchema('2026-12-05', '2026-12-01')
    const values = (spentDate: string) => schema.safeParse({ actualAmount: '100.000', spentDate, note: '' }).success
    expect(values('05/12/2026')).toBe(true)
    expect(values('01/12/2026')).toBe(true)
    expect(values('06/12/2026')).toBe(false)
    expect(values('30/11/2026')).toBe(false)
    expect(schema.safeParse({ actualAmount: '100.000', spentDate: '05/12/2026', note: 'x'.repeat(501) }).success).toBe(false)
  })
})

describe('ghi sổ khoản chi qua API (FR-FIN-04, BR-FIN-03, BR-FIN-08)', () => {
  it('chi ít hơn số đã duyệt: sổ ghi số thực chi, giữ lại số đã duyệt và ghi chú', async () => {
    signInAs('u-mai')
    const capo = await financeRepository.transaction('c-guitar', 'tx-capo')
    const posted = await financeRepository.transition('c-guitar', capo.id, { action: 'POST', version: capo.version, actualAmount: 150_000, spentOn: vnDate(-1), note: 'Cửa hàng giảm giá.' })
    expect(posted).toMatchObject({ status: 'POSTED', amount: 150_000, approvedAmount: 180_000, actualAmount: 150_000, occurredOn: vnDate(-1), postNote: 'Cửa hàng giảm giá.', supplements: [] })
    expect(fundBalance(guitar)).toBe(5_320_000)
  })

  it('số thực chi trên ngưỡng phải có hóa đơn; chi vượt sinh khoản bổ sung đứng tên người đề xuất', async () => {
    signInAs('u-mai')
    const capo = await financeRepository.transaction('c-guitar', 'tx-capo')
    const missing = await fail(financeRepository.transition('c-guitar', capo.id, { action: 'POST', version: capo.version, actualAmount: 260_000 }))
    expect(missing?.fieldErrors).toEqual([{ field: 'receiptIds', message: 'Số thực chi trên 200.000 đ phải có hóa đơn, chứng từ.' }])
    const posted = await financeRepository.transition('c-guitar', capo.id, { action: 'POST', version: capo.version, actualAmount: 260_000, receiptIds: [receiptFor('u-mai')] })
    expect(posted).toMatchObject({ status: 'POSTED', amount: 180_000, approvedAmount: 180_000, actualAmount: 260_000, receipts: [{ id: 'r-u-mai' }] })
    expect(posted.supplements).toHaveLength(1)
    expect(fundBalance(guitar)).toBe(5_290_000)

    const supplementId = posted.supplements[0]?.id ?? ''
    const supplement = await financeRepository.transaction('c-guitar', supplementId)
    expect(supplement).toMatchObject({ status: 'PROPOSED', amount: 80_000, category: 'EQUIPMENT', description: 'Chi vượt: Mua capo và pick dự phòng', proposer: { id: 'u-long' }, supplementOf: { id: 'tx-capo' } })
    expect(await titlesOf('u-anh')).toContain('Khoản chi bổ sung cần duyệt: Mua capo và pick dự phòng')
    expect(await titlesOf('u-long')).toContain('Khoản chi của bạn vượt số đã duyệt: Mua capo và pick dự phòng')
    expect(await titlesOf('u-long')).not.toContain('Khoản chi bổ sung cần duyệt: Mua capo và pick dự phòng')

    signInAs('u-anh')
    expect((await financeRepository.transition('c-guitar', supplementId, { action: 'APPROVE', version: supplement.version })).status).toBe('APPROVED')
  })

  it('khoản bổ sung dùng hóa đơn đã nộp ở khoản gốc, không phải nộp lại', async () => {
    signInAs('u-mai')
    const capo = await financeRepository.transaction('c-guitar', 'tx-capo')
    const posted = await financeRepository.transition('c-guitar', capo.id, { action: 'POST', version: capo.version, actualAmount: 500_000, receiptIds: [receiptFor('u-mai')] })
    const supplementId = posted.supplements[0]?.id ?? ''
    signInAs('u-anh')
    const supplement = await financeRepository.transaction('c-guitar', supplementId)
    expect(supplement).toMatchObject({ amount: 320_000, receipts: [] })
    const approved = await financeRepository.transition('c-guitar', supplementId, { action: 'APPROVE', version: supplement.version })
    signInAs('u-mai')
    expect((await financeRepository.transition('c-guitar', supplementId, { action: 'POST', version: approved.version })).status).toBe('POSTED')
  })

  it('kiểm số dư theo số thực ghi: chi vượt số dư nhưng số đã duyệt còn đủ thì vẫn ghi sổ', async () => {
    const acoustic = eventFundId('e-acoustic-sep')
    signInAs('u-anh')
    const small = await financeRepository.create('c-guitar', { fundId: acoustic, type: 'EXPENSE', amount: 150_000, category: 'VENUE', description: 'Phí hủy hợp đồng sân khấu', attachmentIds: [] })
    signInAs('u-huy')
    const approved = await financeRepository.transition('c-guitar', small.id, { action: 'APPROVE', version: small.version })
    signInAs('u-mai')
    const posted = await financeRepository.transition('c-guitar', small.id, { action: 'POST', version: approved.version, actualAmount: 260_000, receiptIds: [receiptFor('u-mai')] })
    expect(posted).toMatchObject({ status: 'POSTED', amount: 150_000, actualAmount: 260_000 })
    expect(fundBalance(acoustic)).toBe(50_000)
  })

  it('chặn ngày chi sau hôm nay hoặc trước ngày đề xuất, và hóa đơn đã dùng ở khoản khác', async () => {
    signInAs('u-mai')
    const capo = await financeRepository.transaction('c-guitar', 'tx-capo')
    const future = await fail(financeRepository.transition('c-guitar', capo.id, { action: 'POST', version: capo.version, spentOn: vnDate(1) }))
    expect(future?.fieldErrors.map((error) => error.field)).toEqual(['spentOn'])
    const early = await fail(financeRepository.transition('c-guitar', capo.id, { action: 'POST', version: capo.version, spentOn: vnDate(-30) }))
    expect(early?.fieldErrors.map((error) => error.field)).toEqual(['spentOn'])
    const used = await fail(financeRepository.transition('c-guitar', capo.id, { action: 'POST', version: capo.version, receiptIds: ['f-fin-strings'] }))
    expect(used?.fieldErrors.map((error) => error.field)).toEqual(['receiptIds'])
    expect(db.transactions.find((transaction) => transaction.id === 'tx-capo')?.status).toBe('APPROVED')
  })
})

describe('hộp ghi sổ', () => {
  it('báo thiếu hóa đơn trước khi gọi máy chủ, nêu phần chi vượt, số dư luôn hỏi lại máy chủ', async () => {
    signInAs('u-mai')
    const { wrapper, queryClient } = createTestWrapper('/clubs/c-guitar/finance')
    const stale = await financeRepository.fund('c-guitar', guitar)
    queryClient.setQueryData(financeQueryKeys.fund('c-guitar', guitar), { ...stale, balance: 999 })
    const capo = await financeRepository.transaction('c-guitar', 'tx-capo')
    const { result } = renderHook(() => usePostExpenseViewModel('c-guitar', capo, () => {}, () => {}), { wrapper: wrapper as ({ children }: { children: ReactNode }) => ReactNode })
    expect(result.current.balance).toBeNull()
    await waitFor(() => expect(result.current.balance).toBe(5_470_000))
    expect(result.current.form.getValues('actualAmount')).toBe('180.000')
    act(() => result.current.form.setValue('actualAmount', '350.000'))
    expect(result.current.outcome).toEqual({ kind: 'OVER', recorded: 180_000, excess: 170_000 })
    await act(() => result.current.submit())
    expect(result.current.filesError).toBe('Số thực chi trên 200.000 đ phải có hóa đơn, chứng từ.')
    expect(db.transactions.find((transaction) => transaction.id === 'tx-capo')?.status).toBe('APPROVED')
    act(() => result.current.form.setValue('actualAmount', '150.000'))
    expect(result.current.filesError).toBeNull()
  })

  it('ghi sổ xong thì đóng hộp; lỗi tải số dư thì nêu lý do', async () => {
    signInAs('u-mai')
    const { wrapper } = createTestWrapper('/clubs/c-guitar/finance')
    const capo = await financeRepository.transaction('c-guitar', 'tx-capo')
    const onDone = vi.fn()
    const { result } = renderHook(() => usePostExpenseViewModel('c-guitar', capo, onDone, () => {}), { wrapper: wrapper as ({ children }: { children: ReactNode }) => ReactNode })
    await act(() => result.current.submit())
    await waitFor(() => expect(onDone).toHaveBeenCalled())
    expect(db.transactions.find((transaction) => transaction.id === 'tx-capo')).toMatchObject({ status: 'POSTED', amount: 180_000, actualAmount: 180_000 })

    server.use(http.get('*/api/v1/clubs/:clubId/funds/:fundId', () => HttpResponse.json({ detail: 'Máy chủ đang bận.' }, { status: 503, headers: { 'Content-Type': 'application/problem+json' } })))
    const other = renderHook(() => usePostExpenseViewModel('c-guitar', capo, () => {}, () => {}), { wrapper: wrapper as ({ children }: { children: ReactNode }) => ReactNode })
    await waitFor(() => expect(other.result.current.balanceError).toBe('Máy chủ đang bận.'))
  })

  it('xung đột phiên bản thì đóng hộp và báo tải lại', async () => {
    signInAs('u-mai')
    const { wrapper } = createTestWrapper('/clubs/c-guitar/finance')
    const capo = await financeRepository.transaction('c-guitar', 'tx-capo')
    const stored = db.transactions.find((transaction) => transaction.id === 'tx-capo')
    if (stored) stored.version += 1
    const onDone = vi.fn()
    const onConflict = vi.fn()
    const { result } = renderHook(() => usePostExpenseViewModel('c-guitar', capo, onDone, onConflict), { wrapper: wrapper as ({ children }: { children: ReactNode }) => ReactNode })
    await act(() => result.current.submit())
    await waitFor(() => expect(onConflict).toHaveBeenCalled())
    expect(onDone).toHaveBeenCalled()
  })
})
