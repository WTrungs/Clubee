import { act, render, renderHook } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { httpClient } from '@/api/httpClient'
import { db } from '@/api/mocks/db'
import { API } from '@/api/mocks/mockHttp'
import { server } from '@/api/mocks/server'
import { createTestWrapper, signInAs } from '@/testUtils'
import { eventRepository } from '../model/eventRepository'
import { EventCover } from '../view/EventCover'
import { useEventCoverUpload } from './useEventCoverUpload'

const SEED_IDS = ['e-winter', 'e-workshop', 'e-busking', 'e-camp', 'e-livestream', 'e-exchange', 'e-acoustic-sep', 'e-speaking', 'e-orientation', 'e-spring', 'e-charity', 'e-recording', 'e-fingerstyle-camp', 'e-contest', 'e-welcome']
const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
/** Vitest không gửi được FormData; route kiểm quyền và trạng thái trước khi đọc tệp nên thân rỗng là đủ. */
const postEmptyCover = (eventId: string) => fail(httpClient.post(`/clubs/c-guitar/events/${eventId}/cover`))
const eventOf = (id: string) => {
  const event = db.events.find((candidate) => candidate.id === id)
  if (!event) throw new Error(`Thiếu ${id}`)
  return event
}
const actionsOf = async (userId: string, eventId = 'e-winter') => {
  signInAs(userId)
  return (await eventRepository.get('c-guitar', eventId)).allowedActions
}

describe('ảnh bìa sự kiện (IF-05)', () => {
  it('Trưởng BTC và ban chủ nhiệm đổi được, thành viên thường không, sự kiện đã đóng thì không ai đổi', async () => {
    expect(await actionsOf('u-bao')).toContain('CHANGE_COVER')
    expect(await actionsOf('u-anh')).toContain('CHANGE_COVER')
    expect(await actionsOf('u-ha')).not.toContain('CHANGE_COVER')
    expect(await actionsOf('u-anh', 'e-contest')).not.toContain('CHANGE_COVER')
  })

  it('từ chối thành viên thường kèm lý do và giữ nguyên ảnh cũ (BR-ACL-01)', async () => {
    const before = { coverUrl: eventOf('e-winter').coverUrl, version: eventOf('e-winter').version }
    signInAs('u-ha')
    expect(await postEmptyCover('e-winter')).toMatchObject({ status: 403, detail: expect.stringContaining('đổi ảnh bìa sự kiện') })
    expect({ coverUrl: eventOf('e-winter').coverUrl, version: eventOf('e-winter').version }).toEqual(before)
  })

  it('từ chối sự kiện đã đóng, và báo thiếu tệp khi không gửi ảnh', async () => {
    signInAs('u-anh')
    expect(await postEmptyCover('e-contest')).toMatchObject({ status: 422, code: 'EVENT_READ_ONLY' })
    expect(await postEmptyCover('e-winter')).toMatchObject({ status: 400, code: 'VALIDATION' })
  })

  it('15 sự kiện mẫu đều có ảnh bìa, sự kiện mới tạo thì chưa có', async () => {
    for (const id of SEED_IDS) expect(eventOf(id).coverUrl).toMatch(/^\/mockMedia\/events\/[a-zA-Z]+\.jpg$/)
    signInAs('u-anh')
    expect((await eventRepository.get('c-guitar', 'e-winter')).coverUrl).toBe('/mockMedia/events/winter.jpg')
    const start = Date.now() + 5 * 86_400_000
    const created = await eventRepository.create('c-guitar', {
      name: 'Buổi tập mở',
      description: '',
      startAt: new Date(start).toISOString(),
      endAt: new Date(start + 7_200_000).toISOString(),
      format: 'OFFLINE',
      location: 'Phòng tập',
      onlineUrl: null,
      capacity: null,
      registrationDeadline: null,
      openToGuests: false,
      publicActivity: false,
      leadUserId: 'u-kiet',
    })
    expect(created.coverUrl).toBeNull()
  })

  it('kiểm tệp ở trình duyệt trước khi gửi', () => {
    let calls = 0
    server.use(http.post(`${API}/clubs/:clubId/events/:eventId/cover`, () => {
      calls += 1
      return HttpResponse.json({}, { status: 500 })
    }))
    signInAs('u-bao')
    const { result } = renderHook(() => useEventCoverUpload('c-guitar', 'e-winter'), { wrapper: createTestWrapper().wrapper })
    act(() => result.current.upload(new File(['x'], 'bia.gif', { type: 'image/gif' })))
    expect(result.current.errorMessage).toBe('Ảnh bìa sự kiện chỉ nhận tệp JPG hoặc PNG.')
    expect(result.current.pending).toBe(false)
    expect(calls).toBe(0)
  })

  it('hiện ảnh khi có, không có thì về dải màu', () => {
    const { container, rerender } = render(<EventCover seed="e-winter" coverUrl="/mockMedia/events/winter.jpg" />)
    expect(container.querySelector('img')).toHaveAttribute('src', '/mockMedia/events/winter.jpg')
    rerender(<EventCover seed="e-winter" coverUrl={null} />)
    expect(container.querySelector('img')).toBeNull()
  })
})
