import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Tabs, TabsBar } from './Tabs'

describe('TabsBar', () => {
  it('chỉ tab có mục cần xử lý mới có chấm đỏ kèm chữ cho trình đọc màn hình', () => {
    render(
      <Tabs value="all">
        <TabsBar
          active="all"
          items={[
            { value: 'all', label: 'Tất cả' },
            { value: 'pending', label: 'Chờ duyệt', count: 2, attention: true },
          ]}
        />
      </Tabs>,
    )
    expect(screen.getByRole('tab', { name: 'Tất cả' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: /^Chờ duyệt.*Cần bạn xử lý$/ })).toBeInTheDocument()
    expect(screen.getAllByText('Cần bạn xử lý')).toHaveLength(1)
  })
})
