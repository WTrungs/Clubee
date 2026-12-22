import { describe, expect, it } from 'vitest'
import { permissionLinks } from '@/features/member/viewModel/useClubMembershipSettingsViewModel'
import type { ClubMembershipSummary, MemberStatus } from '../model/accountTypes'
import { resolveRedirect } from './redirect'
import { pickSettingsClub, settingsTabsFor } from './useSettingsViewModel'

const membership = (clubId: string, memberStatus: MemberStatus): ClubMembershipSummary => ({
  clubId,
  clubName: `CLB ${clubId}`,
  shortName: clubId,
  logoUrl: null,
  coverUrl: null,
  field: 'Âm nhạc',
  memberStatus,
  departmentName: null,
  positionTitles: [],
  memberCount: 10,
  clubStatus: 'ACTIVE',
})

describe('settings tabs (FR-MEM-07, FR-ACC-07)', () => {
  it('puts the club tab first only when the user belongs to a club', () => {
    expect(settingsTabsFor(true)).toEqual(['club', 'appearance', 'notifications'])
    expect(settingsTabsFor(false)).toEqual(['appearance', 'notifications'])
  })
})

describe('pickSettingsClub (FR-ACC-06)', () => {
  const memberships = [membership('c-guitar', 'ACTIVE'), membership('c-english', 'ON_LEAVE'), membership('c-chess', 'PENDING')]

  it('uses the club chosen on the page while the user can still enter it', () => {
    expect(pickSettingsClub(memberships, 'c-english', 'c-guitar')?.clubId).toBe('c-english')
  })

  it('falls back to the last opened club, then the first enterable club', () => {
    expect(pickSettingsClub(memberships, 'c-chess', 'c-english')?.clubId).toBe('c-english')
    expect(pickSettingsClub(memberships, '', null)?.clubId).toBe('c-guitar')
  })

  it('has no club when the user has none they can enter', () => {
    expect(pickSettingsClub([membership('c-chess', 'PENDING')], '', null)).toBeNull()
    expect(pickSettingsClub([], 'c-guitar', 'c-guitar')).toBeNull()
  })

  it('lets admin accounts come back to the settings page after signing in', () => {
    expect(resolveRedirect({ from: '/settings?tab=appearance' }, 'ADMIN')).toBe('/settings?tab=appearance')
  })
})

describe('lối vào phân quyền ở tab Câu lạc bộ theo quyền máy chủ trả (FR-ORG-11)', () => {
  it('ai cũng có link xem quyền của mình', () => {
    expect(permissionLinks('c-guitar', []).myPermissionsPath).toBe('/clubs/c-guitar/roles?tab=mine')
    expect(permissionLinks('c/x', undefined).myPermissionsPath).toBe('/clubs/c%2Fx/roles?tab=mine')
  })

  it('chỉ có link quản lý phân quyền khi máy chủ trả VIEW_PERMISSIONS', () => {
    expect(permissionLinks('c-guitar', ['VIEW_PERMISSIONS', 'EDIT']).managePermissionsPath).toBe('/clubs/c-guitar/roles')
    expect(permissionLinks('c-guitar', ['MANAGE_ROLES', 'EDIT']).managePermissionsPath).toBeNull()
    expect(permissionLinks('c-guitar', undefined).managePermissionsPath).toBeNull()
  })
})
