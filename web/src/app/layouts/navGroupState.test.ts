import { act, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { buildNavigation } from '../navigation'
import { activeGroupOf, readOpenGroups, rememberOpenGroups, useNavGroups } from './navGroupState'

afterEach(() => {
  localStorage.clear()
  vi.restoreAllMocks()
})

const board = buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', ['VIEW_CLUB_REPORT'])

describe('nhóm thu gọn ở thanh bên', () => {
  it('tìm nhóm chứa trang đang xem, kể cả trang con; Tổng quan và mục cá nhân không thuộc nhóm nào', () => {
    expect(activeGroupOf(board, '/clubs/c-guitar/members')).toBe('Nhân sự')
    expect(activeGroupOf(board, '/clubs/c-guitar/members/m-1')).toBe('Nhân sự')
    expect(activeGroupOf(board, '/clubs/c-guitar/finance/transactions/tx-1')).toBe('Nguồn lực')
    expect(activeGroupOf(board, '/clubs/c-guitar/reports')).toBe('Quản trị')
    expect(activeGroupOf(board, '/clubs/c-guitar')).toBeNull()
    expect(activeGroupOf(board, '/me/tasks')).toBeNull()
    expect(activeGroupOf(buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', []), '/clubs/c-guitar/reports')).toBeNull()
  })

  it('mặc định chỉ mở nhóm chứa trang đang xem; đóng, mở được và nhớ lại', () => {
    const { result } = renderHook(() => useNavGroups(board, '/clubs/c-guitar/tasks'))
    expect(result.current.isOpen('Hoạt động')).toBe(true)
    expect(result.current.isOpen('Nhân sự')).toBe(false)
    act(() => result.current.toggle('Nguồn lực'))
    expect(result.current.isOpen('Nguồn lực')).toBe(true)
    act(() => result.current.toggle('Hoạt động'))
    expect(result.current.isOpen('Hoạt động')).toBe(false)
    expect(readOpenGroups()).toEqual(['Nguồn lực'])
  })

  it('sang trang thuộc nhóm đang đóng thì nhóm tự mở; mục hiện muộn theo quyền cũng mở nhóm', () => {
    const { result, rerender } = renderHook(({ sections, path }) => useNavGroups(sections, path), {
      initialProps: { sections: buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', []), path: '/clubs/c-guitar/reports' },
    })
    expect(result.current.isOpen('Quản trị')).toBe(false)
    rerender({ sections: board, path: '/clubs/c-guitar/reports' })
    expect(result.current.isOpen('Quản trị')).toBe(true)
    act(() => result.current.toggle('Quản trị'))
    rerender({ sections: board, path: '/clubs/c-guitar/members' })
    expect(result.current.isOpen('Nhân sự')).toBe(true)
    expect(result.current.isOpen('Quản trị')).toBe(false)
  })

  it('bộ nhớ hỏng hoặc bị chặn thì coi như chưa mở nhóm nào, không lỗi', () => {
    localStorage.setItem('clubee.navGroups', '{oops')
    expect(readOpenGroups()).toEqual([])
    localStorage.setItem('clubee.navGroups', JSON.stringify(['Nhân sự', 3]))
    expect(readOpenGroups()).toEqual(['Nhân sự'])
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    expect(readOpenGroups()).toEqual([])
    expect(rememberOpenGroups(['Nhân sự'])).toBe(false)
  })
})
