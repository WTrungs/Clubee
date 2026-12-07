import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { useQueryParams } from './useQueryParams'

function Probe() {
  const [searchParams, setQueryParams] = useQueryParams()
  return (
    <>
      <p>query: {searchParams.toString()}</p>
      <button type="button" onClick={() => setQueryParams({ tab: 'a' })}>
        push
      </button>
      <button type="button" onClick={() => setQueryParams({ tab: 'b' }, { replace: true })}>
        replace
      </button>
      <button type="button" onClick={() => setQueryParams({ tab: 'c' }, { preventScrollReset: false })}>
        top
      </button>
    </>
  )
}

function setup() {
  const router = createMemoryRouter([{ path: '/list', element: <Probe /> }], { initialEntries: ['/list'] })
  render(<RouterProvider router={router} />)
  return router
}

describe('useQueryParams', () => {
  it('changes only the query and keeps the scroll position', async () => {
    const router = setup()
    await userEvent.click(screen.getByRole('button', { name: 'push' }))
    await waitFor(() => expect(router.state.location.search).toBe('?tab=a'))
    expect(router.state.location.pathname).toBe('/list')
    expect(router.state.historyAction).toBe('PUSH')
    expect(router.state.preventScrollReset).toBe(true)
    expect(screen.getByText('query: tab=a')).toBeInTheDocument()
  })

  it('keeps the other navigation options of the caller', async () => {
    const router = setup()
    await userEvent.click(screen.getByRole('button', { name: 'replace' }))
    await waitFor(() => expect(router.state.location.search).toBe('?tab=b'))
    expect(router.state.historyAction).toBe('REPLACE')
    expect(router.state.preventScrollReset).toBe(true)
  })

  it('lets a caller scroll back to the top on purpose', async () => {
    const router = setup()
    await userEvent.click(screen.getByRole('button', { name: 'top' }))
    await waitFor(() => expect(router.state.location.search).toBe('?tab=c'))
    expect(router.state.preventScrollReset).toBe(false)
  })
})
