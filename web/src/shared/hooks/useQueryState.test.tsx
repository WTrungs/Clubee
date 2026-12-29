import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { flushSync } from 'react-dom'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { describe, expect, it } from 'vitest'
import { useQueryUpdater } from './useQueryState'

function Probe() {
  const [searchParams, update] = useQueryUpdater()
  const [renders, setRenders] = useState(0)
  return (
    <>
      <p>query: {searchParams.toString()}</p>
      <p>renders: {renders}</p>
      <button
        type="button"
        onClick={() => {
          update((next) => next.set('layout', 'list'))
          flushSync(() => setRenders((count) => count + 1))
          update((next) => next.set('priority', 'HIGH'))
        }}
      >
        both
      </button>
      <button type="button" onClick={() => update((next) => next.set('page', '2'))}>
        page
      </button>
    </>
  )
}

function setup() {
  const router = createMemoryRouter([{ path: '/list', element: <Probe /> }], { initialEntries: ['/list'] })
  render(<RouterProvider router={router} />)
  return router
}

describe('useQueryUpdater', () => {
  it('keeps the first change when the component renders again before the router commits it', async () => {
    const router = setup()
    await userEvent.click(screen.getByRole('button', { name: 'both' }))
    await waitFor(() => expect(router.state.location.search).toBe('?layout=list&priority=HIGH'))
    expect(await screen.findByText('query: layout=list&priority=HIGH')).toBeInTheDocument()
  })

  it('starts from the current address after a navigation from elsewhere', async () => {
    const router = setup()
    await userEvent.click(screen.getByRole('button', { name: 'both' }))
    await screen.findByText('query: layout=list&priority=HIGH')
    await router.navigate('/list?due=OVERDUE')
    await screen.findByText('query: due=OVERDUE')
    await userEvent.click(screen.getByRole('button', { name: 'page' }))
    await waitFor(() => expect(router.state.location.search).toBe('?due=OVERDUE&page=2'))
  })
})
