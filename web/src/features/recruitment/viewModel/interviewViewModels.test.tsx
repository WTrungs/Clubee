import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { createTestWrapper, signInAs } from '@/testUtils'
import { recruitmentRepository } from '../model/recruitmentRepository'
import { interviewSlotFormSchema, toInterviewSlotRequest } from './interviewSlotFormSchema'
import { defaultInterviewRound, slotSeatsText, useInterviewSlotsViewModel, useMyInterviewViewModel } from './useInterviewViewModels'

const values = { date: '20/12/2030', startTime: '18:00', endTime: '19:30', location: 'Phòng A', capacity: '3', judgeIds: ['u-linh'] }

describe('form ca phỏng vấn (FR-REC-05)', () => {
  it('ghép ngày với giờ theo giờ Việt Nam và kiểm khoảng giờ, sức chứa', () => {
    expect(interviewSlotFormSchema.safeParse(values).success).toBe(true)
    expect(toInterviewSlotRequest(values)).toEqual({ startsAt: '2030-12-20T18:00:00+07:00', endsAt: '2030-12-20T19:30:00+07:00', location: 'Phòng A', capacity: 3, judgeIds: ['u-linh'] })
    const issues = (input: typeof values) => (interviewSlotFormSchema.safeParse(input).error?.issues ?? []).map((issue) => issue.path.join('.'))
    expect(issues({ ...values, endTime: '17:00' })).toEqual(['endTime'])
    expect(issues({ ...values, startTime: '08:00', endTime: '17:00' })).toEqual(['endTime'])
    expect(issues({ ...values, capacity: '0' })).toEqual(['capacity'])
    expect(issues({ ...values, capacity: '51' })).toEqual(['capacity'])
    expect(issues({ ...values, date: '31/02/2030' })).toEqual(['date'])
  })

  it('nhãn chỗ và vòng mở sẵn', () => {
    expect(slotSeatsText({ booked: 1, capacity: 3, status: 'ACTIVE' })).toBe('Đã chọn 1/3')
    expect(slotSeatsText({ booked: 3, capacity: 3, status: 'ACTIVE' })).toBe('Đủ chỗ (3/3)')
    expect(slotSeatsText({ booked: 0, capacity: 3, status: 'CANCELLED' })).toBe('Đã hủy')
    const rounds = [{ id: 'r1' }, { id: 'r2' }].map((round) => ({ ...round, name: round.id }))
    expect(defaultInterviewRound({ rounds }, [{ roundId: 'r2' }])).toBe('r2')
    expect(defaultInterviewRound({ rounds }, [])).toBe('r1')
  })
})

describe('useInterviewSlotsViewModel, useMyInterviewViewModel (FR-REC-05)', () => {
  it('mở sẵn vòng có ca và hủy ca qua hộp xác nhận', async () => {
    signInAs('u-anh')
    const detail = await recruitmentRepository.get('c-guitar', 'rec-guitar-k1')
    const { wrapper } = createTestWrapper()
    const { result } = renderHook(() => useInterviewSlotsViewModel('c-guitar', detail, true), { wrapper })
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(result.current.roundId).toBe('rr-k1-interview')
    expect(result.current.rounds.map((round) => [round.label, round.count])).toEqual([
      ['Vòng 1: Lọc đơn', 0],
      ['Vòng 2: Phỏng vấn', 3],
    ])
    const [first] = result.current.rows
    if (!first) throw new Error('Thiếu ca')
    act(() => result.current.askCancel(first))
    act(() => result.current.confirmCancel())
    await waitFor(() => expect(result.current.cancelTarget).toBeNull())
    await waitFor(() => expect(result.current.rows.find((slot) => slot.id === first.id)?.status).toBe('CANCELLED'))
  })

  it('ứng viên đổi ca thì đơn và danh sách ca cùng làm mới', async () => {
    signInAs('u-tu')
    const application = (await recruitmentRepository.myApplications()).find((candidate) => candidate.id === 'ap-tu')
    if (!application) throw new Error('Thiếu đơn')
    const { wrapper } = createTestWrapper()
    const { result } = renderHook(() => useMyInterviewViewModel('rec-guitar-k1', application), { wrapper })
    await waitFor(() => expect(result.current.interview).not.toBeNull())
    expect(result.current.interview?.booking?.slotId).toBe('is-k1-a')
    act(() => result.current.book('is-k1-b'))
    await waitFor(() => expect(result.current.interview?.booking?.slotId).toBe('is-k1-b'))
  })
})
