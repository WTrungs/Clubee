import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { preparePresidencyTransferFixture } from '@/api/mocks/presidencyTransferFixtures'
import { createTestWrapper, signInAs } from '@/testUtils'
import { presidencyTransferRepository } from '../model/presidencyTransferRepository'
import { PresidencyTransfersPage } from './PresidencyTransfersPage'

describe('PresidencyTransfersPage', () => {
  it('shows the reason and allows selection and confirmation', async () => {
    const f = preparePresidencyTransferFixture()
    signInAs(f.requesterId)
    await presidencyTransferRepository.create(f.clubId, 'Khôi phục điều hành CLB')
    signInAs(f.adminId)
    const { wrapper } = createTestWrapper()
    render(<PresidencyTransfersPage />, { wrapper })
    fireEvent.click(await screen.findByRole('button', { name: 'Xử lý yêu cầu' }))
    const select = await screen.findByRole('combobox', { name: 'Chủ nhiệm mới' })
    await waitFor(() => expect(select.querySelectorAll('option').length).toBeGreaterThan(1))
    fireEvent.change(select, { target: { value: f.candidateId } })
    fireEvent.click(screen.getByRole('button', { name: 'Chuyển quyền chủ nhiệm' }))
    expect(await screen.findByRole('dialog', { name: 'Xác nhận chuyển quyền chủ nhiệm' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận chuyển quyền' }))
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Xử lý yêu cầu' })).not.toBeInTheDocument())
  })
})
