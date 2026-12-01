import { act, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { readSidebarCollapsed, rememberSidebarCollapsed, useSidebarCollapsed } from './sidebarState'

afterEach(() => {
  localStorage.clear()
  vi.restoreAllMocks()
})

describe('trạng thái thu gọn thanh bên', () => {
  it('mặc định mở rộng, nhớ lại sau khi thu gọn', () => {
    expect(readSidebarCollapsed()).toBe(false)
    rememberSidebarCollapsed(true)
    expect(readSidebarCollapsed()).toBe(true)
    rememberSidebarCollapsed(false)
    expect(readSidebarCollapsed()).toBe(false)
  })

  it('bộ nhớ bị chặn thì coi như mở rộng, không lỗi', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    expect(readSidebarCollapsed()).toBe(false)
    expect(() => rememberSidebarCollapsed(true)).not.toThrow()
  })

  it('hook đảo trạng thái và lưu lại', () => {
    const { result } = renderHook(() => useSidebarCollapsed())
    expect(result.current[0]).toBe(false)
    act(() => result.current[1]())
    expect(result.current[0]).toBe(true)
    expect(readSidebarCollapsed()).toBe(true)
    act(() => result.current[1]())
    expect(result.current[0]).toBe(false)
  })
})
