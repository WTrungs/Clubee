import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { preparePresidencyTransferFixture } from '@/api/mocks/presidencyTransferFixtures'
import { db } from '@/api/mocks/db'
import { createTestWrapper, signInAs } from '@/testUtils'
import { presidencyTransferRepository } from '../model/presidencyTransferRepository'
import { usePresidencyTransfersViewModel } from './usePresidencyTransfersViewModel'

describe('usePresidencyTransfersViewModel', () => {
  it('loads candidates for the selected request and handles a concurrent completion', async () => {
    const f = preparePresidencyTransferFixture()
    signInAs(f.requesterId)
    const request = await presidencyTransferRepository.create(f.clubId, 'Lý do hợp lệ')
    signInAs(f.adminId)
    const { wrapper } = createTestWrapper()
    const { result } = renderHook(usePresidencyTransfersViewModel, { wrapper })
    await waitFor(() => expect(result.current.rows).toHaveLength(1))
    act(() => result.current.open(request))
    await waitFor(() => expect(result.current.candidates.length).toBeGreaterThan(0))
    act(() => result.current.setCandidateId(f.candidateId))
    const stored = db.presidencyTransferRequests.find((item) => item.id === request.id)
    if (stored) stored.status = 'COMPLETED'
    act(() => result.current.submit())
    await waitFor(() => expect(result.current.conflict).toBe(true))
    act(() => result.current.reload())
    await waitFor(() => expect(result.current.rows).toHaveLength(0))
    expect(result.current.candidateId).toBe('')
  })
})
