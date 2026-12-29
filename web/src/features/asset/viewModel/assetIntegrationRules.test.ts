import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { memberRepository } from '@/features/member/model/memberRepository'
import { clubReportRepository } from '@/features/report/model/clubReportRepository'
import { termRepository } from '@/features/term/model/termRepository'
import { signInAs } from '@/testUtils'
import { assetRepository } from '../model/assetRepository'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const versionOf = (id: string) => db.memberships.find((membership) => membership.id === id)?.version ?? 0
const request = { quantity: 1, purpose: 'Tập cho tiết mục mở màn.', borrowOn: vnDate(0), dueOn: vnDate(3) }

describe('tài sản đang mượn chặn xin rời (BR-MEM-03)', () => {
  it('Huy còn mượn đàn thì không tự rời được; trả xong thì hết chặn', async () => {
    signInAs('u-huy')
    const mine = await memberRepository.myMembership('c-guitar')
    expect(mine.resignBlockers.filter((blocker) => blocker.kind === 'ASSET_LOAN')).toEqual([{ kind: 'ASSET_LOAN', refId: 'loan-huy-guitar', clubId: 'c-guitar', title: '2 Đàn guitar classic' }])
    signInAs('u-anh')
    await assetRepository.returnLoan('c-guitar', 'loan-huy-guitar', { good: 2, damaged: 0, lost: 0, note: null, version: 1 })
    signInAs('u-huy')
    expect((await memberRepository.myMembership('c-guitar')).resignBlockers.some((blocker) => blocker.kind === 'ASSET_LOAN')).toBe(false)
  })
})

describe('bị đưa ra khi còn mượn tài sản (FR-MEM-08, 09)', () => {
  it('lượt đang mượn vào tồn đọng, tự xong khi nhận trả; yêu cầu chờ duyệt bị từ chối', async () => {
    signInAs('u-nam')
    const pending = await assetRepository.requestLoan('c-guitar', 'ast-cajon', request)
    signInAs('u-anh')
    await memberRepository.transition('c-guitar', 'm-guitar-nam', { action: 'REMOVE', reason: 'Vi phạm nội quy nhiều lần.', version: versionOf('m-guitar-nam') })
    const open = (await memberRepository.backlog('c-guitar', { status: 'OPEN', formerMemberId: 'u-nam' })).content
    const item = open.find((candidate) => candidate.kind === 'ASSET_LOAN')
    expect(item).toMatchObject({ title: '1 Micro không dây', loan: { loanId: 'loan-nam-mic', overdue: true }, allowedActions: [] })
    expect(await assetRepository.getLoan('c-guitar', pending.id)).toMatchObject({ status: 'REJECTED', rejectReason: 'Người mượn đã rời CLB.' })

    await assetRepository.returnLoan('c-guitar', 'loan-nam-mic', { good: 1, damaged: 0, lost: 0, note: null, version: 1 })
    const resolved = (await memberRepository.backlog('c-guitar', { status: 'RESOLVED', formerMemberId: 'u-nam' })).content
    expect(resolved.find((candidate) => candidate.kind === 'ASSET_LOAN')).toMatchObject({ resolvedNote: 'Tài sản đã được nhận trả.' })
  })
})

describe('tài sản trong bàn giao nhiệm kỳ (FR-TERM-04, 05)', () => {
  it('mục Tài sản đã xác nhận quay về Chờ xác nhận khi có lượt cho mượn mới', async () => {
    signInAs('u-anh')
    const next = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ 2027–2028', startOn: vnDate(301), endOn: vnDate(665) })
    const started = await termRepository.startHandover('c-guitar', { fromTermId: 't-guitar-2026', toTermId: next.id })
    const handover = await termRepository.saveAppointments('c-guitar', started.id, { appointments: [{ role: 'PRESIDENT', departmentId: null, userId: 'u-linh' }], version: started.version })
    signInAs('u-linh')
    const [assets] = (await termRepository.items('c-guitar', handover.id, { kind: 'ASSETS' })).content
    if (!assets) throw new Error('Thiếu mục Tài sản')
    await termRepository.confirmItems('c-guitar', handover.id, { items: [{ itemId: assets.id, version: assets.version }] })

    signInAs('u-anh')
    const loan = await assetRepository.getLoan('c-guitar', 'loan-ha-cajon')
    await assetRepository.approveLoan('c-guitar', loan.id, loan.version)
    const [again] = (await termRepository.items('c-guitar', handover.id, { kind: 'ASSETS' })).content
    expect(again).toMatchObject({ status: 'PENDING', note: 'Có thêm 1 lượt cho mượn sau khi xác nhận.' })
    expect(again?.assets?.onLoan.map((item) => item.loanId)).toContain('loan-ha-cajon')
  })
})

describe('tài sản trong báo cáo CLB (FR-RPT-04)', () => {
  it('đếm số chiếc, giá trị còn giữ, đang cho mượn, quá hạn và sự cố trong kỳ', async () => {
    signInAs('u-anh')
    const report = await clubReportRepository.clubReport('c-guitar', { period: 'CUSTOM', from: vnDate(-100), to: vnDate(0) })
    expect(report.assets).toEqual({
      assetCount: 6,
      good: 45,
      damaged: 1,
      lost: 1,
      disposed: 2,
      heldValue: 6 * 2_500_000 + 2 * 6_000_000 + 3 * 1_200_000 + 2 * 900_000 + 8 * 150_000 + 25 * 120_000,
      onLoan: 3,
      overdueLoans: 1,
      loansInRange: 3,
      incidentsInRange: 2,
    })
    signInAs('u-ha')
    expect(await fail(clubReportRepository.clubReport('c-guitar', { period: 'CUSTOM', from: vnDate(-100), to: vnDate(0) }))).toMatchObject({ status: 403 })
  })
})
