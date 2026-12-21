import { useQuery } from '@tanstack/react-query'
import { clubRepository } from '@/features/club/model/clubRepository'
import { clubQueryKeys } from '@/features/club/viewModel/useClubDetail'
import { useMyMembershipViewModel } from './useMyMembershipViewModel'

export function permissionLinks(clubId: string, allowedActions: readonly string[] | undefined) {
  const base = `/clubs/${encodeURIComponent(clubId)}/roles`
  return {
    myPermissionsPath: `${base}?tab=mine`,
    managePermissionsPath: allowedActions?.includes('VIEW_PERMISSIONS') ? base : null,
  }
}

export function useClubMembershipSettingsViewModel(club: { id: string; name: string }) {
  const membership = useMyMembershipViewModel(club.id, club.name)
  const detail = useQuery({ queryKey: clubQueryKeys.detail(club.id), queryFn: () => clubRepository.getClub(club.id) })

  return {
    ...membership,
    ...permissionLinks(club.id, detail.data?.allowedActions),
  }
}

export type ClubMembershipSettingsViewModel = ReturnType<typeof useClubMembershipSettingsViewModel>
