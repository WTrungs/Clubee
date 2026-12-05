import { keepPreviousData, useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useSession } from '@/features/account/viewModel/useSession'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { publicClubRepository } from '../model/publicClubRepository'
import type { OpenActivityQuery, OpenActivityType, PublicClubQuery } from '../model/clubTypes'

export const publicClubQueryKeys = {
  list: (query: PublicClubQuery) => ['publicClubs', 'list', query] as const,
  fields: ['publicClubs', 'fields'] as const,
  detail: (clubId: string) => ['publicClubs', 'detail', clubId] as const,
  news: (clubId: string) => ['publicClubs', 'news', clubId] as const,
  pastActivities: (clubId: string) => ['publicClubs', 'pastActivities', clubId] as const,
  openActivities: (scope: OpenActivityScope, query: OpenActivityQuery) => ['publicClubs', 'openActivities', scope, query] as const,
  newsDetail: (clubId: string, newsId: string) => ['publicClubs', 'news', clubId, newsId] as const,
}

const PAGE_SIZE = 12

export type OpenActivityScope = 'public' | 'member'

/** FR-CLB-05: danh bạ CLB đang hoạt động cho mọi người, tìm theo tên và lọc theo lĩnh vực. */
export function usePublicDirectoryViewModel() {
  const [keyword, setKeyword] = useState('')
  const debouncedKeyword = useDebouncedValue(keyword.trim(), 300)
  const [field, setField] = useState('')
  const [page, setPage] = useState(0)
  const query: PublicClubQuery = { q: debouncedKeyword || undefined, field: field || undefined, page, size: PAGE_SIZE }
  const clubs = useQuery({ queryKey: publicClubQueryKeys.list(query), queryFn: () => publicClubRepository.list(query), placeholderData: keepPreviousData })
  const fields = useQuery({ queryKey: publicClubQueryKeys.fields, queryFn: publicClubRepository.fields, staleTime: 5 * 60_000 })
  const filtered = keyword.trim() !== '' || field !== ''

  return {
    keyword,
    setKeyword: (value: string) => {
      setKeyword(value)
      setPage(0)
    },
    field,
    setField: (value: string) => {
      setField(value)
      setPage(0)
    },
    fields: fields.data ?? [],
    filtered,
    clearFilters: () => {
      setKeyword('')
      setField('')
      setPage(0)
    },
    clubs: clubs.data?.content ?? [],
    loading: clubs.isPending,
    error: clubs.error,
    refetch: () => void clubs.refetch(),
    page: clubs.data?.page ?? 0,
    totalPages: clubs.data?.totalPages ?? 0,
    totalElements: clubs.data?.totalElements ?? 0,
    pageSize: PAGE_SIZE,
    setPage,
  }
}

/** Trang công khai của một CLB; người đã đăng nhập được gợi ý sang trang Tìm CLB để xin gia nhập. */
export function usePublicClubViewModel(clubId: string) {
  const session = useSession()
  const club = useQuery({ queryKey: publicClubQueryKeys.detail(clubId), queryFn: () => publicClubRepository.get(clubId) })
  const past = useInfiniteQuery({
    queryKey: publicClubQueryKeys.pastActivities(clubId),
    queryFn: ({ pageParam }) => publicClubRepository.pastActivities(clubId, pageParam),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    enabled: club.isSuccess,
  })
  return {
    past: past.data?.pages.flatMap((page) => page.content) ?? [],
    pastTotal: past.data?.pages[0]?.totalElements ?? 0,
    pastLoading: past.isPending && club.isSuccess,
    pastError: past.error,
    retryPast: () => void past.refetch(),
    hasMorePast: past.hasNextPage,
    loadingMorePast: past.isFetchingNextPage,
    loadMorePast: () => void past.fetchNextPage(),
    club: club.data ?? null,
    loading: club.isPending,
    error: club.error,
    refetch: () => void club.refetch(),
    signedIn: Boolean(session.data),
    isAdmin: session.data?.accountType === 'ADMIN',
  }
}

/** FR-CLB-07: một tin đã xuất bản và vài tin khác của CLB. */
export function usePublicNewsViewModel(clubId: string, newsId: string) {
  const news = useQuery({ queryKey: publicClubQueryKeys.newsDetail(clubId, newsId), queryFn: () => publicClubRepository.newsDetail(clubId, newsId) })
  const others = useQuery({ queryKey: publicClubQueryKeys.news(clubId), queryFn: () => publicClubRepository.news(clubId) })
  return {
    news: news.data ?? null,
    loading: news.isPending,
    error: news.error,
    refetch: () => void news.refetch(),
    others: (others.data?.content ?? []).filter((item) => item.id !== newsId).slice(0, 3),
  }
}

export const OPEN_ACTIVITY_TYPE_LABEL: Record<OpenActivityType, string> = { EVENT: 'Sự kiện', RECRUITMENT: 'Đợt tuyển' }

export function useOpenActivitiesViewModel(scope: OpenActivityScope, active = true) {
  const [keyword, setKeyword] = useState('')
  const debouncedKeyword = useDebouncedValue(keyword.trim(), 300)
  const [field, setField] = useState('')
  const [type, setType] = useState<OpenActivityType | ''>('')
  const [page, setPage] = useState(0)
  const query: OpenActivityQuery = { q: debouncedKeyword || undefined, field: field || undefined, type: type || undefined, page, size: PAGE_SIZE }
  const activities = useQuery({
    queryKey: publicClubQueryKeys.openActivities(scope, query),
    queryFn: () => (scope === 'member' ? publicClubRepository.openActivitiesForMe(query) : publicClubRepository.openActivities(query)),
    placeholderData: keepPreviousData,
    enabled: active,
  })
  const fields = useQuery({ queryKey: publicClubQueryKeys.fields, queryFn: publicClubRepository.fields, staleTime: 5 * 60_000, enabled: active })
  const resetPage = <T,>(setter: (value: T) => void) => (value: T) => {
    setter(value)
    setPage(0)
  }
  return {
    scope,
    keyword,
    setKeyword: resetPage(setKeyword),
    field,
    setField: resetPage(setField),
    fields: fields.data ?? [],
    type,
    setType: resetPage((value: string) => setType(value === 'EVENT' || value === 'RECRUITMENT' ? value : '')),
    activities: activities.data?.content ?? [],
    loading: activities.isPending,
    error: activities.error,
    refetch: () => void activities.refetch(),
    page: activities.data?.page ?? 0,
    totalPages: activities.data?.totalPages ?? 0,
    setPage,
  }
}
