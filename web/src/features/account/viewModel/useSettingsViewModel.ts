import { useQueryUpdater } from '@/shared/hooks/useQueryState'
import { readEnum, readText, writeText } from '@/shared/lib/queryParams'
import type { ClubMembershipSummary } from '../model/accountTypes'
import { readLastClubId, rememberLastClubId } from './lastClub'
import { canEnterClub } from './memberStatus'
import { pickCurrentClub } from './useClubSwitcherViewModel'
import { useCurrentUser } from './useSession'

export type SettingsTab = 'club' | 'appearance' | 'notifications'

export const settingsTabLabels: Record<SettingsTab, string> = {
  club: 'Câu lạc bộ',
  appearance: 'Giao diện',
  notifications: 'Thông báo',
}

export function settingsTabsFor(hasClub: boolean): SettingsTab[] {
  return hasClub ? ['club', 'appearance', 'notifications'] : ['appearance', 'notifications']
}

export function pickSettingsClub(memberships: ClubMembershipSummary[], requestedClubId: string, lastClubId: string | null) {
  const requested = memberships.find((membership) => membership.clubId === requestedClubId && canEnterClub(membership.memberStatus))
  return requested ?? pickCurrentClub(memberships, undefined, lastClubId)
}

export function useSettingsViewModel() {
  const user = useCurrentUser()
  const [searchParams, update] = useQueryUpdater()
  const current = pickSettingsClub(user.memberships, readText(searchParams, 'club'), readLastClubId())
  const tabs = settingsTabsFor(current !== null)
  const firstTab = tabs[0] ?? 'appearance'
  const tab = readEnum(searchParams, 'tab', tabs, firstTab)

  return {
    tabs,
    tab,
    setTab: (value: string) => {
      const picked = tabs.find((item) => item === value)
      if (picked) update((next) => writeText(next, 'tab', picked, firstTab))
    },
    club: current ? { id: current.clubId, name: current.clubName } : null,
    clubOptions: user.memberships.filter((membership) => canEnterClub(membership.memberStatus)).map((membership) => ({ id: membership.clubId, name: membership.clubName })),
    setClub: (clubId: string) => {
      rememberLastClubId(clubId)
      update((next) => writeText(next, 'club', clubId))
    },
  }
}

export type SettingsViewModel = ReturnType<typeof useSettingsViewModel>
