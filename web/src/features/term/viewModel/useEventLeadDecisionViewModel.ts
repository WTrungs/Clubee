import { useInfiniteQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { getErrorMessage } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { selectableLead } from '@/features/event/viewModel/eventDisplay'
import { termRepository } from '../model/termRepository'
import type { EventLeadAction, EventLeadDecisionRequest, HandoverItem } from '../model/handoverTypes'

/** FR-TERM-05: giữ Trưởng BTC đang hiệu lực, hoặc chọn người thay trong số thành viên Thử việc, Chính thức (BR-ORG-01). */
export function useEventLeadDecisionViewModel(item: HandoverItem, handoverId: string) {
  const { clubId } = useCurrentClub()
  const [search, setSearch] = useState('')
  const candidates = useInfiniteQuery({
    queryKey: ['terms', 'eventLeadCandidates', clubId, handoverId, search],
    initialPageParam: 0,
    queryFn: ({ pageParam }) => termRepository.eventLeadCandidates(clubId, handoverId, { page: pageParam, size: 50, q: search }),
    getNextPageParam: (last) => last.page + 1 < last.totalPages ? last.page + 1 : undefined,
    staleTime: 0,
  })
  const lead = item.event?.lead ?? null
  const previous = item.eventLead
  const [action, setAction] = useState<EventLeadAction>(lead !== null && previous?.action !== 'REPLACE' ? 'KEEP' : 'REPLACE')
  const [userId, setUserId] = useState(previous?.action === 'REPLACE' ? previous.person.id : '')
  const options = (candidates.data?.pages.flatMap((page) => page.content) ?? []).filter((candidate) => candidate.id !== lead?.id)
  const selected = selectableLead(options, userId)

  return {
    lead,
    canKeep: lead !== null,
    action,
    setAction,
    options,
    selected,
    setUserId,
    search,
    setSearch,
    hasMore: candidates.hasNextPage,
    loadingMore: candidates.isFetchingNextPage,
    loadMore: () => void candidates.fetchNextPage(),
    candidatesLoading: candidates.isPending,
    candidatesError: candidates.error ? getErrorMessage(candidates.error) : null,
    /** Người đã chọn lần trước không còn trong danh sách ứng viên thì phải chọn lại. */
    previousGone: previous?.action === 'REPLACE' && !candidates.isPending && !candidates.isError && !candidates.hasNextPage && search === '' && selected === '',
    canSubmit: action === 'KEEP' ? lead !== null : selected !== '' && !candidates.isError,
    request: (): EventLeadDecisionRequest => (action === 'KEEP' ? { action: 'KEEP' } : { action: 'REPLACE', userId: selected }),
  }
}
