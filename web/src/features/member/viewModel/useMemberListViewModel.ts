import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useCallback } from 'react'
import type { MemberStatus } from '@/features/account/model/accountTypes'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { getErrorMessage } from '@/api/apiError'
import { useClampPage } from '@/shared/hooks/useClampPage'
import { useQueryUpdater, useUrlKeyword } from '@/shared/hooks/useQueryState'
import { readList, readOptionalEnum, readPage, readText, writeList, writePage, writeText } from '@/shared/lib/queryParams'
import { useFileDownload } from '@/shared/hooks/useFileDownload'
import { memberRepository } from '../model/memberRepository'
import type { MemberQuery, MemberRoleFilter } from '../model/memberTypes'
import { memberQueryKeys } from './memberQueryKeys'

/** FR-RPT-01: phân trang khi quá 50 bản ghi. */
const PAGE_SIZE = 50
const MEMBER_STATUSES: MemberStatus[] = ['PENDING', 'PROBATION', 'ACTIVE', 'ON_LEAVE', 'LEFT']
const MEMBER_ROLES: MemberRoleFilter[] = ['PRESIDENT', 'VICE_PRESIDENT', 'TREASURER', 'DEPARTMENT_HEAD', 'DEPARTMENT_VICE_HEAD', 'NONE']

export function useMemberListViewModel() {
  const { clubId, club } = useCurrentClub()
  const [searchParams, update] = useQueryUpdater()
  const statuses = readList(searchParams, 'status', MEMBER_STATUSES, [])
  const departmentId = readText(searchParams, 'department')
  const role = readOptionalEnum(searchParams, 'role', MEMBER_ROLES)
  const joinYear = /^\d{4}$/.test(searchParams.get('joinYear') ?? '') ? (searchParams.get('joinYear') ?? '') : ''
  const page = readPage(searchParams, 'page')
  const search = useUrlKeyword(searchParams, update, 'q', (next) => writePage(next, 'page', 0))
  const debouncedKeyword = search.committed
  const setPage = useCallback((value: number) => update((next) => writePage(next, 'page', value)), [update])
  const setFilter = (name: string) => (value: string) =>
    update((next) => {
      writeText(next, name, value)
      writePage(next, 'page', 0)
    })

  const query: MemberQuery = {
    q: debouncedKeyword || undefined,
    status: statuses.length > 0 ? statuses : undefined,
    departmentId: departmentId || undefined,
    role: role || undefined,
    joinYear: joinYear ? Number(joinYear) : undefined,
    page,
    size: PAGE_SIZE,
  }
  const members = useQuery({
    queryKey: memberQueryKeys.list(clubId, query),
    queryFn: () => memberRepository.list(clubId, query),
    placeholderData: keepPreviousData,
  })
  const facets = useQuery({ queryKey: memberQueryKeys.facets(clubId), queryFn: () => memberRepository.facets(clubId) })
  useClampPage(page, members.data?.totalPages, setPage)

  const exporter = useFileDownload('thanh-vien.xlsx')
  const activeCount = statuses.length + Number(Boolean(departmentId)) + Number(Boolean(role)) + Number(Boolean(joinYear))

  return {
    clubName: club.name,
    /** Ban chủ nhiệm thấy liên hệ, MSSV và tìm theo các trường đó; máy chủ quyết định (SRS 3.5). */
    canManage: club.allowedActions.includes('MANAGE_MEMBERS'),
    /** FR-MEM-11: xuất Excel theo bộ lọc đang chọn (không theo trang). */
    canExport: club.allowedActions.includes('EXPORT_MEMBERS'),
    exportExcel: () => exporter.download(() => memberRepository.exportList(clubId, { ...query, page: undefined, size: undefined })),
    exporting: exporter.pending,
    keyword: search.keyword,
    setKeyword: search.setKeyword,
    statuses,
    toggleStatus: (status: MemberStatus) =>
      update((next) => {
        writeList(next, 'status', statuses.includes(status) ? statuses.filter((item) => item !== status) : [...statuses, status], [])
        writePage(next, 'page', 0)
      }),
    departmentId,
    setDepartmentId: setFilter('department'),
    role,
    setRole: (value: MemberRoleFilter | '') => setFilter('role')(value),
    joinYear,
    setJoinYear: setFilter('joinYear'),
    activeCount,
    clearFilters: () =>
      update((next) => {
        for (const name of ['status', 'department', 'role', 'joinYear', 'page']) next.delete(name)
      }),
    departments: facets.data?.departments ?? [],
    joinYears: facets.data?.joinYears ?? [],
    facetsError: facets.error ? getErrorMessage(facets.error) : null,
    retryFacets: () => void facets.refetch(),
    members: members.data?.content ?? [],
    loading: members.isPending,
    error: members.error,
    refetch: () => void members.refetch(),
    page: members.data?.page ?? 0,
    totalPages: members.data?.totalPages ?? 0,
    totalElements: members.data?.totalElements ?? 0,
    pageSize: PAGE_SIZE,
    setPage,
  }
}

export type MemberListViewModel = ReturnType<typeof useMemberListViewModel>
