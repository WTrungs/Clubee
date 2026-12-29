import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { db } from '@/api/mocks/db'
import { eventRepository } from '@/features/event/model/eventRepository'
import { useEventFormViewModel } from '@/features/event/viewModel/useEventFormViewModel'
import { createTestWrapper, signInAs } from '@/testUtils'
import { publicClubRepository } from '../model/publicClubRepository'
import { useOpenActivitiesViewModel } from './usePublicClubViewModels'

const ids = (items: Array<{ id: string }>) => items.map((item) => item.id)

describe('hoạt động đã và đang tổ chức trên trang công khai (FR-CLB-05)', () => {
  it('chỉ hiện sự kiện bật công khai, đang diễn ra và đã tổ chức, không có tên người', async () => {
    const guitar = await publicClubRepository.get('c-guitar')
    expect(ids(guitar.ongoingActivities)).toEqual(['e-livestream'])
    expect(Object.keys(guitar.ongoingActivities[0] ?? {}).toSorted()).toEqual(['endAt', 'excerpt', 'format', 'id', 'location', 'name', 'startAt'])

    const first = await publicClubRepository.pastActivities('c-guitar', 0)
    expect(first.totalElements).toBe(7)
    expect(ids(first.content)).toEqual(['e-exchange', 'e-orientation', 'e-spring', 'e-charity', 'e-fingerstyle-camp', 'e-contest'])
    expect(ids((await publicClubRepository.pastActivities('c-guitar', 1)).content)).toEqual(['e-welcome'])
    expect(ids(first.content)).not.toContain('e-recording')
    expect(ids(first.content)).not.toContain('e-acoustic-sep')
  })

  it('tắt công khai thì sự kiện không còn trên trang công khai', async () => {
    const event = db.events.find((candidate) => candidate.id === 'e-spring')
    if (!event) throw new Error('missing event')
    event.publicActivity = false
    expect(ids((await publicClubRepository.pastActivities('c-guitar', 0)).content)).not.toContain('e-spring')
  })
})

describe('hoạt động đang mở của mọi CLB', () => {
  it('gom sự kiện mở cho khách và đợt tuyển đang nhận đơn, lọc được theo loại, lĩnh vực, từ khóa', async () => {
    const all = await publicClubRepository.openActivities({})
    expect(all.content.some((activity) => activity.type === 'EVENT' && activity.id === 'e-winter')).toBe(true)
    expect(all.content.some((activity) => activity.type === 'RECRUITMENT')).toBe(true)
    expect(all.content.every((activity) => activity.type !== 'EVENT' || db.events.find((event) => event.id === activity.id)?.openToGuests)).toBe(true)

    const events = await publicClubRepository.openActivities({ type: 'EVENT' })
    expect(events.content.every((activity) => activity.type === 'EVENT')).toBe(true)
    const recruitments = await publicClubRepository.openActivities({ type: 'RECRUITMENT' })
    expect(recruitments.content.every((activity) => activity.type === 'RECRUITMENT')).toBe(true)
    expect(events.totalElements + recruitments.totalElements).toBe(all.totalElements)

    const winter = all.content.find((activity) => activity.id === 'e-winter')
    const byField = await publicClubRepository.openActivities({ field: winter?.clubField })
    expect(byField.content.every((activity) => activity.clubField === winter?.clubField)).toBe(true)
    expect(ids((await publicClubRepository.openActivities({ q: 'mùa đông' })).content)).toEqual(['e-winter'])
  })

  it('bản trong app bỏ các CLB mình đang tham gia', async () => {
    signInAs('u-anh')
    const mine = await publicClubRepository.openActivitiesForMe({})
    expect(mine.content.some((activity) => activity.clubId === 'c-guitar')).toBe(false)
    signInAs('u-tu')
    const outsider = await publicClubRepository.openActivitiesForMe({})
    expect(outsider.content.some((activity) => activity.id === 'e-winter')).toBe(true)
  })

  it('view model đổi loại thì về trang đầu và gọi lại', async () => {
    const { wrapper } = createTestWrapper('/explore?tab=activities')
    const { result } = renderHook(() => useOpenActivitiesViewModel('public'), { wrapper })
    await waitFor(() => expect(result.current.loading).toBe(false))
    act(() => result.current.setType('EVENT'))
    await waitFor(() => expect(result.current.activities.length).toBeGreaterThan(0))
    await waitFor(() => expect(result.current.activities.every((activity) => activity.type === 'EVENT')).toBe(true))
    expect(result.current.page).toBe(0)
  })
})

describe('cờ hiện trong hoạt động công khai của sự kiện', () => {
  const base = {
    name: 'Buổi tập mở',
    description: 'Tập chung các bài mới.',
    startAt: new Date(Date.now() + 5 * 86_400_000).toISOString(),
    endAt: new Date(Date.now() + 5 * 86_400_000 + 7_200_000).toISOString(),
    format: 'OFFLINE' as const,
    location: 'Phòng tập',
    onlineUrl: null,
    capacity: null,
    registrationDeadline: null,
    leadUserId: 'u-kiet',
  }

  it('lưu theo lựa chọn, có số người có mặt khi đã kết thúc', async () => {
    signInAs('u-anh')
    expect((await eventRepository.create('c-guitar', { ...base, openToGuests: true, publicActivity: false })).publicActivity).toBe(false)
    expect((await eventRepository.create('c-guitar', { ...base, openToGuests: false, publicActivity: true })).publicActivity).toBe(true)
    expect((await eventRepository.get('c-guitar', 'e-exchange')).attendedCount).toBe(2)
    expect((await eventRepository.get('c-guitar', 'e-winter')).attendedCount).toBeNull()
  })

  it('form bật theo Mở cho khách cho tới khi người dùng tự chọn', () => {
    const { wrapper } = createTestWrapper('/clubs/c-guitar/events')
    const { result } = renderHook(() => useEventFormViewModel('c-guitar', 'create', () => undefined), { wrapper })
    expect(result.current.publicActivity).toBe(false)
    act(() => result.current.setOpenToGuests(true))
    expect(result.current.publicActivity).toBe(true)
    act(() => result.current.setPublicActivity(false))
    act(() => result.current.setOpenToGuests(false))
    act(() => result.current.setOpenToGuests(true))
    expect(result.current.publicActivity).toBe(false)
  })
})
