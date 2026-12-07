import { describe, expect, it } from 'vitest'
import { backlogPath, legacyMemberRedirect, memberPath } from './memberPaths'

describe('đường dẫn trang chi tiết thành viên', () => {
  it('dựng đường dẫn trang chi tiết và tab Tồn đọng', () => {
    expect(memberPath('c-guitar', 'm-guitar-linh')).toBe('/clubs/c-guitar/members/m-guitar-linh')
    expect(backlogPath('c-guitar', 'u x')).toBe('/clubs/c-guitar/members?tab=backlog&former=u%20x')
  })

  it('link cũ ?member= chuyển sang trang chi tiết, giữ bộ lọc còn lại để quay lại', () => {
    expect(legacyMemberRedirect('c-guitar', '?status=ACTIVE&member=m-guitar-linh')).toEqual({
      to: '/clubs/c-guitar/members/m-guitar-linh',
      returnTo: '/clubs/c-guitar/members?status=ACTIVE',
    })
    expect(legacyMemberRedirect('c-guitar', '?member=m-1')?.returnTo).toBe('/clubs/c-guitar/members')
    expect(legacyMemberRedirect('c-guitar', '?tab=requests')).toBeNull()
  })
})
