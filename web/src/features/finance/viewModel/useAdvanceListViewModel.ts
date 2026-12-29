import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useCallback } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { useQueryUpdater, useUrlKeyword } from '@/shared/hooks/useQueryState'
import { useReturnState } from '@/shared/hooks/useReturnNavigation'
import { readEnum, readFlag, readPage, writeFlag, writePage, writeText } from '@/shared/lib/queryParams'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { useClampPage } from '@/shared/hooks/useClampPage'
import { advanceRepository } from '../model/advanceRepository'
import type { AdvanceQuery } from '../model/advanceTypes'
import { ADVANCE_FILTERS, type AdvanceFilter } from './advanceDisplay'
import { transactionPath } from './financePaths'
import { financeQueryKeys } from './financeQueryKeys'

const PAGE_SIZE = 20
const ADVANCE_FILTER_KEYS: AdvanceFilter[] = ADVANCE_FILTERS.map((item) => item.key)
/** Tạm ứng đang mở trong sheet nằm trên URL để thông báo dẫn thẳng tới được. */
export const ADVANCE_PARAM = 'adv'

/** Tab Tạm ứng của một quỹ (FR-FIN-07): lọc trạng thái, Của tôi, Quá hạn, tìm, phân trang; mở chi tiết qua `?adv=`. */
export function useAdvanceListViewModel(fundId: string, enabled: boolean) {
  const { clubId } = useCurrentClub()
  const [searchParams, setSearchParams] = useQueryParams()
  const location = useLocation()
  const navigate = useNavigate()
  const [, update] = useQueryUpdater()
  const returnState = useReturnState()
  const filter = readEnum(searchParams, 'advFilter', ADVANCE_FILTER_KEYS, 'OPEN')
  const mine = readFlag(searchParams, 'advMine')
  const overdue = readFlag(searchParams, 'advOverdue')
  const search = useUrlKeyword(searchParams, update, 'advQ', (next) => writePage(next, 'advPage', 0))
  const debouncedKeyword = search.committed
  const page = readPage(searchParams, 'advPage')
  const setPage = useCallback((value: number) => update((next) => writePage(next, 'advPage', value)), [update])

  const query: AdvanceQuery = {
    fundId,
    status: ADVANCE_FILTERS.find((item) => item.key === filter)?.statuses,
    mine: mine || undefined,
    overdue: overdue || undefined,
    q: debouncedKeyword || undefined,
    page,
    size: PAGE_SIZE,
  }
  const list = useQuery({
    queryKey: financeQueryKeys.advanceList(clubId, query),
    queryFn: () => advanceRepository.list(clubId, query),
    enabled,
    placeholderData: keepPreviousData,
  })
  useClampPage(page, list.data?.totalPages, setPage)
  const setFlag = (name: string) => (value: boolean) =>
    update((next) => {
      writeFlag(next, name, value)
      writePage(next, 'advPage', 0)
    })

  return {
    advances: list.data?.content ?? [],
    loading: list.isPending && enabled,
    error: list.error,
    refetch: () => void list.refetch(),
    filter,
    setFilter: (value: AdvanceFilter) =>
      update((next) => {
        writeText(next, 'advFilter', value, 'OPEN')
        writePage(next, 'advPage', 0)
      }),
    filters: ADVANCE_FILTERS,
    mine,
    setMine: setFlag('advMine'),
    overdue,
    setOverdue: setFlag('advOverdue'),
    keyword: search.keyword,
    setKeyword: search.setKeyword,
    page: list.data?.page ?? 0,
    totalPages: list.data?.totalPages ?? 0,
    totalElements: list.data?.totalElements ?? 0,
    pageSize: PAGE_SIZE,
    setPage,
    openedAdvanceId: searchParams.get(ADVANCE_PARAM),
    openAdvance: (advanceId: string) => {
      const next = new URLSearchParams(searchParams)
      next.set(ADVANCE_PARAM, advanceId)
      setSearchParams(next, { state: { openedInPage: true } })
    },
    openLinkedTransaction: (transactionId: string) => void navigate(transactionPath(clubId, transactionId, fundId), { state: returnState }),
    // Mở ngay trong trang thì đóng bằng lùi lịch sử; mở từ liên kết (thông báo) thì chỉ bỏ tham số.
    closeAdvance: () => {
      if ((location.state as { openedInPage?: boolean } | null)?.openedInPage) {
        void navigate(-1)
        return
      }
      const next = new URLSearchParams(searchParams)
      next.delete(ADVANCE_PARAM)
      setSearchParams(next, { replace: true })
    },
  }
}

export type AdvanceListViewModel = ReturnType<typeof useAdvanceListViewModel>
