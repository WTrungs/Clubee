import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, Outlet, createMemoryRouter, RouterProvider } from 'react-router'
import { describe, expect, it } from 'vitest'
import { chainReturnState, readReturnState, useChainedReturnState, useGoBack, useReturnState } from './useReturnNavigation'

function ListPage() {
  const state = useReturnState()
  return (
    <Link to="/items/1" state={state}>
      Mở mục 1
    </Link>
  )
}

function DetailPage() {
  const goBack = useGoBack('/list')
  const chained = useChainedReturnState()
  return (
    <>
      <button type="button" onClick={goBack}>
        Quay lại
      </button>
      <Link to="/items/2" state={chained}>
        Mở mục 2
      </Link>
    </>
  )
}

function setup(initialEntries: Array<string | { pathname: string; search?: string; state?: unknown }>) {
  const router = createMemoryRouter(
    [
      {
        element: <Outlet />,
        children: [
          { path: '/list', element: <ListPage /> },
          { path: '/items/:id', element: <DetailPage /> },
          { path: '/elsewhere', element: <p>Nơi khác</p> },
        ],
      },
    ],
    { initialEntries, initialIndex: initialEntries.length - 1 },
  )
  render(<RouterProvider router={router} />)
  return router
}

describe('quay lại từ trang chi tiết', () => {
  it('chỉ nhận đường dẫn nội bộ trong state', () => {
    expect(readReturnState({ returnTo: '/list?page=2', returnDepth: 1 })).toEqual({ returnTo: '/list?page=2', returnDepth: 1 })
    expect(readReturnState({ returnTo: '//evil.example' })).toBeNull()
    expect(readReturnState({ returnTo: 'https://evil.example' })).toBeNull()
    expect(readReturnState({ returnTo: '/list', returnDepth: -2 })).toEqual({ returnTo: '/list' })
    expect(readReturnState(null)).toBeNull()
  })

  it('đi tiếp sang mục liên quan thì cộng thêm một bước lùi, giữ nguyên trang danh sách', () => {
    expect(chainReturnState({ returnTo: '/list?q=a', returnDepth: 2 }, '/items/1')).toEqual({ returnTo: '/list?q=a', returnDepth: 3 })
    expect(chainReturnState({ returnTo: '/list?q=a' }, '/items/1')).toEqual({ returnTo: '/list?q=a' })
    expect(chainReturnState(null, '/items/1')).toEqual({ returnTo: '/items/1', returnDepth: 1 })
  })

  it('lùi đúng về mục lịch sử của danh sách, kể cả sau khi mở tiếp mục liên quan', async () => {
    const user = userEvent.setup()
    const router = setup(['/elsewhere', '/list?status=DONE&page=2'])
    await user.click(screen.getByRole('link', { name: 'Mở mục 1' }))
    await user.click(await screen.findByRole('link', { name: 'Mở mục 2' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/items/2'))
    await user.click(screen.getByRole('button', { name: 'Quay lại' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/list'))
    expect(router.state.location.search).toBe('?status=DONE&page=2')
    expect(router.state.historyAction).toBe('POP')
  })

  it('mở thẳng bằng link thì về trang mặc định', async () => {
    const user = userEvent.setup()
    const direct = setup(['/items/1'])
    await user.click(screen.getByRole('button', { name: 'Quay lại' }))
    await waitFor(() => expect(direct.state.location.pathname).toBe('/list'))
    direct.dispose()
  })

  it('đến từ link cũ đã chuyển hướng thì về trang ghi trong state', async () => {
    const user = userEvent.setup()
    const legacy = setup([{ pathname: '/items/1', state: { returnTo: '/list?status=DONE' } }])
    await user.click(screen.getByRole('button', { name: 'Quay lại' }))
    await waitFor(() => expect(legacy.state.location.search).toBe('?status=DONE'))
    expect(legacy.state.historyAction).toBe('PUSH')
  })
})
