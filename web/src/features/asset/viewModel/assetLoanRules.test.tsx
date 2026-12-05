import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { runLoanDeadlines } from '@/api/mocks/mockAssetLoans'
import { vnDate } from '@/api/mocks/mockTime'
import { signInAs } from '@/testUtils'
import { assetRepository } from '../model/assetRepository'
import { loanBadge, returnedText } from './assetDisplay'
import { defaultLoanRequest, loanRequestSchema, returnLoanSchema } from './useAssetLoanViewModels'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const request = (quantity: number) => ({ quantity, purpose: 'Tập cho tiết mục mở màn.', borrowOn: vnDate(0), dueOn: vnDate(3) })
const unread = (userId: string) => db.notificationRecipients.filter((recipient) => recipient.userId === userId && recipient.readAt === null).length

describe('yêu cầu mượn (FR-AST-02, BR-AST-01)', () => {
  it('thành viên xin mượn trong số mượn được; vượt số thì 422; người quản lý nhận thông báo', async () => {
    signInAs('u-thao')
    const before = unread('u-anh')
    const loan = await assetRepository.requestLoan('c-guitar', 'ast-guitar', request(2))
    expect(loan).toMatchObject({ status: 'PENDING', quantity: 2, borrower: { id: 'u-thao' }, allowedActions: ['WITHDRAW'] })
    expect(unread('u-anh')).toBe(before + 1)
    expect(await fail(assetRepository.requestLoan('c-guitar', 'ast-guitar', request(4)))).toMatchObject({ status: 422, code: 'NOT_ENOUGH_AVAILABLE', detail: expect.stringMatching(/chỉ còn 3 chiếc mượn được\.$/) })
    expect((await assetRepository.loans('c-guitar', {})).content.map((item) => item.borrower.id)).toEqual(['u-thao'])
    expect(await fail(assetRepository.getLoan('c-guitar', 'loan-huy-guitar'))).toMatchObject({ status: 404 })
  })

  it('thành viên Tạm nghỉ không mượn được; kiểm mục đích, ngày mượn, hạn trả', async () => {
    signInAs('u-yen')
    expect(await fail(assetRepository.requestLoan('c-guitar', 'ast-guitar', request(1)))).toMatchObject({ status: 403 })
    signInAs('u-ha')
    const error = await fail(assetRepository.requestLoan('c-guitar', 'ast-guitar', { quantity: 0, purpose: 'x', borrowOn: vnDate(-1), dueOn: vnDate(200) }))
    expect(error?.fieldErrors.map((field) => field.field).sort()).toEqual(['borrowOn', 'dueOn', 'purpose', 'quantity'])
  })
})

describe('giao và nhận trả (FR-AST-03)', () => {
  it('người quản lý thấy mọi lượt, chờ duyệt và quá hạn đứng đầu', async () => {
    signInAs('u-anh')
    const page = await assetRepository.loans('c-guitar', {})
    expect(page.content.map((loan) => loan.id)).toEqual(['loan-kiet-speaker', 'loan-ha-cajon', 'loan-vy-speaker', 'loan-nam-mic', 'loan-huy-guitar', 'loan-linh-speaker'])
    expect(page.content[3]).toMatchObject({ overdue: true, allowedActions: ['RECEIVE_RETURN'] })
    expect((await assetRepository.loans('c-guitar', { overdue: true })).content.map((loan) => loan.id)).toEqual(['loan-nam-mic'])
    expect((await assetRepository.loans('c-guitar', { mine: true })).content).toEqual([])
  })

  it('duyệt là giao luôn, kiểm lại số mượn được lúc giao; từ chối cần lý do', async () => {
    signInAs('u-anh')
    const pending = await assetRepository.getLoan('c-guitar', 'loan-ha-cajon')
    const given = await assetRepository.approveLoan('c-guitar', pending.id, pending.version)
    expect(given).toMatchObject({ status: 'ON_LOAN', awaitingPickup: true, decidedBy: { id: 'u-anh' }, allowedActions: ['RECEIVE_RETURN'] })
    expect(await fail(assetRepository.approveLoan('c-guitar', pending.id, pending.version))).toMatchObject({ status: 409 })
    expect(await fail(assetRepository.approveLoan('c-guitar', pending.id, given.version))).toMatchObject({ status: 422, code: 'LOAN_NOT_PENDING' })
    expect((await assetRepository.get('c-guitar', 'ast-cajon')).history[0]).toMatchObject({ kind: 'LOAN_OUT', summary: `Duyệt cho Lê Thu Hà mượn 1 chiếc từ ${vnDate(1).split('-').toReversed().join('/')}` })

    signInAs('u-thao')
    const first = await assetRepository.requestLoan('c-guitar', 'ast-cajon', request(1))
    signInAs('u-huy')
    const second = await assetRepository.requestLoan('c-guitar', 'ast-cajon', request(1))
    signInAs('u-anh')
    await assetRepository.approveLoan('c-guitar', first.id, first.version)
    expect(await fail(assetRepository.approveLoan('c-guitar', second.id, second.version))).toMatchObject({ status: 422, code: 'NOT_ENOUGH_AVAILABLE' })
    expect(await fail(assetRepository.rejectLoan('c-guitar', second.id, 'x', second.version))).toMatchObject({ status: 400 })
    expect(await assetRepository.rejectLoan('c-guitar', second.id, 'Đã hết trống cajon.', second.version)).toMatchObject({ status: 'REJECTED', rejectReason: 'Đã hết trống cajon.' })
  })

  it('nhận trả: tổng phải khớp, chiếc hỏng chuyển sang Hỏng và cần mô tả; người khác không nhận trả được', async () => {
    signInAs('u-ha')
    expect(await fail(assetRepository.returnLoan('c-guitar', 'loan-huy-guitar', { good: 2, damaged: 0, lost: 0, note: null, version: 1 }))).toMatchObject({ status: 403 })
    signInAs('u-anh')
    expect(await fail(assetRepository.returnLoan('c-guitar', 'loan-huy-guitar', { good: 1, damaged: 0, lost: 0, note: null, version: 1 }))).toMatchObject({ status: 400 })
    expect(await fail(assetRepository.returnLoan('c-guitar', 'loan-huy-guitar', { good: 1, damaged: 1, lost: 0, note: null, version: 1 }))).toMatchObject({ status: 400 })
    expect(await fail(assetRepository.returnLoan('c-guitar', 'loan-huy-guitar', { good: 1, damaged: 1, lost: 0, note: 'Gãy một dây, nứt mặt đàn.', version: 1 }))).toMatchObject({ status: 400, fieldErrors: [{ field: 'incident.resolution' }] })
    const returned = await assetRepository.returnLoan('c-guitar', 'loan-huy-guitar', { good: 1, damaged: 1, lost: 0, note: 'Gãy một dây, nứt mặt đàn.', incident: { resolution: 'COMPENSATE', resolutionNote: 'Huy chịu phí thay dây.', photoIds: [] }, version: 1 })
    expect(returned).toMatchObject({ status: 'RETURNED', returned: { good: 1, damaged: 1, lost: 0 }, allowedActions: [] })
    expect(db.assets.find((asset) => asset.id === 'ast-guitar')?.quantities).toEqual({ good: 4, damaged: 2, lost: 0, disposed: 0 })
    expect((await assetRepository.get('c-guitar', 'ast-guitar')).available).toBe(4)
    const incidents = await assetRepository.incidents('c-guitar', { assetId: 'ast-guitar' })
    expect(incidents.content[0]).toMatchObject({ kind: 'DAMAGED', quantity: 1, loanId: 'loan-huy-guitar', borrower: { id: 'u-huy' }, resolution: 'COMPENSATE', description: 'Gãy một dây, nứt mặt đàn.' })
  })
})

describe('nhắc quá hạn (FR-AST-04)', () => {
  it('nhắc người mượn và người quản lý đúng một lần', () => {
    const loan = db.assetLoans.find((item) => item.id === 'loan-huy-guitar')
    if (!loan) throw new Error('Thiếu lượt mượn mẫu')
    loan.dueOn = vnDate(-1)
    const huy = unread('u-huy')
    const anh = unread('u-anh')
    runLoanDeadlines()
    runLoanDeadlines()
    expect(unread('u-huy')).toBe(huy + 1)
    expect(unread('u-anh')).toBe(anh + 1)
  })
})

describe('form và hiển thị lượt mượn', () => {
  it('kiểm số chiếc theo số chiếc Tốt và hạn trả', () => {
    const values = defaultLoanRequest(2)
    expect(loanRequestSchema.safeParse({ ...values, purpose: 'Tập nhạc buổi tối.' }).success).toBe(true)
    const tooMany = loanRequestSchema.safeParse({ ...values, purpose: 'Tập nhạc buổi tối.', quantity: '3' })
    expect(tooMany.error?.issues.map((issue) => issue.message)).toEqual(['CLB chỉ có 2 chiếc Tốt.'])
    const late = loanRequestSchema.safeParse({ ...values, purpose: 'Tập nhạc buổi tối.', dueDate: '01/01/2020' })
    expect(late.error?.issues.map((issue) => issue.path[0])).toEqual(['dueDate'])
  })

  it('trả có chiếc hỏng thì cần mô tả và hướng xử lý; nhãn quá hạn và tóm tắt lúc trả', () => {
    expect(returnLoanSchema.safeParse({ good: '1', damaged: '1', lost: '0', note: '', resolution: '', resolutionNote: '', quantity: 2 }).error?.issues.map((issue) => issue.path[0])).toEqual(['note', 'resolution'])
    expect(returnLoanSchema.safeParse({ good: '1', damaged: '0', lost: '0', note: '', resolution: '', resolutionNote: '', quantity: 2 }).error?.issues.map((issue) => issue.path[0])).toEqual(['good'])
    expect(loanBadge({ status: 'ON_LOAN', overdue: true })).toEqual({ label: 'Quá hạn', tone: 'danger' })
    expect(returnedText({ good: 1, damaged: 1, lost: 0 })).toBe('Tốt 1, Hỏng 1')
  })
})

describe('sự cố (FR-AST-04)', () => {
  it('ghi sự cố chuyển chiếc Tốt chưa cho mượn sang Hỏng, Mất; vượt số thì 422; không có route sửa, xóa', async () => {
    signInAs('u-anh')
    expect(await fail(assetRepository.recordIncident('c-guitar', 'ast-guitar', { kind: 'LOST', quantity: 4, description: 'Mất khi chuyển phòng.', resolution: 'RECORD', resolutionNote: null, photoIds: [] }))).toMatchObject({
      status: 422,
      code: 'NOT_ENOUGH_AVAILABLE',
    })
    const incident = await assetRepository.recordIncident('c-guitar', 'ast-guitar', { kind: 'LOST', quantity: 1, description: 'Mất khi chuyển phòng.', resolution: 'RECORD', resolutionNote: null, photoIds: [] })
    expect(incident).toMatchObject({ kind: 'LOST', loanId: null, reportedBy: { id: 'u-anh' } })
    const guitar = await assetRepository.get('c-guitar', 'ast-guitar')
    expect(guitar.quantities).toEqual({ good: 4, damaged: 1, lost: 1, disposed: 0 })
    expect(guitar.history[0]).toMatchObject({ kind: 'INCIDENT', summary: 'Mất 1 chiếc. Hướng xử lý: Ghi nhận' })
    expect((await assetRepository.incidents('c-guitar', {})).content.map((item) => item.id)).toContain('inc-mic-lost')
    const error = await fail(assetRepository.recordIncident('c-guitar', 'ast-cajon', { kind: 'DAMAGED', quantity: 1, description: 'x', resolution: '' as never, resolutionNote: null, photoIds: ['incp-khac'] }))
    expect(error?.fieldErrors.map((field) => field.field).sort()).toEqual(['description', 'photoIds', 'resolution'])
  })

  it('chỉ người quản lý tài sản ghi và xem sự cố', async () => {
    signInAs('u-ha')
    expect(await fail(assetRepository.incidents('c-guitar', {}))).toMatchObject({ status: 403 })
    expect(await fail(assetRepository.recordIncident('c-guitar', 'ast-guitar', { kind: 'LOST', quantity: 1, description: 'Mất khi chuyển phòng.', resolution: 'RECORD', resolutionNote: null, photoIds: [] }))).toMatchObject({ status: 403 })
    expect((await assetRepository.get('c-guitar', 'ast-cajon')).allowedActions).toEqual(['REQUEST_LOAN'])
  })
})
