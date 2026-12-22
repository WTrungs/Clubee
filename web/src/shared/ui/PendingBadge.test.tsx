import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { PendingBadge } from './PendingBadge'

describe('PendingBadge', () => {
  it('shows how many items wait for the viewer', () => {
    render(<PendingBadge count={2} />)
    expect(screen.getByText('2 chờ bạn xử lý')).toBeInTheDocument()
  })

  it('renders nothing when nothing waits', () => {
    const { container } = render(<PendingBadge count={0} />)
    expect(container).toBeEmptyDOMElement()
  })
})
