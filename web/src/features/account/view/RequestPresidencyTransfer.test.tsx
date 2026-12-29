import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { db } from '@/api/mocks/db'
import { preparePresidencyTransferFixture } from '@/api/mocks/presidencyTransferFixtures'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { createTestWrapper, signInAs } from '@/testUtils'
import { RequestPresidencyTransfer } from './RequestPresidencyTransfer'

describe('RequestPresidencyTransfer', () => {
  it('submits a reason for the current club after server confirmation', async () => {
    const f = preparePresidencyTransferFixture()
    signInAs(f.requesterId)
    const club = await clubRepository.getClub(f.clubId)
    const { wrapper } = createTestWrapper()
    render(<ClubContext.Provider value={{ clubId: f.clubId, club }}><RequestPresidencyTransfer /></ClubContext.Provider>, { wrapper })
    fireEvent.click(screen.getByRole('button', { name: 'Gửi yêu cầu chuyển quyền' }))
    expect(screen.getByRole('dialog', { name: 'Yêu cầu chuyển quyền chủ nhiệm' })).toHaveTextContent(club.name)
    fireEvent.change(screen.getByRole('textbox', { name: 'Lý do' }), { target: { value: '  Khôi phục điều hành CLB  ' } })
    fireEvent.click(screen.getByRole('button', { name: 'Gửi yêu cầu' }))
    await waitFor(() => expect(db.presidencyTransferRequests).toHaveLength(1))
    expect(db.presidencyTransferRequests[0]).toMatchObject({ clubId: f.clubId, reason: 'Khôi phục điều hành CLB' })
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('hides the action when the server does not allow it', async () => {
    signInAs('u-ha')
    const club = await clubRepository.getClub('c-guitar')
    const { wrapper } = createTestWrapper()
    render(<ClubContext.Provider value={{ clubId: club.id, club: { ...club, allowedActions: [] } }}><RequestPresidencyTransfer /></ClubContext.Provider>, { wrapper })
    expect(screen.queryByRole('button', { name: 'Gửi yêu cầu chuyển quyền' })).not.toBeInTheDocument()
  })
})
