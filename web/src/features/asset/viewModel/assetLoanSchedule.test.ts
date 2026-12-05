import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { approvalConflicts, availableBetween, peakUsage, planPending, type ScheduledLoan } from '@/api/mocks/assetLoanSchedule'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { signInAs } from '@/testUtils'
import { assetRepository } from '../model/assetRepository'
import { approveLabel, blockerText, loanBadge, loanProgramText } from './assetDisplay'
import { programDates } from './useAssetLoanViewModels'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)

const scheduled = (overrides: Partial<ScheduledLoan> & Pick<ScheduledLoan, 'id'>): ScheduledLoan => ({
  quantity: 1,
  borrowOn: '2026-12-10',
  dueOn: '2026-12-12',
  programId: null,
  requestedAt: '2026-12-01T08:00:00+07:00',
  ...overrides,
})

const TODAY = '2026-12-05'

describe('số còn lại theo khoảng ngày (BR-AST-01)', () => {
  it('lấy số lớn nhất bị giữ trong một ngày bất kỳ của khoảng, không cộng dồn các lượt không chồng ngày', () => {
    const held = [scheduled({ id: 'a', quantity: 2, borrowOn: '2026-12-10', dueOn: '2026-12-11' }), scheduled({ id: 'b', quantity: 1, borrowOn: '2026-12-12', dueOn: '2026-12-14' })]
    expect(peakUsage(held, '2026-12-09', '2026-12-15', TODAY)).toBe(2)
    expect(peakUsage(held, '2026-12-12', '2026-12-13', TODAY)).toBe(1)
    expect(availableBetween(3, held, '2026-12-01', '2026-12-09', TODAY)).toBe(3)
    expect(availableBetween(3, [...held, scheduled({ id: 'c', quantity: 1, borrowOn: '2026-12-11', dueOn: '2026-12-12' })], '2026-12-10', '2026-12-14', TODAY)).toBe(0)
  })

  it('lượt quá hạn chưa trả giữ món tới khi trả', () => {
    const overdue = scheduled({ id: 'late', quantity: 1, borrowOn: '2026-11-20', dueOn: '2026-12-01' })
    expect(availableBetween(2, [overdue], '2027-01-10', '2027-01-12', TODAY)).toBe(1)
  })
})

describe('thứ tự ưu tiên khi thiếu món', () => {
  it('chương trình trước, rồi ngày mượn sớm hơn, rồi gửi trước; lượt không đủ kèm các lượt đang giữ', () => {
    const personalEarly = scheduled({ id: 'personal-early', borrowOn: '2026-12-09', dueOn: '2026-12-11', requestedAt: '2026-11-28T08:00:00+07:00' })
    const program = scheduled({ id: 'program', quantity: 2, borrowOn: '2026-12-10', dueOn: '2026-12-10', programId: 'e-winter', requestedAt: '2026-12-03T08:00:00+07:00' })
    const personalLate = scheduled({ id: 'personal-late', borrowOn: '2026-12-20', dueOn: '2026-12-21' })
    const plan = planPending(2, [], [personalLate, personalEarly, program], TODAY)
    expect(plan.get('program')).toEqual({ rank: 1, total: 3, enough: true, blockers: [] })
    expect(plan.get('personal-early')).toEqual({ rank: 2, total: 3, enough: false, blockers: ['program'] })
    expect(plan.get('personal-late')).toMatchObject({ rank: 3, enough: true })
    expect(approvalConflicts(2, [], [personalLate, personalEarly, program], 'personal-early', TODAY)).toEqual(['program'])
    expect(approvalConflicts(2, [], [personalLate, personalEarly, program], 'personal-late', TODAY)).toEqual([])
  })
})

describe('lượt mượn qua API (FR-AST-02, 03)', () => {
  it('người duyệt thấy Ưu tiên và Không đủ; duyệt lượt kém ưu tiên phải xác nhận; lượt ưu tiên hơn sau đó không đủ', async () => {
    signInAs('u-anh')
    const vy = await assetRepository.getLoan('c-guitar', 'loan-vy-speaker')
    expect(vy).toMatchObject({ program: null, borrowerDepartment: 'Truyền thông', priority: { rank: 2, total: 2, enough: false, blockers: [{ id: 'loan-kiet-speaker' }] }, approveConflicts: [{ id: 'loan-kiet-speaker' }] })
    const kiet = await assetRepository.getLoan('c-guitar', 'loan-kiet-speaker')
    expect(kiet).toMatchObject({ program: { type: 'EVENT', id: 'e-winter' }, priority: { rank: 1, enough: true }, approveConflicts: [] })
    expect(await fail(assetRepository.approveLoan('c-guitar', vy.id, vy.version))).toMatchObject({ status: 422, code: 'PRIORITY_CONFLICT' })
    const approved = await assetRepository.approveLoan('c-guitar', vy.id, vy.version, true)
    expect(approved).toMatchObject({ status: 'ON_LOAN', awaitingPickup: true, priority: null })
    const after = await assetRepository.getLoan('c-guitar', 'loan-kiet-speaker')
    expect(after.priority).toMatchObject({ rank: 1, total: 1, enough: false, blockers: [{ id: 'loan-vy-speaker', status: 'ON_LOAN' }] })
    expect(await fail(assetRepository.approveLoan('c-guitar', after.id, after.version))).toMatchObject({ status: 422, code: 'NOT_ENOUGH_AVAILABLE' })
    expect((await assetRepository.loans('c-guitar', { kind: 'PROGRAM' })).content.map((loan) => loan.id)).toEqual(['loan-kiet-speaker', 'loan-huy-guitar'])
  })

  it('xin mượn cho chương trình, theo khoảng ngày; người mượn rút được, người khác không thấy ưu tiên', async () => {
    signInAs('u-ha')
    const programs = await assetRepository.loanPrograms('c-guitar')
    expect(programs.map((program) => program.id)).toEqual(expect.arrayContaining(['e-winter', 'e-livestream']))
    expect(programs.some((program) => program.id === 'e-exchange')).toBe(false)
    expect(await fail(assetRepository.requestLoan('c-guitar', 'ast-speaker', { quantity: 3, purpose: 'Sân khấu mở màn.', borrowOn: vnDate(1), dueOn: vnDate(2) }))).toMatchObject({ status: 422, detail: 'CLB chỉ có 2 chiếc Tốt.' })
    expect(await fail(assetRepository.requestLoan('c-guitar', 'ast-speaker', { quantity: 1, purpose: 'Sân khấu mở màn.', borrowOn: vnDate(1), dueOn: vnDate(2), programType: 'EVENT', programId: 'e-exchange' }))).toMatchObject({
      status: 400,
      fieldErrors: [{ field: 'programId' }],
    })
    const loan = await assetRepository.requestLoan('c-guitar', 'ast-speaker', { quantity: 1, purpose: 'Sân khấu mở màn.', borrowOn: vnDate(12), dueOn: vnDate(12), programType: 'EVENT', programId: 'e-winter' })
    expect(loan).toMatchObject({ program: { name: 'Đêm nhạc Mùa đông' }, borrowerDepartment: 'Truyền thông', priority: null, approveConflicts: [], allowedActions: ['WITHDRAW'] })
    signInAs('u-vy')
    expect(await fail(assetRepository.withdrawLoan('c-guitar', loan.id, loan.version))).toMatchObject({ status: 404 })
    signInAs('u-ha')
    const withdrawn = await assetRepository.withdrawLoan('c-guitar', loan.id, loan.version)
    expect(withdrawn).toMatchObject({ status: 'WITHDRAWN', allowedActions: [] })
    expect(withdrawn.withdrawnAt).not.toBeNull()
    expect(await fail(assetRepository.withdrawLoan('c-guitar', loan.id, withdrawn.version))).toMatchObject({ status: 422, code: 'LOAN_NOT_PENDING' })
  })

  it('lượt đã duyệt cho ngày sau giữ món: xin trùng khoảng bị chặn, khác khoảng vẫn được; số Tốt không giảm dưới số đã giữ', async () => {
    signInAs('u-anh')
    const kiet = await assetRepository.getLoan('c-guitar', 'loan-kiet-speaker')
    await assetRepository.approveLoan('c-guitar', kiet.id, kiet.version)
    signInAs('u-ha')
    expect(await fail(assetRepository.requestLoan('c-guitar', 'ast-speaker', { quantity: 1, purpose: 'Sân khấu mở màn.', borrowOn: vnDate(11), dueOn: vnDate(12) }))).toMatchObject({ status: 422, code: 'NOT_ENOUGH_AVAILABLE' })
    expect(await assetRepository.requestLoan('c-guitar', 'ast-speaker', { quantity: 2, purpose: 'Sân khấu mở màn.', borrowOn: vnDate(1), dueOn: vnDate(3) })).toMatchObject({ status: 'PENDING' })
    signInAs('u-anh')
    const speaker = await assetRepository.get('c-guitar', 'ast-speaker')
    expect(speaker).toMatchObject({ available: 2, onLoan: 0 })
    const error = await fail(assetRepository.update('c-guitar', 'ast-speaker', { ...speaker, custodianId: null, quantities: { ...speaker.quantities, good: 1, damaged: 1 }, changeNote: 'Một loa bị rè.', version: speaker.version }))
    expect(error).toMatchObject({ status: 422, code: 'QUANTITY_BELOW_ON_LOAN' })
    expect(speaker.allowedActions).not.toContain('RECORD_INCIDENT')
    expect(await fail(assetRepository.recordIncident('c-guitar', 'ast-speaker', { kind: 'LOST', quantity: 1, description: 'Mất khi chuyển phòng.', resolution: 'RECORD', resolutionNote: null, photoIds: [] }))).toMatchObject({
      status: 422,
      code: 'NOT_ENOUGH_AVAILABLE',
    })
    expect(db.assetLoans.find((loan) => loan.id === 'loan-kiet-speaker')?.status).toBe('ON_LOAN')
  })
})

describe('hiển thị lượt mượn', () => {
  it('nhãn chờ nhận, mượn cho, lượt giữ món, nút duyệt và ngày điền theo chương trình', () => {
    expect(loanBadge({ status: 'ON_LOAN', overdue: false, awaitingPickup: true })).toEqual({ label: 'Đã duyệt, chờ nhận', tone: 'info' })
    expect(loanBadge({ status: 'WITHDRAWN', overdue: false })).toEqual({ label: 'Đã rút', tone: 'neutral' })
    expect(loanProgramText(null)).toBe('Việc riêng')
    expect(loanProgramText({ type: 'SESSION', id: 's-1', name: 'Sinh hoạt tuần ngày 10/12/2026' })).toBe('Buổi sinh hoạt: Sinh hoạt tuần ngày 10/12/2026')
    expect(blockerText({ id: 'x', borrower: { id: 'u-kiet', fullName: 'Lý Tuấn Kiệt' }, quantity: 2, borrowOn: '2026-12-17', dueOn: '2026-12-17', status: 'PENDING', program: { type: 'EVENT', id: 'e-winter', name: 'Đêm nhạc Mùa đông' } })).toBe(
      'Lý Tuấn Kiệt - 2 chiếc, 17/12/2026 đến 17/12/2026, chờ duyệt, ưu tiên hơn (Đêm nhạc Mùa đông)',
    )
    expect(approveLabel({ borrowOn: '2026-12-06' }, TODAY)).toBe('Duyệt, giữ món')
    expect(approveLabel({ borrowOn: TODAY }, TODAY)).toBe('Duyệt và giao')
    expect(programDates({ startOn: '2026-12-01', endOn: '2026-12-08' }, TODAY)).toEqual({ borrowDate: '05/12/2026', dueDate: '08/12/2026' })
    expect(programDates({ startOn: '2026-12-17', endOn: '2026-12-17' }, TODAY)).toEqual({ borrowDate: '17/12/2026', dueDate: '17/12/2026' })
  })
})
