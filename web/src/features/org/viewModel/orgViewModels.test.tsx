import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { db } from '@/api/mocks/db'
import { grantPosition } from '@/api/mocks/mockPermissions'
import { vnDate } from '@/api/mocks/mockTime'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { formatDate } from '@/shared/format/formatDate'
import { createTestWrapper, signInAs } from '@/testUtils'
import { orgRepository } from '../model/orgRepository'
import { roleRepository } from '../model/roleRepository'
import { useAssignPositionViewModel } from './useAssignPositionViewModel'
import { useRevokePositionViewModel } from './useRevokePositionViewModel'

async function clubWrapper(clubId: string) {
  const club = await clubRepository.getClub(clubId)
  const { wrapper: Base } = createTestWrapper()
  return ({ children }: { children: ReactNode }) => (
    <Base>
      <ClubContext.Provider value={{ clubId, club }}>{children}</ClubContext.Provider>
    </Base>
  )
}

const roleId = (key: string) => `role-c-guitar-${key}`

describe('useAssignPositionViewModel (FR-ORG-02)', () => {
  it('assigns an event custom role with an explicit scope and dates beyond the term', async () => {
    signInAs('u-anh')
    const role = await roleRepository.createRole('c-guitar', { name: 'Điều phối sự kiện', color: 'blue', level: 5, scopeType: 'EVENT', permissions: ['TASK-01'] })
    const options = await orgRepository.assignableRoles('c-guitar')
    const option = options.find((item) => item.roleId === role.id)
    expect(option?.kind).toBe('EVENT_CUSTOM')
    expect(option?.scopes?.length).toBeGreaterThan(0)
    const onDone = vi.fn()
    const { result } = renderHook(() => useAssignPositionViewModel({}, options, onDone), { wrapper: await clubWrapper('c-guitar') })
    act(() => result.current.setRoleId(role.id))
    expect(result.current.termEnd).toBeNull()
    expect(result.current.form.getValues('endDate')).toBe('')
    act(() => result.current.setDepartmentId(option?.scopes?.[0]?.scopeId ?? ''))
    await waitFor(() => expect(result.current.candidates.length).toBeGreaterThan(0))
    const person = result.current.candidates[0]!
    act(() => {
      result.current.setUserId(person.id)
      result.current.form.setValue('endDate', formatDate(vnDate(730)))
    })
    await act(async () => { await result.current.submit() })
    await waitFor(() => expect(onDone).toHaveBeenCalledOnce())
    expect(db.positions.find((position) => position.roleId === role.id && position.userId === person.id))
      .toMatchObject({ role: 'EVENT_CUSTOM', scopeId: option?.scopes?.[0]?.scopeId, termId: null, endOn: vnDate(730) })
  })
  it('offers only roles of a lower level than the assigner, including custom roles, never the level 1 role', async () => {
    signInAs('u-mai')
    const treasurerOptions = await orgRepository.assignableRoles('c-guitar')
    expect(treasurerOptions.map((option) => option.roleId)).toEqual([roleId('department-head'), roleId('department-vice-head'), roleId('secretary')])
    const treasurer = renderHook(() => useAssignPositionViewModel({ role: 'VICE_PRESIDENT' }, treasurerOptions, () => {}), { wrapper: await clubWrapper('c-guitar') })
    expect(treasurer.result.current.roleId).toBe('')

    signInAs('u-anh')
    const presidentOptions = await orgRepository.assignableRoles('c-guitar')
    expect(presidentOptions.map((option) => option.kind)).toEqual(['VICE_PRESIDENT', 'TREASURER', 'DEPARTMENT_HEAD', 'DEPARTMENT_VICE_HEAD', 'CUSTOM'])
    const president = renderHook(() => useAssignPositionViewModel({ role: 'DEPARTMENT_HEAD' }, presidentOptions, () => {}), { wrapper: await clubWrapper('c-guitar') })
    expect(president.result.current.roleId).toBe(roleId('department-head'))
    expect(president.result.current.needsDepartment).toBe(true)
  })

  it('drops the chosen person when the role changes, so a hidden choice is never sent', async () => {
    signInAs('u-anh')
    const wrapper = await clubWrapper('c-guitar')
    const options = await orgRepository.assignableRoles('c-guitar')
    const { result } = renderHook(() => useAssignPositionViewModel({}, options, () => {}), { wrapper })

    act(() => result.current.setRoleId(roleId('vice-president')))
    await waitFor(() => expect(result.current.candidates.length).toBeGreaterThan(0))
    act(() => result.current.setUserId('u-long'))
    expect(result.current.userId).toBe('u-long')

    act(() => result.current.setRoleId(roleId('treasurer')))
    expect(result.current.userId).toBe('')
    act(() => result.current.setRoleId(roleId('department-head')))
    act(() => result.current.setDepartmentId('d-design'))
    expect(result.current.userId).toBe('')
  })

  it('keeps a person opened from the member profile and flags when they are not eligible', async () => {
    signInAs('u-anh')
    const wrapper = await clubWrapper('c-guitar')
    const options = await orgRepository.assignableRoles('c-guitar')
    const { result } = renderHook(() => useAssignPositionViewModel({ userId: 'u-vy', userName: 'Hoàng Thảo Vy' }, options, () => {}), { wrapper })

    act(() => result.current.setRoleId(roleId('department-head')))
    act(() => result.current.setDepartmentId('d-design'))
    expect(result.current.userId).toBe('u-vy')
    await waitFor(() => expect(result.current.presetIneligible).toBe(true))

    act(() => result.current.setDepartmentId('d-media'))
    await waitFor(() => expect(result.current.presetIneligible).toBe(false))
  })

  it('assigns a custom club role and the holder gains its permissions', async () => {
    signInAs('u-anh')
    const wrapper = await clubWrapper('c-guitar')
    const options = await orgRepository.assignableRoles('c-guitar')
    const onDone = vi.fn()
    const { result } = renderHook(() => useAssignPositionViewModel({}, options, onDone), { wrapper })
    act(() => result.current.setRoleId(roleId('secretary')))
    expect(result.current.needsDepartment).toBe(false)
    await waitFor(() => expect(result.current.candidates.some((candidate) => candidate.id === 'u-long')).toBe(true))
    act(() => result.current.setUserId('u-long'))
    await act(async () => {
      await result.current.submit()
    })
    await waitFor(() => expect(onDone).toHaveBeenCalled())
    const granted = db.positions.find((position) => position.userId === 'u-long' && position.roleId === roleId('secretary'))
    expect(granted?.role).toBe('CUSTOM')
    const listed = (await orgRepository.positions('c-guitar', { userId: 'u-long' })).content.find((position) => position.roleRef.id === roleId('secretary'))
    expect(listed?.roleRef.name).toBe('Thư ký')
    expect(listed?.scope.type).toBe('CLUB')
  })

  it('clears the chosen person after a 409 because they already hold the role', async () => {
    signInAs('u-anh')
    const wrapper = await clubWrapper('c-guitar')
    const options = await orgRepository.assignableRoles('c-guitar')
    const { result } = renderHook(() => useAssignPositionViewModel({}, options, () => {}), { wrapper })
    act(() => result.current.setRoleId(roleId('vice-president')))
    await waitFor(() => expect(result.current.candidates.length).toBeGreaterThan(0))
    act(() => result.current.setUserId('u-long'))
    grantPosition({ userId: 'u-long', clubId: 'c-guitar', role: 'VICE_PRESIDENT', scopeId: 'c-guitar', assignedBy: 'u-anh' })

    await act(async () => {
      await result.current.submit()
    })
    await waitFor(() => expect(result.current.errorMessage).toContain('đang giữ chức vụ này'))
    expect(result.current.userId).toBe('')
  })
})

describe('useRevokePositionViewModel when the term is past its end (BR-TERM-02)', () => {
  it('accepts a handover date from today on, because the position lasts until the handover is done', async () => {
    signInAs('u-anh')
    const term = db.terms.find((candidate) => candidate.id === 't-guitar-2026')
    const oldEnd = term?.endOn
    if (term) term.endOn = vnDate(-1)
    for (const position of db.positions) if (position.clubId === 'c-guitar' && position.endOn === oldEnd) position.endOn = vnDate(-1)
    const treasurer = (await orgRepository.positions('c-guitar', { scopeId: 'c-guitar' })).content.find((position) => position.role === 'TREASURER')
    if (!treasurer) throw new Error('Thiếu Thủ quỹ trong seed')
    expect(treasurer.untilHandover).toBe(true)

    const onDone = vi.fn()
    const wrapper = await clubWrapper('c-guitar')
    const { result } = renderHook(() => useRevokePositionViewModel(treasurer, onDone), { wrapper })
    expect(result.current.lastDay).toBeNull()
    act(() => {
      result.current.form.setValue('reason', 'Thôi giữ chức Thủ quỹ.')
      result.current.form.setValue('handoverDate', formatDate(`${vnDate(3)}T12:00:00+07:00`))
    })
    await act(() => result.current.submit())

    await waitFor(() => expect(onDone).toHaveBeenCalledOnce())
    expect(db.positions.find((position) => position.id === treasurer.id)?.endOn).toBe(vnDate(2))
  })
})
