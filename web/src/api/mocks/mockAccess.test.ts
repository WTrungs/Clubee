import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { clubRepository } from '@/features/club/model/clubRepository'
import { memberRepository } from '@/features/member/model/memberRepository'
import { signInAs } from '@/testUtils'
import { db, type PositionRole } from './db'
import { dependentsOf, PERMISSIONS, withDependencies } from '@/shared/lib/permissionCatalog'
import { ROLE_TEMPLATES } from '@/shared/lib/roleTemplates'
import { can, canAnywhere, forbidden, holdersOf, MATRIX_ROLES, setTemplatePermission } from './mockAccess'
import { assignableScopes } from './mockScopes'
import { vnDate } from './mockTime'

const guitar = 'c-guitar'

function grantedTo(userId: string) {
  const base = db.positions.find((position) => position.role === 'PRESIDENT' && position.clubId === guitar)
  if (!base) throw new Error('Thiếu chức vụ mẫu')
  return { ...base, id: `p-test-${userId}`, userId, role: 'PRESIDENT' as const, assignedBy: 'u-anh' }
}

function override(role: PositionRole, codes: readonly string[], enabled: boolean, clubId = guitar) {
  setTemplatePermission(clubId, role, codes, enabled)
}

function membershipOf(userId: string) {
  const membership = db.memberships.find((candidate) => candidate.userId === userId && candidate.clubId === guitar)
  if (!membership) throw new Error(`Thiếu tư cách của ${userId}`)
  return membership
}

const MEMBER_CODES = ['MEM-02', 'MEM-03', 'MEM-05', 'MEM-06', 'MEM-07', 'MEM-08', 'MEM-09', 'MEM-10']

describe('default template roles (mục 2.2)', () => {
  it.each(MATRIX_ROLES)('copies the %s template into every club', (role) => {
    const template = ROLE_TEMPLATES.find((candidate) => candidate.key === role)
    for (const clubId of [guitar, 'c-english']) {
      expect(db.roles.find((candidate) => candidate.clubId === clubId && candidate.templateKey === role)?.permissions.toSorted()).toEqual([...(template?.permissions ?? [])].toSorted())
    }
  })
})

describe('scope of a permission (SRS 3.1, BR-ACL-02)', () => {
  it('lets the board act anywhere in its own club only (BR-SEC-01)', () => {
    expect(can('u-anh', guitar, 'TASK-01', { type: 'DEPARTMENT', id: 'd-logistics' })).toBe(true)
    expect(can('u-mai', guitar, 'EVT-07', { type: 'SUBCOMMITTEE', id: 'sc-winter-media' })).toBe(true)
    expect(can('u-anh', 'c-english', 'CLB-01')).toBe(false)
    expect(can('u-anh', guitar, 'TASK-01', { type: 'DEPARTMENT', id: 'd-en-content' })).toBe(false)
    expect(can('u-anh', guitar, 'EVT-04', { type: 'EVENT', id: 'e-speaking' })).toBe(false)
    expect(holdersOf(guitar, 'EVT-04', { type: 'EVENT', id: 'e-speaking' })).toEqual([])
  })

  it('keeps an event lead inside the own event and its subcommittees', () => {
    expect(can('u-bao', guitar, 'EVT-04', { type: 'EVENT', id: 'e-winter' })).toBe(true)
    expect(can('u-bao', guitar, 'EVT-07', { type: 'SUBCOMMITTEE', id: 'sc-winter-media' })).toBe(true)
    expect(can('u-bao', guitar, 'EVT-04', { type: 'EVENT', id: 'e-workshop' })).toBe(false)
    expect(can('u-bao', guitar, 'TASK-01', { type: 'DEPARTMENT', id: 'd-music' })).toBe(false)
    expect(can('u-bao', guitar, 'EVT-04')).toBe(false)
  })

  it('keeps department and subcommittee leads inside their own unit, without reaching the parent', () => {
    expect(can('u-linh', guitar, 'TASK-01', { type: 'DEPARTMENT', id: 'd-media' })).toBe(true)
    expect(can('u-linh', guitar, 'TASK-01', { type: 'DEPARTMENT', id: 'd-logistics' })).toBe(false)
    expect(can('u-linh', guitar, 'TASK-01')).toBe(false)
    expect(can('u-long', guitar, 'EVT-07', { type: 'SUBCOMMITTEE', id: 'sc-winter-logistics' })).toBe(true)
    expect(can('u-long', guitar, 'EVT-07', { type: 'SUBCOMMITTEE', id: 'sc-winter-media' })).toBe(false)
    expect(can('u-long', guitar, 'EVT-07', { type: 'EVENT', id: 'e-winter' })).toBe(false)
  })

  it('finds a permission held at any scope when asked for one', () => {
    expect(canAnywhere('u-linh', guitar, 'FIN-01')).toBe(true)
    expect(canAnywhere('u-bao', guitar, 'FIN-01', ['DEPARTMENT_HEAD', 'DEPARTMENT_VICE_HEAD'])).toBe(false)
    expect(canAnywhere('u-tram', guitar, 'FIN-01')).toBe(false)
  })
})

describe('permissions follow the holder and the position (BR-MEM-04, 05, BR-ORG-03)', () => {
  it('drops permissions when the holder leaves, goes on leave or the position expires', () => {
    membershipOf('u-huy').status = 'LEFT'
    expect(can('u-huy', guitar, 'EVT-01')).toBe(false)
    membershipOf('u-linh').status = 'ON_LEAVE'
    expect(can('u-linh', guitar, 'TASK-01', { type: 'DEPARTMENT', id: 'd-media' })).toBe(false)
    const treasurer = db.positions.find((position) => position.userId === 'u-mai' && position.role === 'TREASURER')
    if (treasurer) Object.assign(treasurer, { endOn: vnDate(-1) })
    expect(can('u-mai', guitar, 'FIN-02')).toBe(false)
  })

  it('drops event permissions once the event is closed', () => {
    expect(canAnywhere('u-bao', guitar, 'FIN-01')).toBe(true)
    const winter = db.events.find((event) => event.id === 'e-winter')
    if (winter) winter.status = 'CLOSED'
    expect(can('u-bao', guitar, 'EVT-04', { type: 'EVENT', id: 'e-winter' })).toBe(false)
    expect(canAnywhere('u-bao', guitar, 'FIN-01')).toBe(false)
    expect(can('u-long', guitar, 'TASK-01', { type: 'SUBCOMMITTEE', id: 'sc-winter-logistics' })).toBe(false)
  })
})

describe('editing a club role (FR-ORG-05)', () => {
  it('changes one club only', () => {
    override('TREASURER', MEMBER_CODES, false)
    override('PRESIDENT', ['FIN-02'], true)
    expect(can('u-mai', guitar, 'MEM-03')).toBe(false)
    expect(can('u-huy', guitar, 'MEM-03')).toBe(true)
    expect(can('u-anh', guitar, 'FIN-02')).toBe(true)
    expect(can('u-tu', 'c-english', 'FIN-02')).toBe(false)
  })

  it('keeps template roles inside the catalog: 107 codes, every template permission assignable at its scope (BR-ACL-05)', () => {
    expect(PERMISSIONS).toHaveLength(107)
    for (const template of ROLE_TEMPLATES) {
      for (const code of template.permissions) {
        expect(PERMISSIONS.find((permission) => permission.code === code)?.scopes, `${template.key} ${code}`).toContain(template.scopeType)
      }
    }
    expect(PERMISSIONS.filter((permission) => ['FIN-04', 'FIN-06', 'FIN-08'].includes(permission.code)).every((permission) => permission.scopes.join() === 'CLUB')).toBe(true)
    expect(can('u-bao', guitar, 'FIN-04', { type: 'EVENT', id: 'e-winter' })).toBe(false)
    expect(canAnywhere('u-linh', guitar, 'FIN-04')).toBe(false)
  })

  it('unions the remaining positions of a person holding several (SRS 3.1)', () => {
    override('DEPARTMENT_HEAD', ['TASK-01'], false)
    const scopes = assignableScopes('u-linh', guitar).map((scope) => scope.id)
    expect(scopes).not.toContain('d-media')
    expect(scopes).toContain('sc-winter-media')
  })

  it('applies at once to what the server allows and refuses', async () => {
    override('TREASURER', MEMBER_CODES, false)
    signInAs('u-mai')
    const club = await clubRepository.getClub(guitar)
    expect(club.allowedActions).not.toContain('MANAGE_MEMBERS')
    expect(club.allowedActions).toContain('EDIT_CLUB')
    const refused = await memberRepository.joinRequests(guitar, {}).catch((error: ApiError) => error)
    expect(refused).toMatchObject({ status: 403, message: 'Chỉ Chủ nhiệm hoặc Phó chủ nhiệm được xem yêu cầu gia nhập.' })
  })
})

describe('custom roles (FR-ORG-08)', () => {
  it('follows the permissions and scope of the role a position points to', () => {
    expect(can('u-vy', guitar, 'NOT-01')).toBe(false)
    db.positions.push({ ...grantedTo('u-vy'), roleId: 'role-c-guitar-secretary' })
    expect(can('u-vy', guitar, 'NOT-01')).toBe(true)
    expect(can('u-vy', guitar, 'DOC-01', { type: 'DEPARTMENT', id: 'd-media' })).toBe(true)
    expect(can('u-vy', guitar, 'MEM-03')).toBe(false)
    const secretary = db.roles.find((role) => role.id === 'role-c-guitar-secretary')
    if (secretary) secretary.archivedAt = '2026-12-01T08:00:00+07:00'
    expect(can('u-vy', guitar, 'NOT-01')).toBe(false)
  })

  it('keeps every template and seeded group closed under dependencies', () => {
    for (const template of ROLE_TEMPLATES) expect(withDependencies(template.permissions)).toEqual(withDependencies(template.permissions).filter((code) => template.permissions.includes(code)))
    for (const group of db.permissionGroups) expect(withDependencies(group.permissions).every((code) => group.permissions.includes(code))).toBe(true)
    expect(dependentsOf('ORG-04').toSorted()).toEqual(['ORG-05', 'ORG-06', 'ORG-07', 'ORG-08', 'ORG-09', 'ORG-10'])
  })
})

describe('who holds a permission', () => {
  it('lists the people to notify', () => {
    expect(holdersOf(guitar, 'FIN-04').toSorted()).toEqual(['u-anh', 'u-huy', 'u-mai'])
    expect(holdersOf(guitar, 'FIN-02')).toEqual(['u-mai'])
    expect(holdersOf(guitar, 'FIN-04', { type: 'EVENT', id: 'e-winter' })).not.toContain('u-bao')
    override('TREASURER', ['FIN-04'], false)
    expect(holdersOf(guitar, 'FIN-04').toSorted()).toEqual(['u-anh', 'u-huy'])
  })

  it('names the roles allowed in the refusal message, among those reaching the scope (IF-01)', async () => {
    const detail = async (response: Response) => ((await response.json()) as { detail: string }).detail
    const winter = { type: 'EVENT', id: 'e-winter' } as const
    expect(await detail(forbidden(guitar, 'MEM-03', 'duyệt thành viên'))).toBe('Chỉ ban chủ nhiệm được duyệt thành viên.')
    expect(await detail(forbidden(guitar, 'FIN-02', 'ghi khoản thu'))).toBe('Chỉ Thủ quỹ được ghi khoản thu.')
    expect(await detail(forbidden(guitar, 'EVT-09', 'đóng sự kiện', winter))).toBe('Chỉ ban chủ nhiệm hoặc Trưởng BTC được đóng sự kiện.')
    expect(await detail(forbidden(guitar, 'EVT-06', 'lập tiểu ban', winter))).toBe('Chỉ ban chủ nhiệm hoặc Trưởng BTC được lập tiểu ban.')
    expect(await detail(forbidden(guitar, 'EVT-07', 'mời nhân sự', { type: 'SUBCOMMITTEE', id: 'sc-winter-media' }))).toBe(
      'Chỉ ban chủ nhiệm, Trưởng BTC hoặc Trưởng tiểu ban được mời nhân sự.',
    )
    override('EVENT_LEAD', ['EVT-04'], false)
    expect(await detail(forbidden(guitar, 'EVT-04', 'mở đăng ký', winter))).toBe('Chỉ ban chủ nhiệm được mở đăng ký.')
    override('TREASURER', ['FIN-02'], false)
    expect(await detail(forbidden(guitar, 'FIN-02', 'ghi khoản thu'))).toBe('Hiện không role nào ở CLB được ghi khoản thu.')
  })
})
