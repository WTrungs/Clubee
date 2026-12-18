import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Tabs, TabsBar } from './Tabs'

describe('TabsBar', () => {
  it('shows a count only on tabs that receive one', () => {
    render(
      <Tabs value="all">
        <TabsBar
          active="all"
          items={[
            { value: 'all', label: 'Tất cả' },
            { value: 'pending', label: 'Chờ duyệt', count: 2 },
          ]}
        />
      </Tabs>,
    )
    expect(screen.getByRole('tab', { name: 'Tất cả' })).toHaveTextContent(/^Tất cả$/)
    expect(screen.getByRole('tab', { name: /^Chờ duyệt/ })).toHaveTextContent('Chờ duyệt2')
  })
})
