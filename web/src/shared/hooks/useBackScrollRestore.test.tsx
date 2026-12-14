import { act, render } from '@testing-library/react'
import { createMemoryRouter, Outlet, RouterProvider, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ScrollToOnMount, useBackScrollRestore } from './useBackScrollRestore'

function Layout() {
  const location = useLocation()
  const y = useBackScrollRestore()
  return (
    <div key={location.pathname}>
      <ScrollToOnMount y={y} />
      <Outlet />
    </div>
  )
}

const setScrollY = (value: number) => Object.defineProperty(window, 'scrollY', { value, configurable: true })
const scrollPageTo = (value: number) => {
  setScrollY(value)
  window.dispatchEvent(new Event('scroll'))
}

describe('giữ vị trí cuộn khi lùi về danh sách', () => {
  const scrollTo = vi.fn()
  beforeEach(() => {
    scrollTo.mockReset()
    vi.stubGlobal('scrollTo', scrollTo)
  })
  afterEach(() => {
    vi.unstubAllGlobals()
    setScrollY(0)
  })

  function setup() {
    const router = createMemoryRouter(
      [
        {
          element: <Layout />,
          children: [
            { path: '/list', element: <p>Danh sách</p> },
            { path: '/detail', element: <p>Chi tiết</p> },
          ],
        },
      ],
      { initialEntries: ['/list'] },
    )
    render(<RouterProvider router={router} />)
    return router
  }

  it('lùi lịch sử thì cuộn về đúng chỗ đã rời danh sách', async () => {
    const router = setup()
    scrollPageTo(1200)
    await act(() => router.navigate('/detail'))
    expect(scrollTo).not.toHaveBeenCalled()
    scrollPageTo(150)
    await act(() => router.navigate(-1))
    expect(router.state.location.pathname).toBe('/list')
    expect(scrollTo).toHaveBeenLastCalledWith(0, 1200)
  })

  it('trang cũ co lại làm trình duyệt kéo về đầu trước khi lưu thì vẫn nhớ chỗ đã cuộn', async () => {
    const router = setup()
    scrollPageTo(640)
    setScrollY(0)
    await act(() => router.navigate('/detail'))
    window.dispatchEvent(new Event('scroll'))
    await act(() => router.navigate(-1))
    expect(scrollTo).toHaveBeenLastCalledWith(0, 640)
  })

  it('bấm link mới tới danh sách thì không cuộn theo vị trí cũ', async () => {
    const router = setup()
    scrollPageTo(900)
    await act(() => router.navigate('/detail'))
    await act(() => router.navigate('/list'))
    expect(scrollTo).not.toHaveBeenCalled()
  })
})
