import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { clubRepository } from '@/features/club/model/clubRepository'
import { toVnDateKey } from '@/shared/format/formatDate'
import { signInAs } from '@/testUtils'
import { taskRepository } from '../model/taskRepository'
import type { TimelineQuery } from '../model/taskTypes'
import { addDaysToKey } from './timelineLayout'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const today = toVnDateKey(new Date())
const around: Pick<TimelineQuery, 'from' | 'to'> = { from: addDaysToKey(today, -20), to: addDaysToKey(today, 40) }
const timeline = (query: Partial<TimelineQuery> = {}) => taskRepository.timeline('c-guitar', { ...around, ...query })

describe('timeline tiến độ (FR-TASK-10)', () => {
  it('chỉ người quản lý một phạm vi mới có quyền xem timeline', async () => {
    signInAs('u-anh')
    expect((await clubRepository.getClub('c-guitar')).allowedActions).toContain('VIEW_TIMELINE')
    signInAs('u-thao')
    expect((await clubRepository.getClub('c-guitar')).allowedActions).not.toContain('VIEW_TIMELINE')
    expect(await fail(timeline())).toMatchObject({ status: 403, code: 'FORBIDDEN' })
  })

  it('không chọn phạm vi thì lấy phạm vi đầu tiên; Trưởng ban chỉ xem ban mình', async () => {
    signInAs('u-anh')
    const club = await timeline()
    expect(club.scope).toEqual({ type: 'CLUB', id: null, name: expect.any(String) })
    expect(club.scopes.length).toBeGreaterThan(1)
    signInAs('u-linh')
    const media = await timeline()
    expect(media.scopes.map((scope) => scope.id)).toEqual(['d-media'])
    expect(media.tasks.length).toBeGreaterThan(0)
    expect(media.tasks.every((task) => task.scopeName === 'Ban Truyền thông')).toBe(true)
    expect(await fail(timeline({ scopeType: 'DEPARTMENT', scopeId: 'd-logistics' }))).toMatchObject({ status: 403 })
    expect(await fail(timeline({ scopeType: 'DEPARTMENT', scopeId: 'd-khong-co' }))).toMatchObject({ status: 404, code: 'SCOPE_NOT_FOUND' })
  })

  it('xếp theo ngày bắt đầu, có mọi trạng thái, chỉ giữ việc chạm khoảng ngày', async () => {
    signInAs('u-linh')
    const media = await timeline()
    const starts = media.tasks.map((task) => Date.parse(task.startAt))
    expect(starts).toEqual(starts.toSorted((a, b) => a - b))
    expect(media.tasks.map((task) => task.status)).toEqual(expect.arrayContaining(['DONE', 'CANCELLED', 'IN_PROGRESS']))
    const far = await timeline({ from: addDaysToKey(today, 200), to: addDaysToKey(today, 210) })
    expect(far.tasks).toEqual([])
  })

  it('chỉ trả việc tiền đề nằm trong danh sách đang xem', async () => {
    signInAs('u-anh')
    const club = await timeline({ scopeType: 'CLUB' })
    expect(club.tasks.find((task) => task.id === 't-invite')?.prerequisiteIds).toEqual(['t-poster'])
    const winter = await timeline({ scopeType: 'EVENT', scopeId: 'e-winter' })
    expect(winter.tasks.find((task) => task.id === 't-invite')?.prerequisiteIds).toEqual([])
  })

  it('từ chối khoảng ngày sai định dạng, đảo ngược hoặc dài quá 92 ngày', async () => {
    signInAs('u-anh')
    expect(await fail(timeline({ from: '05/12/2026' }))).toMatchObject({ status: 400 })
    expect(await fail(timeline({ from: around.to, to: around.from }))).toMatchObject({ status: 400 })
    expect(await fail(timeline({ to: addDaysToKey(around.from, 92) }))).toMatchObject({ status: 400 })
    expect((await timeline({ to: addDaysToKey(around.from, 91) })).to).toBe(addDaysToKey(around.from, 91))
  })
})
