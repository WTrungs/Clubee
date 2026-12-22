import { useState } from 'react'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { useNavActionCount } from '@/features/account/viewModel/useNavCounts'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'

export type MembersTab = 'members' | 'requests' | 'leave' | 'backlog'

const MANAGER_TABS: MembersTab[] = ['requests', 'leave', 'backlog']

/** Tab và người cũ đang xem tồn đọng nằm trên URL để tải lại hoặc chia sẻ liên kết vẫn đúng chỗ. */
export function useMembersPageViewModel() {
  const { clubId, club } = useCurrentClub()
  const [searchParams, setSearchParams] = useQueryParams()
  const canManage = club.allowedActions.includes('MANAGE_MEMBERS')
  const tabParam = searchParams.get('tab')
  const tab: MembersTab = canManage ? (MANAGER_TABS.find((candidate) => candidate === tabParam) ?? 'members') : 'members'
  const actionCount = useNavActionCount(clubId, canManage)
  const [invitationsOpen, setInvitationsOpen] = useState(false)

  const update = (change: (next: URLSearchParams) => void, replace = false) => {
    const next = new URLSearchParams(searchParams)
    change(next)
    setSearchParams(next, { replace })
  }

  return {
    clubName: club.name,
    canManage,
    /** FR-MEM-01: lời mời do người quản lý thành viên tạo. */
    invitationsOpen,
    openInvitations: () => setInvitationsOpen(true),
    closeInvitations: () => setInvitationsOpen(false),
    tab,
    setTab: (value: string) =>
      update((next) => {
        if (MANAGER_TABS.includes(value as MembersTab)) next.set('tab', value)
        else next.delete('tab')
        next.delete('former')
      }, true),
    tabCounts: { requests: actionCount('joinRequests'), leave: actionCount('leaveRequests'), backlog: actionCount('backlog') },
    formerMemberId: tab === 'backlog' ? searchParams.get('former') : null,
    clearFormer: () => update((next) => next.delete('former'), true),
  }
}
