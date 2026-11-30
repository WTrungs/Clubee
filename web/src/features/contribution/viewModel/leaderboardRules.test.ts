import ExcelJS from 'exceljs'
import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { vnDate } from '@/api/mocks/mockTime'
import { clubRepository } from '@/features/club/model/clubRepository'
import { signInAs } from '@/testUtils'
import { contributionRepository } from '../model/contributionRepository'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const LAST_90 = { period: 'CUSTOM' as const, from: vnDate(-90), to: vnDate(0) }
const enable = (value: boolean) => {
  const club = db.clubs.find((candidate) => candidate.id === 'c-guitar')
  if (club) club.contributionLeaderboardEnabled = value
}

describe('bảng xếp hạng (FR-KPI-05)', () => {
  it('mặc định tắt: thành viên nhận 403, ban chủ nhiệm vẫn xem; bật thì thành viên xem được', async () => {
    signInAs('u-ha')
    expect((await clubRepository.getClub('c-guitar')).allowedActions).not.toContain('VIEW_CONTRIBUTION_LEADERBOARD')
    expect(await fail(contributionRepository.leaderboard('c-guitar', LAST_90))).toMatchObject({ status: 403, code: 'LEADERBOARD_DISABLED' })
    signInAs('u-anh')
    expect((await clubRepository.getClub('c-guitar')).allowedActions).toContain('VIEW_CONTRIBUTION_LEADERBOARD')
    expect((await contributionRepository.leaderboard('c-guitar', LAST_90)).me).toMatchObject({ isMe: true, person: { id: 'u-anh' } })

    const settings = await clubRepository.settings('c-guitar')
    const { updatedAt: _updatedAt, updatedBy: _updatedBy, ...values } = settings
    await clubRepository.updateSettings('c-guitar', { ...values, contributionLeaderboardEnabled: true })
    signInAs('u-ha')
    const board = await contributionRepository.leaderboard('c-guitar', LAST_90)
    expect(board.me).toMatchObject({ person: { id: 'u-ha' }, isMe: true })
    expect(board.rows.filter((row) => row.isMe)).toHaveLength(1)
  })

  it('đồng điểm thì đồng hạng, hạng kế tiếp nhảy qua', async () => {
    enable(true)
    db.contributionRecords = db.contributionRecords.filter((record) => record.clubId !== 'c-guitar')
    const add = (userId: string, points: number) =>
      db.contributionRecords.push({ id: `kpi-t-${userId}`, clubId: 'c-guitar', userId, userName: userId, source: 'MANUAL', ref: null, refLabel: 'x', detail: 'x', points, at: `${vnDate(0)}T09:00:00+07:00`, ruleSetId: null, adjustedBy: null, adjustedByName: null, reason: 'x' })
    add('u-bao', 10)
    add('u-ha', 10)
    add('u-linh', 4)
    signInAs('u-linh')
    const board = await contributionRepository.leaderboard('c-guitar', LAST_90)
    expect(board.rows.slice(0, 3).map((row) => [row.person.id, row.rank])).toEqual(expect.arrayContaining([['u-bao', 1], ['u-ha', 1], ['u-linh', 3]]))
    expect(board.me).toMatchObject({ rank: 3, total: 4 })
  })
})

describe('xuất báo cáo đóng góp (FR-KPI-05, FR-RPT-07)', () => {
  it('ban chủ nhiệm xuất Excel có Tổng hợp, Chi tiết và ghi nhật ký; PDF đúng định dạng; thành viên 403', async () => {
    signInAs('u-anh')
    const before = db.auditLogs.filter((log) => log.action === 'EXPORT_REPORT').length
    const file = await contributionRepository.exportReport('c-guitar', LAST_90, 'xlsx')
    expect(file.fileName).toMatch(/^diem-dong-gop-clb-guitar-sinh-vien-.*\.xlsx$/)
    const workbook = new ExcelJS.Workbook()
    await workbook.xlsx.load(await file.blob.arrayBuffer())
    expect(workbook.worksheets.map((sheet) => sheet.name)).toEqual(['Tổng hợp', 'Chi tiết'])
    expect(db.auditLogs.filter((log) => log.action === 'EXPORT_REPORT')).toHaveLength(before + 1)
    const pdf = await contributionRepository.exportReport('c-guitar', LAST_90, 'pdf')
    expect(new TextDecoder().decode((await pdf.blob.arrayBuffer()).slice(0, 5))).toBe('%PDF-')
    signInAs('u-ha')
    expect(await fail(contributionRepository.exportReport('c-guitar', LAST_90, 'xlsx'))).toMatchObject({ status: 403 })
  })
})
