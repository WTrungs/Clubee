import { describe, expect, it } from 'vitest'
import { db } from '@/api/mocks/db'
import { assetRepository } from '@/features/asset/model/assetRepository'
import { signInAs } from '@/testUtils'
import { navCountRepository } from '../model/navCountRepository'
import { hasPendingItems, navCountLabel } from './useNavCounts'

describe('số việc đang chờ trên menu', () => {
  it('chỉ đếm việc người gọi được xử lý', async () => {
    signInAs('u-anh')
    const board = await navCountRepository.get('c-guitar')
    expect(board.items).toMatchObject({ members: 3, events: 1, sessions: 1, assets: 3, finance: 3, recruitments: 2 })
    expect(board.clubs).toContainEqual({ clubId: 'c-guitar', total: 16 })

    signInAs('u-ha')
    const member = await navCountRepository.get('c-guitar')
    expect(member.items).toMatchObject({ members: 0, events: 0, sessions: 0, assets: 0, finance: 0, recruitments: 0, terms: 0 })
  })

  it('không đếm gì của CLB mình không thuộc, nhưng vẫn báo CLB khác đang có việc', async () => {
    signInAs('u-tu')
    const counts = await navCountRepository.get('c-guitar')
    expect(Object.values(counts.items).every((count) => count === 0)).toBe(true)
    expect(counts.clubs.map((club) => club.clubId)).toEqual(['c-english'])
    expect(hasPendingItems(counts)).toBe(false)
    expect(hasPendingItems(await navCountRepository.get('c-english'))).toBe(true)
  })

  it('việc của tôi tính trên mọi CLB, việc chờ nghiệm thu chỉ tính ở mục Công việc', async () => {
    signInAs('u-linh')
    const counts = await navCountRepository.get('c-guitar')
    expect(counts.items.tasks).toBe(1)
    expect(counts.items.myTasks).toBe(0)
    signInAs('u-khoa')
    expect((await navCountRepository.get()).items).toMatchObject({ tasks: 0, myTasks: 1 })
  })

  it('số giảm khi việc đã được xử lý', async () => {
    signInAs('u-anh')
    const loan = await assetRepository.getLoan('c-guitar', 'loan-ha-cajon')
    await assetRepository.rejectLoan('c-guitar', loan.id, 'Trống đang bảo dưỡng.', loan.version)
    expect((await navCountRepository.get('c-guitar')).items.assets).toBe(2)
  })

  it('không đếm đơn tạm nghỉ của chính mình', async () => {
    signInAs('u-anh')
    const before = (await navCountRepository.get('c-guitar')).items.members
    const membership = db.memberships.find((candidate) => candidate.clubId === 'c-guitar' && candidate.userId === 'u-anh')
    if (!membership) throw new Error('missing membership')
    db.leaveRequests.push({
      id: 'leave-self',
      clubId: 'c-guitar',
      membershipId: membership.id,
      userId: 'u-anh',
      reason: 'Đi thực tập xa.',
      status: 'PENDING',
      createdAt: '2026-12-01T09:00:00+07:00',
      decidedBy: null,
      decidedAt: null,
      decisionNote: null,
      version: 1,
    })
    expect((await navCountRepository.get('c-guitar')).items.members).toBe(before)
  })

  it('hiện tối đa 9+', () => {
    expect(navCountLabel(1)).toBe('1')
    expect(navCountLabel(9)).toBe('9')
    expect(navCountLabel(10)).toBe('9+')
  })
})
