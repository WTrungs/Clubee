import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { toast } from 'sonner'
import { getErrorMessage, isConflict } from '@/api/apiError'
import { sessionQueryKey } from '@/api/queryClient'
import { clubQueryKeys } from '@/features/club/viewModel/useClubDetail'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { memberRepository } from '@/features/member/model/memberRepository'
import { memberQueryKeys } from '@/features/member/viewModel/memberQueryKeys'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { roleRepository } from '../model/roleRepository'
import type { PermissionGroupView, RoleView } from '../model/roleTypes'
import { orgQueryKeys } from './orgQueryKeys'
import { groupByModule, matchesPermission } from './roleEditorRules'
import { roleQueryKeys } from './roleQueryKeys'

export type RolesTab = 'roles' | 'groups' | 'catalog' | 'members' | 'mine'

const MANAGER_TABS: RolesTab[] = ['roles', 'groups', 'catalog', 'members', 'mine']
const MEMBER_TABS: RolesTab[] = ['mine', 'roles', 'catalog']

export const rolesTabLabel: Record<RolesTab, string> = {
  roles: 'Role',
  groups: 'Nhóm quyền',
  catalog: 'Danh mục quyền',
  members: 'Quyền của thành viên',
  mine: 'Quyền của tôi',
}

export function useRolesViewModel() {
  const { clubId, club } = useCurrentClub()
  const queryClient = useQueryClient()
  const [searchParams, setSearchParams] = useQueryParams()
  const list = useQuery({ queryKey: roleQueryKeys.list(clubId), queryFn: () => roleRepository.roles(clubId) })
  const catalog = useQuery({ queryKey: roleQueryKeys.catalog, queryFn: () => roleRepository.catalog(), staleTime: Infinity })
  const seesAll = list.data?.seesAll ?? false
  const tabs = seesAll ? MANAGER_TABS : MEMBER_TABS
  const requested = searchParams.get('tab') as RolesTab | null
  const tab: RolesTab = requested && tabs.includes(requested) ? requested : seesAll ? 'roles' : 'mine'
  const groups = useQuery({ queryKey: roleQueryKeys.groups(clubId), queryFn: () => roleRepository.groups(clubId), enabled: seesAll })

  const setParam = (key: string, value: string | null) =>
    setSearchParams(
      (current) => {
        const next = new URLSearchParams(current)
        if (value === null) next.delete(key)
        else next.set(key, value)
        return next
      },
      { replace: true },
    )

  const [catalogQuery, setCatalogQuery] = useState('')
  const catalogModules = useMemo(() => {
    const permissions = (catalog.data?.permissions ?? []).filter((permission) => matchesPermission(permission, catalogQuery))
    const grouped = groupByModule(permissions)
    return (catalog.data?.modules ?? []).filter((module) => grouped.has(module.key)).map((module) => ({ ...module, permissions: grouped.get(module.key) ?? [] }))
  }, [catalog.data, catalogQuery])

  const memberId = searchParams.get('member')
  const [memberSearch, setMemberSearch] = useState('')
  const debouncedSearch = useDebouncedValue(memberSearch)
  const memberQuery = { q: debouncedSearch || undefined, status: ['ACTIVE' as const, 'PROBATION' as const, 'ON_LEAVE' as const], size: 20 }
  const members = useQuery({
    queryKey: memberQueryKeys.list(clubId, memberQuery),
    queryFn: () => memberRepository.list(clubId, memberQuery),
    enabled: seesAll && tab === 'members',
    placeholderData: keepPreviousData,
  })
  const targetUserId = tab === 'mine' ? null : memberId
  const effective = useQuery({
    queryKey: roleQueryKeys.effective(clubId, targetUserId),
    queryFn: () => roleRepository.effectivePermissions(clubId, targetUserId ?? undefined),
    enabled: tab === 'mine' || (tab === 'members' && memberId !== null),
  })

  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: roleQueryKeys.all })
    await queryClient.invalidateQueries({ queryKey: orgQueryKeys.all })
    await queryClient.invalidateQueries({ queryKey: clubQueryKeys.detail(clubId) })
    await queryClient.invalidateQueries({ queryKey: sessionQueryKey })
  }

  const [archivingRole, setArchivingRole] = useState<RoleView | null>(null)
  const archiveRole = useMutation({
    mutationFn: (role: RoleView) => roleRepository.archiveRole(clubId, role.id, role.version),
    meta: { silentError: true },
    onSuccess: async (_, role) => {
      setArchivingRole(null)
      await refresh()
      toast.success(`Đã xóa role ${role.name}.`)
    },
    onError: (error) => {
      if (isConflict(error)) {
        setArchivingRole(null)
        toast.error(getErrorMessage(error))
        void refresh()
      }
    },
  })

  const restore = useMutation({
    mutationFn: () => roleRepository.restoreTemplates(clubId),
    meta: { silentError: true },
    onSuccess: async (result) => {
      queryClient.setQueryData(roleQueryKeys.list(clubId), result)
      await refresh()
      toast.success('Đã khôi phục role mẫu.')
    },
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  const [editingGroup, setEditingGroup] = useState<PermissionGroupView | 'new' | null>(null)
  const [archivingGroup, setArchivingGroup] = useState<PermissionGroupView | null>(null)
  const archiveGroup = useMutation({
    mutationFn: (group: PermissionGroupView) => roleRepository.archiveGroup(clubId, group.id, group.version),
    meta: { silentError: true },
    onSuccess: async (_, group) => {
      setArchivingGroup(null)
      await refresh()
      toast.success(`Đã xóa nhóm quyền ${group.name}.`)
    },
    onError: (error) => {
      if (isConflict(error)) {
        setArchivingGroup(null)
        toast.error(getErrorMessage(error))
        void refresh()
      }
    },
  })

  const roles = list.data?.roles ?? []
  const roleNames = new Map(roles.map((role) => [role.id, role]))
  const permissionLabel = (code: string) => catalog.data?.permissions.find((permission) => permission.code === code)?.label ?? code

  return {
    clubId,
    clubName: club.name,
    tab,
    tabs,
    setTab: (value: string) => setParam('tab', value),
    loading: list.isPending,
    error: list.error,
    retry: () => void list.refetch(),
    list: list.data ?? null,
    roles,
    roleById: (roleId: string) => roleNames.get(roleId),
    canCreateRole: list.data?.allowedActions.includes('CREATE_ROLE') ?? false,
    canCreateGroup: list.data?.allowedActions.includes('CREATE_GROUP') ?? false,
    missingTemplates: list.data?.allowedActions.includes('RESTORE_TEMPLATES') ? list.data.missingTemplates : [],
    restoreTemplates: () => restore.mutate(),
    restoring: restore.isPending,
    archivingRole,
    requestArchiveRole: setArchivingRole,
    cancelArchiveRole: () => !archiveRole.isPending && (setArchivingRole(null), archiveRole.reset()),
    confirmArchiveRole: () => archivingRole && archiveRole.mutate(archivingRole),
    archivingRolePending: archiveRole.isPending,
    archiveRoleError: archiveRole.error ? getErrorMessage(archiveRole.error) : null,
    catalogLoading: catalog.isPending,
    catalogError: catalog.error,
    retryCatalog: () => void catalog.refetch(),
    catalogQuery,
    setCatalogQuery,
    catalogModules,
    catalogCount: catalog.data?.permissions.length ?? 0,
    permissionLabel,
    groups: groups.data ?? [],
    groupsLoading: groups.isPending && groups.fetchStatus !== 'idle',
    groupsError: groups.error,
    retryGroups: () => void groups.refetch(),
    editingGroup,
    openGroup: setEditingGroup,
    closeGroup: () => setEditingGroup(null),
    archivingGroup,
    requestArchiveGroup: setArchivingGroup,
    cancelArchiveGroup: () => !archiveGroup.isPending && (setArchivingGroup(null), archiveGroup.reset()),
    confirmArchiveGroup: () => archivingGroup && archiveGroup.mutate(archivingGroup),
    archivingGroupPending: archiveGroup.isPending,
    archiveGroupError: archiveGroup.error ? getErrorMessage(archiveGroup.error) : null,
    memberSearch,
    setMemberSearch,
    members: members.data?.content ?? [],
    membersLoading: members.isPending && members.fetchStatus !== 'idle',
    membersError: members.error,
    retryMembers: () => void members.refetch(),
    memberId,
    selectMember: (userId: string | null) => setParam('member', userId),
    effective: effective.data ?? null,
    effectiveLoading: effective.isPending && effective.fetchStatus !== 'idle',
    effectiveError: effective.error,
    retryEffective: () => void effective.refetch(),
    catalog: catalog.data ?? null,
  }
}

export type RolesViewModel = ReturnType<typeof useRolesViewModel>
