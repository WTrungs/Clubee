import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { RecruitmentSummary } from '../model/recruitmentTypes'
import { useRecruitmentsViewModel } from '../viewModel/useRecruitmentViewModels'
import { RecruitmentsPage } from './RecruitmentsPage'

vi.mock('../viewModel/useRecruitmentViewModels', () => ({ useRecruitmentsViewModel: vi.fn() }))
vi.mock('./RecruitmentFormSheet', () => ({ RecruitmentFormSheet: () => null }))

const summary: RecruitmentSummary = {
  id: 'rec-sample',
  name: 'Đợt tuyển mẫu',
  opensAt: '2027-01-01T08:00:00+07:00',
  closesAt: '2027-01-15T22:00:00+07:00',
  status: 'UPCOMING',
  quotaTotal: 5,
  roundCount: 2,
  applicationCount: null,
  actionCount: null,
}

function show(row: RecruitmentSummary) {
  vi.mocked(useRecruitmentsViewModel).mockReturnValue({
    clubId: 'c-sample', clubName: 'CLB mẫu', canView: true, canCreate: false,
    rows: [row], loading: false, error: null, refetch: vi.fn(), page: 0, totalPages: 1,
    totalElements: 1, pageSize: 20, setPage: vi.fn(), formOpen: false, openForm: vi.fn(),
    closeForm: vi.fn(), detailPath: (id) => `/clubs/c-sample/recruitments/${id}`,
  })
  render(<MemoryRouter><RecruitmentsPage /></MemoryRouter>)
}

beforeEach(() => vi.clearAllMocks())

describe('recruitment counts (ORG-F F1)', () => {
  it('shows unavailable data without presenting it as zero or a pending badge', () => {
    show(summary)
    expect(screen.getByText(/Chưa có dữ liệu đơn ứng tuyển/)).toBeInTheDocument()
    expect(screen.queryByText(/0 đơn/)).not.toBeInTheDocument()
    expect(screen.queryByText(/chờ bạn xử lý/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Đợt tuyển mẫu/ })).toHaveAttribute('href', '/clubs/c-sample/recruitments/rec-sample')
  })

  it('preserves real zero counts and pending counts from a supported source', () => {
    show({ ...summary, applicationCount: 0, actionCount: 2 })
    expect(screen.getByText(/0 đơn/)).toBeInTheDocument()
    expect(screen.getByText('2 chờ bạn xử lý')).toBeInTheDocument()
    expect(screen.queryByText(/Chưa có dữ liệu/)).not.toBeInTheDocument()
  })
})
