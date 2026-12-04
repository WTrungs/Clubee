import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import type { ClubStatus } from '@/features/club/model/clubTypes'
import { useClampPage } from '@/shared/hooks/useClampPage'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { adminRepository } from '../model/adminRepository'
import type { AdminClubQuery } from '../model/adminTypes'
import { adminQueryKeys } from './adminQueryKeys'

export function useAdminClubsViewModel() {
  const [keyword, setKeyword] = useState('')
  const debouncedKeyword = useDebouncedValue(keyword.trim(), 300)
  const [status, setStatus] = useState<ClubStatus | ''>('')
  const [page, setPage] = useState(0)
  const query: AdminClubQuery = { q: debouncedKeyword, status, page, size: 20 }
  const clubs = useQuery({ queryKey: adminQueryKeys.clubs(query), queryFn: () => adminRepository.clubs(query), placeholderData: keepPreviousData })
  useClampPage(page, clubs.data?.totalPages, setPage)
  return {
    keyword,
    setKeyword: (value: string) => {
      setKeyword(value)
      setPage(0)
    },
    status,
    setStatus: (value: ClubStatus | '') => {
      setStatus(value)
      setPage(0)
    },
    clubs: clubs.data?.content ?? [],
    loading: clubs.isPending,
    refreshing: clubs.isPlaceholderData,
    error: clubs.error,
    refetch: () => void clubs.refetch(),
    page: clubs.data?.page ?? 0,
    totalPages: clubs.data?.totalPages ?? 0,
    totalElements: clubs.data?.totalElements ?? 0,
    setPage,
  }
}
