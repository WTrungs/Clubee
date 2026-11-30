import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { myReportRepository } from '@/features/report/model/myReportRepository'
import { signInAs } from '@/testUtils'
import { contributionRepository } from '../model/contributionRepository'
import { adjustErrors, adjustPoints } from './useContributionViewModels'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const LAST_90 = { period: 'CUSTOM' as const, from: vnDate(-90), to: vnDate(0) }

describe('điều chỉnh điểm thủ công (FR-KPI-03, BR-DATA-03)', () => {
  it('ban chủ nhiệm trừ điểm kèm lý do: có bản ghi, nhật ký, thông báo; thiếu lý do hoặc 0 điểm thì 400', async () => {
    signInAs('u-anh')
    const error = await fail(contributionRepository.adjust('c-guitar', { userId: 'u-ha', points: 0, reason: 'x' }))
    expect(error?.fieldErrors.map((field) => field.field).sort()).toEqual(['points', 'reason'])
    expect(await fail(contributionRepository.adjust('c-guitar', { userId: 'u-tu', points: 5, reason: 'Không phải thành viên.' }))).toMatchObject({ status: 400 })
    const record = await contributionRepository.adjust('c-guitar', { userId: 'u-ha', points: -5, reason: 'Vắng buổi trực kho không báo trước.' })
    expect(record).toMatchObject({ source: 'MANUAL', points: -5, person: { id: 'u-ha' }, adjustedBy: { id: 'u-anh' }, reason: 'Vắng buổi trực kho không báo trước.' })
    expect(db.auditLogs.at(-1)).toMatchObject({ action: 'ADJUST_CONTRIBUTION', objectType: 'CONTRIBUTION', reason: 'Vắng buổi trực kho không báo trước.' })
    const notification = db.notifications.at(-1)
    expect(notification).toMatchObject({ title: 'Bạn được trừ 5 điểm đóng góp', target: { type: 'CONTRIBUTION', clubId: 'c-guitar' } })

    signInAs('u-ha')
    expect(await fail(contributionRepository.adjust('c-guitar', { userId: 'u-ha', points: 5, reason: 'Tự cộng điểm cho mình.' }))).toMatchObject({ status: 403 })
    const mine = await contributionRepository.mine('c-guitar', LAST_90)
    expect(mine.records[0]).toMatchObject({ source: 'MANUAL', points: -5 })
    expect(mine.bySource.find((row) => row.source === 'MANUAL')).toEqual({ source: 'MANUAL', points: -5, count: 1 })
    expect(mine.total).toBe(mine.records.reduce((sum, item) => sum + item.points, 0))
  })
})

describe('xem điểm (FR-KPI-04)', () => {
  it('thành viên chỉ xem của mình; ban chủ nhiệm xem tổng theo người và chi tiết từng người', async () => {
    signInAs('u-ha')
    expect(await fail(contributionRepository.members('c-guitar', LAST_90))).toMatchObject({ status: 403 })
    expect(await fail(contributionRepository.member('c-guitar', 'u-bao', LAST_90))).toMatchObject({ status: 403 })
    expect(await fail(contributionRepository.mine('c-volunteer', LAST_90))).toMatchObject({ status: 403 })

    signInAs('u-anh')
    const page = await contributionRepository.members('c-guitar', LAST_90)
    const totals = page.content.map((row) => row.total)
    expect(totals).toEqual(totals.toSorted((a, b) => b - a))
    expect(page.range).toMatchObject({ from: vnDate(-90), to: vnDate(0) })
    const top = page.content[0]
    if (!top) throw new Error('Thiếu dòng')
    const detail = await contributionRepository.member('c-guitar', top.person.id, LAST_90)
    expect(detail.total).toBe(top.total)
    expect((await contributionRepository.members('c-guitar', { ...LAST_90, q: 'Lê Thu' })).content.map((row) => row.person.id)).toEqual(['u-ha'])
    expect(await fail(contributionRepository.member('c-guitar', 'u-tu', LAST_90))).toMatchObject({ status: 404 })
  })

  it('báo cáo cá nhân có điểm đóng góp trong kỳ (FR-RPT-02)', async () => {
    signInAs('u-bao')
    const report = await myReportRepository.report({ clubId: 'c-guitar', ...LAST_90 })
    const mine = await contributionRepository.mine('c-guitar', LAST_90)
    expect(report.contribution).toEqual({ total: mine.total, bySource: mine.bySource })
  })
})

describe('hộp điều chỉnh điểm', () => {
  it('ghép dấu với số điểm và báo lỗi', () => {
    expect(adjustPoints({ sign: 'MINUS', points: '5', reason: '' })).toBe(-5)
    expect(adjustPoints({ sign: 'PLUS', points: '0', reason: '' })).toBeNull()
    expect(adjustErrors({ sign: 'PLUS', points: '', reason: 'ab' })).toEqual({ points: 'Nhập số điểm từ 1 đến 100.', reason: 'Lý do từ 5 đến 500 ký tự.' })
    expect(adjustErrors({ sign: 'PLUS', points: '10', reason: 'Hỗ trợ trực kho cả tuần.' })).toEqual({})
  })
})
