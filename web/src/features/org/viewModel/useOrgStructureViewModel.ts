import { useMutation, useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { toast } from 'sonner'
import { getErrorMessage, isConflict } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { memberRepository } from '@/features/member/model/memberRepository'
import { memberQueryKeys } from '@/features/member/viewModel/memberQueryKeys'
import { useRefreshMemberData } from '@/features/member/viewModel/useRefreshMemberData'
import { isTermOverdue } from '@/features/term/viewModel/termDisplay'
import { useNow } from '@/shared/hooks/useNow'
import { orgRepository } from '../model/orgRepository'
import type { Department, DepartmentStatus, Position } from '../model/orgTypes'
import { groupMembersByDepartment } from './membersByDepartment'
import { orgQueryKeys } from './orgQueryKeys'

export type OrgTab = 'chart' | 'positions' | 'history'

export const ROSTER_LIMIT = 200

export interface AssignPreset {
  role?: Position['role']
  departmentId?: string
  userId?: string
  userName?: string
}

/** Màn Cơ cấu: ban chủ nhiệm, ban chuyên môn và người phụ trách (FR-ORG-01, 02, 03). Ban đang chọn nằm trên URL. */
export function useOrgStructureViewModel() {
  const { clubId, club } = useCurrentClub()
  const refresh = useRefreshMemberData(clubId)
  const now = useNow()
  const [searchParams, setSearchParams] = useQueryParams()
  const [departmentForm, setDepartmentForm] = useState<{ mode: 'create' } | { mode: 'edit'; department: Department } | null>(null)
  const [closing, setClosing] = useState<Department | null>(null)
  const [assign, setAssign] = useState<AssignPreset | null>(null)
  const [revoking, setRevoking] = useState<Position | null>(null)
  const [transferringId, setTransferringId] = useState<string | null>(null)
  const assignable = useQuery({ queryKey: orgQueryKeys.assignableRoles(clubId), queryFn: () => orgRepository.assignableRoles(clubId) })

  // Trạng thái lọc và ban đang chọn cùng nằm trên URL để liên kết tới ban đã đóng vẫn mở đúng chi tiết.
  const status: DepartmentStatus = searchParams.get('status') === 'CLOSED' ? 'CLOSED' : 'ACTIVE'
  const departments = useQuery({ queryKey: orgQueryKeys.departments(clubId, status), queryFn: () => orgRepository.departments(clubId, status) })
  const board = useQuery({ queryKey: orgQueryKeys.positions(clubId, { scopeId: clubId }), queryFn: () => orgRepository.positions(clubId, { scopeId: clubId }) })
  const selectedId = searchParams.get('department')
  const selected = departments.data?.find((department) => department.id === selectedId) ?? null
  const shown = selected
  const members = useQuery({
    queryKey: memberQueryKeys.list(clubId, { departmentId: shown?.id, size: 50 }),
    queryFn: () => memberRepository.list(clubId, { departmentId: shown?.id, size: 50 }),
    enabled: shown !== null && shown.status === 'ACTIVE',
  })

  const close = useMutation({
    mutationFn: ({ department, reason }: { department: Department; reason: string }) =>
      orgRepository.closeDepartment(clubId, department.id, { action: 'CLOSE', reason, version: department.version }),
    meta: { silentError: true },
    onSuccess: async (closed) => {
      await refresh()
      setClosing(null)
      toast.success(`Đã đóng ban ${closed.name}. Ban vẫn tra cứu được ở mục Đã đóng.`)
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      if (isConflict(error)) {
        setClosing(null)
        void refresh()
      }
    },
  })

  const canViewHistory = club.allowedActions.includes('VIEW_PERSONNEL_HISTORY')
  const tabParam = searchParams.get('tab')
  const tab: OrgTab = tabParam === 'positions' ? 'positions' : tabParam === 'history' && canViewHistory ? 'history' : 'chart'
  const showRoster = status === 'ACTIVE' && departments.isSuccess && selected === null
  const roster = useQuery({
    queryKey: memberQueryKeys.list(clubId, { size: ROSTER_LIMIT }),
    queryFn: () => memberRepository.list(clubId, { size: ROSTER_LIMIT }),
    enabled: tab === 'chart' && showRoster,
  })
  const rosterGroups = useMemo(() => groupMembersByDepartment(roster.data?.content ?? [], departments.data ?? []), [roster.data, departments.data])

  const updateParams = (change: (next: URLSearchParams) => void) => {
    const next = new URLSearchParams(searchParams)
    change(next)
    setSearchParams(next, { replace: true })
  }
  const select = (departmentId: string | null) =>
    updateParams((next) => {
      if (departmentId) next.set('department', departmentId)
      else next.delete('department')
    })

  return {
    clubId,
    clubName: club.name,
    coverUrl: club.coverUrl,
    /** Tab nằm trên URL để trang Nhiệm kỳ mở thẳng tab Chức vụ (FR-ORG-06). */
    tab,
    setTab: (value: string) =>
      updateParams((next) => {
        next.delete('department')
        if (value !== 'positions') {
          next.delete('term')
          next.delete('scope')
          next.delete('holding')
        }
        if (value === 'positions' || value === 'history') next.set('tab', value)
        else next.delete('tab')
      }),
    term: club.currentTerm,
    canViewHistory,
    canManage: club.allowedActions.includes('MANAGE_ORG'),
    /** Máy chủ không cho gán chức vụ thường trực mới khi đang bàn giao hoặc nhiệm kỳ đã quá ngày kết thúc. */
    canAssign: club.allowedActions.includes('ASSIGN_POSITION') || assignable.data?.some((role) => role.allowedActions?.includes('ASSIGN')) === true,
    termOverdue: club.currentTerm !== null && isTermOverdue(club.currentTerm, new Date(now)),
    termsPath: `/clubs/${encodeURIComponent(clubId)}/terms`,
    status,
    setStatus: (value: DepartmentStatus) =>
      updateParams((next) => {
        if (value === 'CLOSED') next.set('status', 'CLOSED')
        else next.delete('status')
        next.delete('department')
      }),
    departments: departments.data ?? [],
    loading: departments.isPending,
    error: departments.error,
    refetch: () => void departments.refetch(),
    board: board.data?.content ?? [],
    boardLoading: board.isPending,
    boardError: board.error,
    selected,
    shown,
    shownId: shown?.id ?? null,
    select,
    members: members.data?.content ?? [],
    membersLoading: members.isPending && members.fetchStatus !== 'idle',
    membersError: members.error,
    refetchMembers: () => void members.refetch(),
    showRoster,
    rosterGroups,
    rosterLoading: roster.isPending && roster.fetchStatus !== 'idle',
    rosterError: roster.error,
    refetchRoster: () => void roster.refetch(),
    rosterShown: roster.data?.content.length ?? 0,
    rosterTotal: roster.data?.totalElements ?? 0,
    membersPath: `/clubs/${encodeURIComponent(clubId)}/members`,
    departmentForm,
    openCreateDepartment: () => setDepartmentForm({ mode: 'create' }),
    openEditDepartment: (department: Department) => setDepartmentForm({ mode: 'edit', department }),
    closeDepartmentForm: () => setDepartmentForm(null),
    closing,
    requestClose: (department: Department) => {
      if (!close.isPending) setClosing(department)
    },
    cancelClose: () => {
      if (!close.isPending) setClosing(null)
    },
    confirmClose: (reason: string) => {
      if (closing) close.mutate({ department: closing, reason })
    },
    closePending: close.isPending,
    assign,
    openAssign: (preset: AssignPreset = {}) => setAssign(preset),
    closeAssign: () => setAssign(null),
    revoking,
    openRevoke: (position: Position) => setRevoking(position),
    closeRevoke: () => setRevoking(null),
    /** Chuyển thành viên của ban đang chọn (FR-MEM-10); số người lấy lại từ máy chủ sau mỗi lần chuyển. */
    transferring: shown !== null && shown.id === transferringId ? { id: shown.id, name: shown.name, memberCount: shown.memberCount } : null,
    openTransfer: (department: Department) => setTransferringId(department.id),
    closeTransfer: () => setTransferringId(null),
  }
}

export type OrgStructureViewModel = ReturnType<typeof useOrgStructureViewModel>
