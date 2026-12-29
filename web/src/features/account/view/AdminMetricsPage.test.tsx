import { render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { AdminMetricsPage } from './AdminMetricsPage'

vi.mock('../viewModel/useAdminMetricsViewModel', () => ({
  useAdminMetricsViewModel: () => ({
    loading: false,
    error: null,
    metrics: {
      clubCount: 1,
      accounts: { ACTIVE: 2, LOCKED: 0, PENDING_VERIFICATION: 0 },
      activeLast30Days: 1,
      systemErrorsLast24h: null,
      generatedAt: '2026-12-21T12:00:00Z',
    },
  }),
}))

describe('AdminMetricsPage', () => {
  it('cho biết khi chưa có đủ dữ liệu lỗi trong 24 giờ', () => {
    render(<AdminMetricsPage />)
    expect(screen.getByText('Chưa đủ dữ liệu cho 24 giờ.')).toBeInTheDocument()
  })
})
