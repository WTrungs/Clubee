import { act, renderHook, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { db } from '@/api/mocks/db'
import { grantPosition, isPositionEffective } from '@/api/mocks/mockPermissions'
import { vnDate } from '@/api/mocks/mockTime'
import { createTestWrapper, signInAs } from '@/testUtils'
import { roleRepository } from '../model/roleRepository'
import { useRoleEditorViewModel } from './useRoleEditorViewModel'

afterEach(() => vi.restoreAllMocks())

async function fixture(permissions = ['MEM-01']) {
  signInAs('u-anh')
  const role = await roleRepository.createRole('c-guitar', { name: 'Role thời hạn', color: 'blue', level: 3, scopeType: 'CLUB', permissions })
  const [list, catalog] = await Promise.all([roleRepository.roles('c-guitar'), roleRepository.catalog()])
  return { clubId: 'c-guitar', role, list, catalog, groups: [] }
}

describe('role period and scope', () => {
  it('confirms a window change, cancels without writing and sends inclusive dates after confirmation', async () => {
    const input = await fixture()
    const update = vi.spyOn(roleRepository, 'updateRole')
    const { result } = renderHook(() => useRoleEditorViewModel(input), { wrapper: createTestWrapper().wrapper })
    act(() => { result.current.setValidFrom(vnDate(0)); result.current.setValidUntil(vnDate(1)) })
    act(() => result.current.save())
    expect(result.current.confirmPeriod).toBe(true)
    expect(update).not.toHaveBeenCalled()
    act(() => result.current.cancelPeriod())
    expect(result.current.validUntil).toBe(vnDate(1))
    expect(update).not.toHaveBeenCalled()
    act(() => result.current.save())
    act(() => result.current.confirmPeriodSave())
    await waitFor(() => expect(update).toHaveBeenCalledWith('c-guitar', input.role.id, expect.objectContaining({ validFrom: vnDate(0), validUntil: vnDate(1), scopeType: 'CLUB', version: input.role.version })))
    await waitFor(() => expect(result.current.pending).toBe(false))
    expect(db.roles.find((role) => role.id === input.role.id)?.validUntil).toBe(vnDate(1))
  })

  it('blocks reversed dates and explains incompatible permissions without silently removing them', async () => {
    const input = await fixture(['ORG-04'])
    const { result } = renderHook(() => useRoleEditorViewModel(input), { wrapper: createTestWrapper().wrapper })
    act(() => { result.current.setValidFrom(vnDate(2)); result.current.setValidUntil(vnDate(1)) })
    expect(result.current.periodError).toBeTruthy()
    expect(result.current.canSave).toBe(false)
    act(() => { result.current.setValidFrom(''); result.current.setValidUntil(''); result.current.setScopeType('EVENT') })
    expect(result.current.enabledCount).toBe(1)
    expect(result.current.permissionsError).toContain('không phù hợp')
    expect(result.current.canSave).toBe(false)
  })

  it('keeps the draft and shows a conflict when another write changes the version', async () => {
    const input = await fixture()
    const { result } = renderHook(() => useRoleEditorViewModel(input), { wrapper: createTestWrapper().wrapper })
    db.roles.find((role) => role.id === input.role.id)!.version++
    act(() => result.current.setValidUntil(vnDate(1)))
    act(() => result.current.save())
    act(() => result.current.confirmPeriodSave())
    await waitFor(() => expect(result.current.conflict).toBe(true))
    expect(result.current.validUntil).toBe(vnDate(1))
    expect(db.roles.find((role) => role.id === input.role.id)?.validUntil).toBeNull()
  })

  it('restores permissions only while the assignment remains alive and locks the holders own window', async () => {
    const input = await fixture()
    const position = grantPosition({ clubId: 'c-guitar', userId: 'u-anh', role: 'CUSTOM', roleId: input.role.id, scopeId: 'c-guitar', assignedBy: 'u-anh' })
    const role = db.roles.find((row) => row.id === input.role.id)!
    const before = structuredClone(position)
    role.validUntil = vnDate(-1)
    expect(isPositionEffective(position)).toBe(false)
    const own = (await roleRepository.roles('c-guitar')).roles.find((row) => row.id === role.id)!
    expect(own.periodEditable).toBe(false)
    expect(own.scopeEditable).toBe(false)
    await expect(roleRepository.updateRole('c-guitar', role.id, { ...input.role, validUntil: null })).rejects.toMatchObject({ code: 'OWN_ROLE' })
    const { result } = renderHook(() => useRoleEditorViewModel({ ...input, role: own }), { wrapper: createTestWrapper().wrapper })
    expect(result.current.periodLocked).toBe(true)
    role.validUntil = vnDate(0)
    expect(isPositionEffective(position)).toBe(true)
    expect(position).toEqual(before)
    position.endOn = vnDate(-1)
    position.revokedAt = new Date().toISOString()
    role.validUntil = null
    expect(isPositionEffective(position)).toBe(false)
  })

  it('rolls back dates and version without audit or notices when a later governance gap would result', async () => {
    const input = await fixture(['ORG-04', 'ORG-06', 'ORG-11'])
    grantPosition({ clubId: 'c-guitar', userId: 'u-ha', role: 'CUSTOM', roleId: input.role.id, scopeId: 'c-guitar', assignedBy: 'u-anh' })
    const president = db.roles.find((role) => role.clubId === 'c-guitar' && role.templateKey === 'PRESIDENT')!
    for (const role of db.roles.filter((candidate) => candidate.clubId === 'c-guitar' && candidate.templateKey !== null)) role.permissions = role.permissions.filter((code) => code !== 'ORG-11')
    db.roles.push({ ...president, id: 'role-assigner', templateKey: null, name: 'Người gán chức vụ', permissions: ['ORG-04', 'ORG-11'] })
    grantPosition({ clubId: 'c-guitar', userId: 'u-anh', role: 'CUSTOM', roleId: 'role-assigner', scopeId: 'c-guitar', assignedBy: 'u-anh' })
    const before = structuredClone(db.roles.find((role) => role.id === input.role.id)!)
    const audits = db.auditLogs.length
    const notices = db.notifications.length
    await expect(roleRepository.updateRole('c-guitar', input.role.id, { ...input.role, validUntil: vnDate(1) })).rejects.toMatchObject({ code: 'LAST_ROLE_ADMIN' })
    expect(db.roles.find((role) => role.id === input.role.id)).toEqual(before)
    expect(db.auditLogs).toHaveLength(audits)
    expect(db.notifications).toHaveLength(notices)
  })
})
