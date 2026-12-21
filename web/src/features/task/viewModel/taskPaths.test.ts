import { describe, expect, it } from 'vitest'
import { legacyTaskRedirect, taskPath } from './taskPaths'

describe('đường dẫn trang chi tiết việc', () => {
  it('mã có ký tự đặc biệt được mã hóa', () => {
    expect(taskPath('c-guitar', 't 1/2')).toBe('/clubs/c-guitar/tasks/t%201%2F2')
  })

  it('link cũ ở Công việc của tôi chuyển sang trang việc, giữ phần query còn lại để quay lại', () => {
    expect(legacyTaskRedirect('/me/tasks', '?status=DONE&task=t-intro-post&taskClub=c-guitar&page=2')).toEqual({
      to: '/clubs/c-guitar/tasks/t-intro-post',
      returnTo: '/me/tasks?status=DONE&page=2',
    })
  })

  it('link cũ ở trang Công việc của CLB lấy mã CLB từ route', () => {
    expect(legacyTaskRedirect('/clubs/c-guitar/tasks', '?task=t-cover', 'c-guitar')).toEqual({ to: '/clubs/c-guitar/tasks/t-cover', returnTo: '/clubs/c-guitar/tasks' })
  })

  it('thiếu mã việc hoặc mã CLB thì không chuyển', () => {
    expect(legacyTaskRedirect('/me/tasks', '?task=t-cover')).toBeNull()
    expect(legacyTaskRedirect('/me/tasks', '?status=DONE')).toBeNull()
  })
})
