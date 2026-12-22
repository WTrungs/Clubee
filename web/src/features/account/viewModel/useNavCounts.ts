import { queryOptions, useQuery } from '@tanstack/react-query'
import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router'
import { navCountsQueryRoot } from '@/api/queryClient'
import { navCountRepository } from '../model/navCountRepository'
import type { NavCountDetailKey, NavCountKey, NavCounts } from '../model/navCountTypes'

const REFRESH_MS = 60_000

export const navCountQuery = (clubId: string | undefined) =>
  queryOptions({
    queryKey: [...navCountsQueryRoot, clubId ?? ''],
    queryFn: () => navCountRepository.get(clubId),
    staleTime: 0,
    refetchInterval: REFRESH_MS,
    refetchOnWindowFocus: true,
  })

export const navCountLabel = (count: number) => (count > 9 ? '9+' : String(count))

export const navCountDescription = (count: number) => `${count} việc đang chờ bạn xử lý`

export const hasPendingItems = (data: NavCounts | undefined) => (data ? Object.values(data.items).some((count) => count > 0) : false)

export function useNavCounts(clubId: string | undefined, enabled: boolean) {
  const { pathname } = useLocation()
  const query = useQuery({ ...navCountQuery(clubId), enabled })
  const { refetch } = query
  const lastPathname = useRef(pathname)
  useEffect(() => {
    if (lastPathname.current === pathname) return
    lastPathname.current = pathname
    if (enabled) void refetch({ cancelRefetch: false })
  }, [pathname, enabled, refetch])
  const data = query.data
  return {
    countOf: (key: NavCountKey | undefined) => (key && data ? data.items[key] : 0),
    clubTotal: (id: string) => data?.clubs.find((club) => club.clubId === id)?.total ?? 0,
    anyPending: hasPendingItems(data),
  }
}

export function useNavCount(clubId: string, key: NavCountKey, enabled = true): number | undefined {
  const query = useQuery({ ...navCountQuery(clubId), enabled, refetchInterval: false })
  const count = query.data?.items[key]
  return count ? count : undefined
}

export function useNavActionCount(clubId: string, enabled = true): (key: NavCountDetailKey) => number | undefined {
  const query = useQuery({ ...navCountQuery(clubId), enabled, refetchInterval: false })
  const detail = query.data?.detail
  return (key) => detail?.[key] || undefined
}

export type NavCountsViewModel = ReturnType<typeof useNavCounts>
