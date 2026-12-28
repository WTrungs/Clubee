import { act, fireEvent, render, renderHook, screen, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { db } from '@/api/mocks/db'
import { grantPosition } from '@/api/mocks/mockPermissions'
import { vnDate } from '@/api/mocks/mockTime'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { formatDate } from '@/shared/format/formatDate'
import { createTestWrapper, signInAs } from '@/testUtils'
import { orgRepository } from '../model/orgRepository'
import { roleRepository } from '../model/roleRepository'
import type { PermissionGroupView } from '../model/roleTypes'
import { useRoleEditorData, useRoleEditorViewModel } from './useRoleEditorViewModel'
import { useAssignPositionViewModel } from './useAssignPositionViewModel'
import { useRevokePositionViewModel } from './useRevokePositionViewModel'
import { RoleEditorPage } from '../view/RoleEditorPage'

afterEach(() => vi.restoreAllMocks())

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

describe('role editor group loading', () => {
  it('keeps the draft mounted through failed and successful retries without applying a late starting group', async () => {
    signInAs('u-anh')
    const loaded = await roleRepository.groups('c-guitar')
    const source = loaded[0]!
    const club = await clubRepository.getClub('c-guitar')
    const { wrapper: Base } = createTestWrapper(`/?from=group:${source.id}`)
    const groups = vi.spyOn(roleRepository, 'groups').mockRejectedValue(new Error('Nhóm tạm thời không khả dụng'))
    render(<Base><ClubContext.Provider value={{ clubId: club.id, club }}><RoleEditorPage /></ClubContext.Provider></Base>)
    await screen.findByText(/Chưa tải được nhóm quyền/)
    expect(screen.queryByText('CLB chưa có nhóm quyền.')).not.toBeInTheDocument()
    fireEvent.change(screen.getByRole('textbox', { name: 'Tên role' }), { target: { value: 'Bản nháp đang nhập' } })
    fireEvent.click(screen.getByRole('checkbox', { name: 'Bật tất cả quyền Thành viên' }))
    const selected = screen.getByText(/^Đang bật \d+$/).textContent
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    await waitFor(() => expect(groups).toHaveBeenCalledTimes(2))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Thử lại' })).toBeEnabled())
    expect(screen.getByRole('textbox', { name: 'Tên role' })).toHaveValue('Bản nháp đang nhập')
    let finish: (value: PermissionGroupView[]) => void = () => undefined
    groups.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve }))
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    await waitFor(() => expect(groups).toHaveBeenCalledTimes(3))
    expect(screen.getByRole('button', { name: 'Thử lại' })).toBeDisabled()
    expect(screen.getByRole('textbox', { name: 'Tên role' })).toHaveValue('Bản nháp đang nhập')
    await act(async () => finish(loaded))
    await screen.findByRole('checkbox', { name: `Nhóm quyền ${source.name}` })
    expect(screen.getByRole('textbox', { name: 'Tên role' })).toHaveValue('Bản nháp đang nhập')
    expect(screen.getByText(/^Đang bật \d+$/).textContent).toBe(selected)
    expect(screen.getByRole('combobox', { name: 'Bắt đầu từ' })).toHaveValue('blank')
    expect(groups.mock.calls.every(([clubId]) => clubId === 'c-guitar')).toBe(true)
  })

  it('shows a successful empty group list separately from an error', async () => {
    signInAs('u-anh')
    vi.spyOn(roleRepository, 'groups').mockResolvedValue([])
    render(<RoleEditorPage />, { wrapper: await clubWrapper('c-guitar') })
    await screen.findByText('CLB chưa có nhóm quyền.')
    expect(screen.queryByText(/Chưa tải được nhóm quyền/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Thử lại' })).not.toBeInTheDocument()
  })

  it('does not request groups without visibility permission, including retry', async () => {
    signInAs('u-ha')
    const groups = vi.spyOn(roleRepository, 'groups')
    const { result } = renderHook(() => useRoleEditorData(), { wrapper: await clubWrapper('c-guitar') })
    await waitFor(() => expect(result.current.ready).toBe(true))
    expect(result.current.groupsVisible).toBe(false)
    act(() => result.current.retryGroups())
    expect(groups).not.toHaveBeenCalled()
  })

  it('waits for the initial group query and initializes a group starting point', async () => {
    signInAs('u-anh')
    const loaded = await roleRepository.groups('c-guitar')
    const source = loaded[0]!
    const club = await clubRepository.getClub('c-guitar')
    let finish: (value: PermissionGroupView[]) => void = () => undefined
    const groups = vi.spyOn(roleRepository, 'groups').mockImplementation(() => new Promise((resolve) => { finish = resolve }))
    const { wrapper: Base } = createTestWrapper(`/?from=group:${source.id}`)
    render(<Base><ClubContext.Provider value={{ clubId: club.id, club }}><RoleEditorPage /></ClubContext.Provider></Base>)
    await waitFor(() => expect(groups).toHaveBeenCalledOnce())
    expect(screen.queryByRole('textbox', { name: 'Tên role' })).not.toBeInTheDocument()
    await act(async () => finish(loaded))
    expect(await screen.findByRole('combobox', { name: 'Bắt đầu từ' })).toHaveValue(`group:${source.id}`)
    expect(screen.getByRole('checkbox', { name: `Nhóm quyền ${source.name}` })).toHaveAttribute('aria-checked', 'true')
  })
})

describe('role editor permission groups (FR-ORG-05, BR-ACL-07, 08)', () => {
  const group = (id: string, permissions: string[]): PermissionGroupView => ({ id, name: id, permissions, usableCodes: permissions, allowedActions: [], createdBy: null, createdAt: '', version: 1 })
  async function editorInput() {
    signInAs('u-anh')
    const [list, catalog] = await Promise.all([roleRepository.roles('c-guitar'), roleRepository.catalog()])
    return { clubId: 'c-guitar', list, catalog, groups: [group('one', ['FIN-15']), group('two', ['FIN-04', 'MEM-01'])], role: undefined }
  }

  it('confirms the full removal list, cancels unchanged and recomputes overlapping groups', async () => {
    const input = await editorInput()
    const { result } = renderHook(() => useRoleEditorViewModel(input), { wrapper: createTestWrapper().wrapper })
    act(() => result.current.toggleGroup('two', true))
    expect(result.current.permissionGroups.map((item) => item.state)).toEqual(['ON', 'ON'])
    act(() => result.current.toggleGroup('one', false))
    expect(result.current.pendingDisable?.labels).toEqual(expect.arrayContaining([expect.stringContaining('FIN-04'), expect.stringContaining('FIN-15')]))
    expect(result.current.pendingDisable?.labels).toHaveLength(2)
    expect(result.current.enabledCount).toBe(3)
    act(() => result.current.cancelDisable())
    expect(result.current.enabledCount).toBe(3)
    expect(result.current.pendingDisable).toBeNull()
    act(() => result.current.toggleGroup('one', false))
    act(() => result.current.confirmDisable())
    expect(result.current.permissionGroups.map((item) => item.state)).toEqual(['OFF', 'PARTIAL'])
    expect(result.current.enabledCount).toBe(1)
    act(() => result.current.toggleGroup('two', true))
    expect(result.current.permissionGroups.map((item) => item.state)).toEqual(['ON', 'ON'])
  })

  it('always confirms group removal even without dependents', async () => {
    const input = { ...await editorInput(), groups: [group('members', ['MEM-01'])] }
    const { result } = renderHook(() => useRoleEditorViewModel(input), { wrapper: createTestWrapper().wrapper })
    act(() => result.current.toggleGroup('members', true))
    act(() => result.current.toggleGroup('members', false))
    expect(result.current.pendingDisable?.labels).toEqual([expect.stringContaining('MEM-01')])
    expect(result.current.enabledCount).toBe(1)
  })

  it('recomputes all groups after individual and module permission changes', async () => {
    const input = await editorInput()
    const { result } = renderHook(() => useRoleEditorViewModel(input), { wrapper: createTestWrapper().wrapper })
    act(() => result.current.toggle('FIN-04', true))
    expect(result.current.permissionGroups.map((item) => item.state)).toEqual(['ON', 'PARTIAL'])
    act(() => result.current.toggleModule('MEM', true))
    expect(result.current.permissionGroups.map((item) => item.state)).toEqual(['ON', 'ON'])
    act(() => result.current.toggle('MEM-01', false))
    expect(result.current.permissionGroups.map((item) => item.state)).toEqual(['ON', 'PARTIAL'])
  })

  it('keeps selected permissions when groups change or disappear and saves only permission codes', async () => {
    const input = await editorInput()
    const { result, rerender } = renderHook(({ groups }) => useRoleEditorViewModel({ ...input, groups }), {
      initialProps: { groups: input.groups }, wrapper: createTestWrapper().wrapper,
    })
    act(() => result.current.toggleGroup('two', true))
    rerender({ groups: [group('two', ['MEM-02'])] })
    expect(result.current.enabledCount).toBe(3)
    expect(result.current.permissionGroups[0]?.state).toBe('OFF')
    rerender({ groups: [] })
    expect(result.current.enabledCount).toBe(3)
    act(() => result.current.setName('Nhóm thử nghiệm'))
    const save = vi.spyOn(roleRepository, 'createRole')
    act(() => result.current.save())
    await waitFor(() => expect(save).toHaveBeenCalledOnce())
    expect(save.mock.calls[0]).toEqual(['c-guitar', { name: 'Nhóm thử nghiệm', color: 'blue', level: 9, scopeType: 'CLUB', permissions: ['MEM-01', 'FIN-04', 'FIN-15'], validFrom: null, validUntil: null }])
    await waitFor(() => expect(result.current.pending).toBe(false))
    save.mockRestore()
  })

  it('rejects a mixed grantable group and exposes the reason without selecting a subset', async () => {
    const input = await editorInput()
    input.list = { ...input.list, grantable: ['MEM-01'] }
    const { result } = renderHook(() => useRoleEditorViewModel(input), { wrapper: createTestWrapper().wrapper })
    expect(result.current.permissionGroups[1]?.blocked).toContainEqual({ code: 'FIN-04', reason: 'NOT_GRANTABLE' })
    act(() => result.current.toggleGroup('two', true))
    expect(result.current.enabledCount).toBe(0)
  })

  it('protects an own role and a read-only role while allowing own-role additions', async () => {
    const input = await editorInput()
    const role = input.list.roles.find((item) => item.name === 'Thư ký')!
    const ownRole = { ...role, permissions: ['FIN-15'], heldByMe: true, allowedActions: ['EDIT'] as typeof role.allowedActions }
    const groups = [group('existing', ['FIN-15']), group('new', ['MEM-01'])]
    const { result, rerender } = renderHook(({ currentRole }) => useRoleEditorViewModel({ ...input, groups, role: currentRole }), {
      initialProps: { currentRole: ownRole }, wrapper: createTestWrapper().wrapper,
    })
    expect(result.current.permissionGroups[0]?.blocked).toEqual([{ code: 'FIN-15', reason: 'OWN_ROLE' }])
    act(() => result.current.toggleGroup('existing', false))
    expect(result.current.pendingDisable).toBeNull()
    act(() => result.current.toggleGroup('new', true))
    expect(result.current.enabledCount).toBe(2)
    rerender({ currentRole: { ...ownRole, allowedActions: [] } })
    act(() => result.current.toggleGroup('new', false))
    expect(result.current.pendingDisable).toBeNull()
    expect(result.current.enabledCount).toBe(2)
  })

  it('does not apply an outdated confirmation after the group changes', async () => {
    const input = await editorInput()
    const { result, rerender } = renderHook(({ groups }) => useRoleEditorViewModel({ ...input, groups }), {
      initialProps: { groups: input.groups }, wrapper: createTestWrapper().wrapper,
    })
    act(() => result.current.toggleGroup('two', true))
    act(() => result.current.toggleGroup('one', false))
    rerender({ groups: [group('one', ['MEM-01'])] })
    act(() => result.current.confirmDisable())
    expect(result.current.enabledCount).toBe(3)
    expect(result.current.pendingDisable).toBeNull()
  })

  it('editing and archiving a source group never changes an existing role', async () => {
    signInAs('u-anh')
    const source = await roleRepository.createGroup('c-guitar', { name: 'Gói ban đầu', permissions: ['MEM-01'] })
    const role = await roleRepository.createRole('c-guitar', { name: 'Role độc lập', color: 'blue', level: 5, scopeType: 'CLUB', permissions: source.permissions })
    const edited = await roleRepository.updateGroup('c-guitar', source.id, { name: source.name, permissions: ['MEM-02'], version: source.version })
    expect((await roleRepository.roles('c-guitar')).roles.find((item) => item.id === role.id)?.permissions).toEqual(['MEM-01'])
    await roleRepository.archiveGroup('c-guitar', edited.id, edited.version)
    expect((await roleRepository.roles('c-guitar')).roles.find((item) => item.id === role.id)?.permissions).toEqual(['MEM-01'])
  })
})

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
