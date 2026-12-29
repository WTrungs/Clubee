import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { can } from '@/api/mocks/mockAccess'
import { grantPosition } from '@/api/mocks/mockPermissions'
import { roleAdminsRemain } from '@/api/mocks/mockRoles'
import { signInAs } from '@/testUtils'
import { orgRepository } from '../model/orgRepository'
import { roleRepository } from '../model/roleRepository'
import { disableCodes, enableCodes, groupTogglePlan, lockReasonOf, moduleState, startingPermissions, type EditorContext } from './roleEditorRules'
import { levelOptions, startingOptions } from './useRoleEditorViewModel'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const roleId = (key: string) => `role-c-guitar-${key}`
const context = (overrides: Partial<EditorContext> = {}): EditorContext => ({
  scopeType: 'CLUB',
  grantable: new Set(['FIN-01', 'FIN-03', 'FIN-04', 'FIN-15', 'MEM-01', 'MEM-02']),
  original: new Set(),
  ownRole: false,
  readOnly: false,
  ...overrides,
})

describe('role editor rules (BR-ACL-02, 05, 07, 08)', () => {
  it('enables a whole group with dependencies and derives overlapping group states', () => {
    const enabled = new Set(groupTogglePlan(['FIN-04', 'MEM-01'], true, new Set(), context()).next)
    expect([...enabled]).toEqual(['MEM-01', 'FIN-04', 'FIN-15'])
    expect(moduleState(['FIN-04', 'MEM-01'], enabled)).toBe('ON')
    expect(moduleState(['FIN-15', 'FIN-03'], enabled)).toBe('PARTIAL')
    expect(moduleState(['MEM-02'], enabled)).toBe('OFF')
    expect(moduleState([], enabled)).toBe('OFF')
  })

  it('removes shared permissions and all enabled dependents as one group operation', () => {
    const enabled = new Set(['MEM-01', 'FIN-15', 'FIN-03', 'FIN-04'])
    const plan = groupTogglePlan(['FIN-15'], false, enabled, context())
    expect(plan.removed).toEqual(['FIN-03', 'FIN-04', 'FIN-15'])
    expect(plan.next).toEqual(['MEM-01'])
    expect(moduleState(['FIN-04', 'MEM-01'], new Set(plan.next))).toBe('PARTIAL')
  })

  it('blocks the entire enable when a target or its dependency exceeds grantable permissions', () => {
    for (const grantable of [new Set(['MEM-01', 'FIN-15']), new Set(['MEM-01', 'FIN-04'])]) {
      const plan = groupTogglePlan(['MEM-01', 'FIN-04'], true, new Set(), context({ grantable }))
      expect(plan.next).toEqual([])
      expect(plan.blocked).toHaveLength(1)
      expect(plan.blocked[0]?.reason).toBe('NOT_GRANTABLE')
    }
  })

  it('blocks scope, read-only and unknown permission changes without applying a subset', () => {
    const scopePlan = groupTogglePlan(['MEM-01', 'FIN-04'], true, new Set(), context({ scopeType: 'DEPARTMENT' }))
    expect(scopePlan.next).toEqual([])
    expect(scopePlan.blocked).toContainEqual({ code: 'FIN-04', reason: 'SCOPE' })
    expect(groupTogglePlan(['MEM-01'], true, new Set(), context({ readOnly: true })))
      .toMatchObject({ next: [], blocked: [{ code: 'MEM-01', reason: 'READ_ONLY' }] })
    expect(groupTogglePlan(['MEM-01', 'UNKNOWN'], true, new Set(), context()).next).toEqual([])
  })

  it('checks every removal including locked dependents and original own-role permissions', () => {
    const enabled = new Set(['MEM-01', 'FIN-15', 'FIN-04'])
    for (const overrides of [
      { grantable: new Set(['MEM-01', 'FIN-15']) },
      { ownRole: true, original: new Set(['FIN-04']) },
      { readOnly: true },
    ]) {
      const plan = groupTogglePlan(['MEM-01', 'FIN-15'], false, enabled, context(overrides))
      expect(new Set(plan.next)).toEqual(enabled)
      expect(plan.blocked.length).toBeGreaterThan(0)
    }
    expect(groupTogglePlan(['MEM-02'], true, enabled, context({ ownRole: true, original: enabled })).next).toContain('MEM-02')
  })

  it('shows a module as on, partial or off', () => {
    expect(moduleState(['A', 'B'], new Set(['A', 'B']))).toBe('ON')
    expect(moduleState(['A', 'B'], new Set(['A']))).toBe('PARTIAL')
    expect(moduleState(['A', 'B'], new Set())).toBe('OFF')
  })

  it('turns on what a permission needs and turns off what depends on it', () => {
    expect(enableCodes(['FIN-04'], new Set(), context())).toEqual(['FIN-04', 'FIN-15'])
    const plan = disableCodes(['FIN-15'], new Set(['FIN-03', 'FIN-04', 'FIN-15']), context())
    expect(plan.next).toEqual([])
    expect(plan.cascaded).toEqual(['FIN-03', 'FIN-04'])
  })

  it('locks rows with the reason the user cannot change them', () => {
    expect(lockReasonOf('FIN-04', new Set(), context({ scopeType: 'DEPARTMENT' }))).toBe('SCOPE')
    expect(lockReasonOf('FIN-02', new Set(), context())).toBe('NOT_GRANTABLE')
    expect(lockReasonOf('MEM-01', new Set(['MEM-01']), context({ ownRole: true, original: new Set(['MEM-01']) }))).toBe('OWN_ROLE')
    expect(lockReasonOf('MEM-02', new Set(), context({ ownRole: true, original: new Set(['MEM-01']) }))).toBeNull()
    expect(lockReasonOf('FIN-15', new Set(['FIN-15', 'FIN-04']), context({ ownRole: true, original: new Set(['FIN-04']) }))).toBe('DEPENDENT_LOCKED')
    expect(lockReasonOf('MEM-02', new Set(), context({ readOnly: true }))).toBe('READ_ONLY')
  })

  it('keeps only usable permissions from a starting point', () => {
    expect(startingPermissions(['FIN-04', 'FIN-02', 'MEM-01'], 'DEPARTMENT', context().grantable)).toEqual(['MEM-01'])
    expect(startingPermissions(['FIN-04'], 'CLUB', context().grantable)).toEqual(['FIN-04', 'FIN-15'])
  })

  it('offers levels strictly below the authority and blank, template and group starting points', () => {
    expect(levelOptions(2)).toEqual([3, 4, 5, 6, 7, 8, 9])
    expect(levelOptions(null)).toEqual([])
    const options = startingOptions([{ id: 'g', name: 'Nhóm', permissions: ['MEM-01'], createdBy: null, createdAt: '', allowedActions: [], usableCodes: [], version: 1 }])
    expect(options[0]?.value).toBe('blank')
    expect(options.at(-1)?.value).toBe('group:g')
  })
})

describe('roles API (FR-ORG-05, 08–11; BR-ACL-04, 07, 09)', () => {
  it('lets the president create a level 4 role from a group, assign it and give the holder its permissions', async () => {
    signInAs('u-anh')
    const group = (await roleRepository.groups('c-guitar')).find((candidate) => candidate.name === 'Quản lý thành viên')
    if (!group) throw new Error('Thiếu nhóm quyền mẫu')
    const created = await roleRepository.createRole('c-guitar', { name: 'Cố vấn', color: 'teal', level: 4, scopeType: 'CLUB', permissions: group.usableCodes })
    expect(created.level).toBe(4)
    expect(created.permissions).toEqual(expect.arrayContaining(['MEM-02', 'MEM-06']))
    expect(db.auditLogs.some((entry) => entry.action === 'CREATE_ROLE' && entry.objectId === created.id)).toBe(true)

    expect(can('u-long', 'c-guitar', 'MEM-06')).toBe(false)
    const term = db.terms.find((candidate) => candidate.clubId === 'c-guitar' && candidate.status === 'RUNNING')
    await orgRepository.assign('c-guitar', { userId: 'u-long', role: 'CUSTOM', roleId: created.id, scopeId: 'c-guitar', startOn: term?.startOn ?? '', endOn: term?.endOn ?? '' })
    expect(can('u-long', 'c-guitar', 'MEM-06')).toBe(true)
  })

  it('blocks roles at or above the caller level and permissions the caller does not have', async () => {
    signInAs('u-huy')
    const treasurer = (await roleRepository.roles('c-guitar')).roles.find((role) => role.id === roleId('treasurer'))
    expect(treasurer?.allowedActions).toEqual([])
    const edit = await fail(roleRepository.updateRole('c-guitar', roleId('treasurer'), { name: 'Thủ quỹ', color: 'green', level: 2, permissions: [], version: treasurer?.version ?? 1 }))
    expect(edit?.code).toBe('LEVEL_TOO_HIGH')
    expect((await fail(roleRepository.createRole('c-guitar', { name: 'Cao', color: 'blue', level: 2, scopeType: 'CLUB', permissions: [] })))?.code).toBe('LEVEL_TOO_HIGH')
    const notMine = await fail(roleRepository.createRole('c-guitar', { name: 'Ghi thu', color: 'blue', level: 5, scopeType: 'CLUB', permissions: ['FIN-02'] }))
    expect(notMine?.status).toBe(400)
  })

  it('refuses permissions outside the role scope type (BR-ACL-05)', async () => {
    signInAs('u-anh')
    const error = await fail(roleRepository.createRole('c-guitar', { name: 'Duyệt ban', color: 'blue', level: 5, scopeType: 'DEPARTMENT', permissions: ['FIN-04', 'FIN-15'] }))
    expect(error?.status).toBe(400)
  })

  it('only adds permissions to a role the editor holds (BR-ACL-07)', async () => {
    grantPosition({ userId: 'u-anh', clubId: 'c-guitar', role: 'CUSTOM', roleId: roleId('secretary'), scopeId: 'c-guitar', assignedBy: 'u-anh' })
    signInAs('u-anh')
    const secretary = (await roleRepository.roles('c-guitar')).roles.find((role) => role.id === roleId('secretary'))
    if (!secretary) throw new Error('Thiếu role Thư ký')
    expect(secretary.heldByMe).toBe(true)
    const removing = await fail(roleRepository.updateRole('c-guitar', secretary.id, { ...secretary, permissions: secretary.permissions.slice(1) }))
    expect(removing?.code).toBe('OWN_ROLE')
    const added = await roleRepository.updateRole('c-guitar', secretary.id, { ...secretary, permissions: [...secretary.permissions, 'MEM-02'] })
    expect(added.permissions).toContain('MEM-02')
    expect((await fail(roleRepository.archiveRole('c-guitar', secretary.id, added.version)))?.code).toBe('OWN_ROLE')
  })

  it('archives only roles nobody holds, and restores missing templates', async () => {
    signInAs('u-anh')
    const list = await roleRepository.roles('c-guitar')
    const head = list.roles.find((role) => role.id === roleId('department-head'))
    expect(head?.holderCount).toBeGreaterThan(0)
    expect(head?.allowedActions).not.toContain('DELETE')
    expect((await fail(roleRepository.archiveRole('c-guitar', roleId('department-head'), head?.version ?? 1)))?.code).toBe('ROLE_IN_USE')

    const secretary = list.roles.find((role) => role.id === roleId('secretary'))
    await roleRepository.archiveRole('c-guitar', roleId('secretary'), secretary?.version ?? 1)
    expect((await roleRepository.roles('c-guitar')).roles.some((role) => role.id === roleId('secretary'))).toBe(false)

    const template = db.roles.find((role) => role.id === roleId('subcommittee-lead'))
    if (template) template.archivedAt = '2026-12-01T00:00:00.000Z'
    const before = await roleRepository.roles('c-guitar')
    expect(before.missingTemplates).toContain('Trưởng tiểu ban')
    const restored = await roleRepository.restoreTemplates('c-guitar')
    expect(restored.roles.some((role) => role.templateKey === 'SUBCOMMITTEE_LEAD' && role.id === `${roleId('subcommittee-lead')}-2`)).toBe(true)
    expect(restored.missingTemplates).toEqual([])
  })

  it('rejects a stale version with 409', async () => {
    signInAs('u-anh')
    const secretary = (await roleRepository.roles('c-guitar')).roles.find((role) => role.id === roleId('secretary'))
    if (!secretary) throw new Error('Thiếu role Thư ký')
    await roleRepository.updateRole('c-guitar', secretary.id, { ...secretary, name: 'Thư ký CLB' })
    expect((await fail(roleRepository.updateRole('c-guitar', secretary.id, { ...secretary, name: 'Thư ký 2' })))?.status).toBe(409)
  })

  it('keeps someone holding both role admin permissions (BR-ORG-02)', () => {
    const president = db.roles.find((role) => role.id === roleId('president'))
    const vice = db.roles.find((role) => role.id === roleId('vice-president'))
    if (!president || !vice) throw new Error('Thiếu role mẫu')
    vice.permissions = vice.permissions.filter((code) => code !== 'ORG-06')
    expect(roleAdminsRemain('c-guitar', president.id, president.permissions.filter((code) => code !== 'ORG-11'))).toBe(false)
    expect(roleAdminsRemain('c-guitar', president.id, president.permissions)).toBe(true)
  })

  it('shows ordinary members only their own roles and permissions', async () => {
    signInAs('u-long')
    const list = await roleRepository.roles('c-guitar')
    expect(list.seesAll).toBe(false)
    expect(list.roles.every((role) => role.heldByMe)).toBe(true)
    expect((await roleRepository.effectivePermissions('c-guitar')).member.id).toBe('u-long')
    expect((await fail(roleRepository.effectivePermissions('c-guitar', 'u-anh')))?.status).toBe(403)
    expect((await fail(roleRepository.groups('c-guitar')))?.status).toBe(403)

    signInAs('u-anh')
    const president = await roleRepository.effectivePermissions('c-guitar', 'u-huy')
    expect(president.roles.map((role) => role.name)).toContain('Phó chủ nhiệm')
    expect(president.permissions.find((permission) => permission.code === 'ORG-06')?.roleIds).toEqual([roleId('vice-president')])
  })

  it('lets a group hold only permissions its author has (BR-ACL-02)', async () => {
    signInAs('u-huy')
    expect((await fail(roleRepository.createGroup('c-guitar', { name: 'Thu quỹ', permissions: ['FIN-02'] })))?.status).toBe(400)
    const group = await roleRepository.createGroup('c-guitar', { name: 'Điểm danh', permissions: ['ATT-02', 'ATT-01'] })
    expect(group.permissions).toEqual(['ATT-01', 'ATT-02'])
    await roleRepository.archiveGroup('c-guitar', group.id, group.version)
    expect((await roleRepository.groups('c-guitar')).some((candidate) => candidate.id === group.id)).toBe(false)
  })
})
