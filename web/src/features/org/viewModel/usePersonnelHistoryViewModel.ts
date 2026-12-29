import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { parseLogRange } from '@/features/report/viewModel/useAuditLogViewModel'
import { termRepository } from '@/features/term/model/termRepository'
import { termQueryKeys } from '@/features/term/viewModel/termQueryKeys'
import { formatDate } from '@/shared/format/formatDate'
import { useClampPage } from '@/shared/hooks/useClampPage'
import { orgRepository } from '../model/orgRepository'
import type { PersonnelChangeKind, PersonnelChangeQuery } from '../model/orgTypes'
import { PERSONNEL_CHANGE_KINDS, personnelChangeKindDisplay } from './orgDisplay'
import { orgQueryKeys } from './orgQueryKeys'

const PAGE_SIZE = 20
const dayText = (day: string) => formatDate(`${day}T12:00:00+07:00`)

export function usePersonnelHistoryViewModel(enabled: boolean) {
  const { clubId, club } = useCurrentClub()
  const [termId, setTermIdState] = useState('')
  const [kind, setKindState] = useState<PersonnelChangeKind | ''>('')
  const [userId, setUserIdState] = useState('')
  const [range, setRange] = useState<{ from: string; to: string }>({ from: '', to: '' })
  const [fromText, setFromText] = useState('')
  const [toText, setToText] = useState('')
  const [rangeError, setRangeError] = useState<{ field: 'from' | 'to'; message: string } | null>(null)
  const [page, setPage] = useState(0)

  const terms = useQuery({ queryKey: termQueryKeys.list(clubId), queryFn: () => termRepository.list(clubId), enabled })
  const closedTerms = (terms.data ?? []).filter((term) => term.status === 'CLOSED')
  const query: PersonnelChangeQuery = {
    termId: termId || undefined,
    kind: kind || undefined,
    userId: userId || undefined,
    from: range.from || undefined,
    to: range.to || undefined,
    page,
    size: PAGE_SIZE,
  }
  const list = useQuery({
    queryKey: orgQueryKeys.personnelChanges(clubId, query),
    queryFn: () => orgRepository.personnelChanges(clubId, query),
    enabled,
    placeholderData: keepPreviousData,
  })
  useClampPage(page, list.data?.totalPages, setPage)

  const applyRange = (next: { from: string; to: string }) => {
    setRange(next)
    setFromText(next.from ? dayText(next.from) : '')
    setToText(next.to ? dayText(next.to) : '')
    setRangeError(null)
    setPage(0)
  }
  const people = list.data?.people ?? []
  const rangeLabel = range.from || range.to ? `${range.from ? dayText(range.from) : '…'} – ${range.to ? dayText(range.to) : '…'}` : ''

  return {
    termId,
    termOptions: [
      { value: '', label: club.currentTerm ? `Hiện tại - ${club.currentTerm.name}` : 'Hiện tại' },
      ...closedTerms.map((term) => ({ value: term.id, label: `${term.name} (đã đóng)` })),
    ],
    termsError: terms.error,
    retryTerms: () => void terms.refetch(),
    setTermId: (value: string) => {
      setTermIdState(value)
      setUserIdState('')
      setPage(0)
    },
    term: list.data?.term ?? null,
    kinds: PERSONNEL_CHANGE_KINDS.map((value) => ({ value, label: personnelChangeKindDisplay[value].label })),
    kind,
    setKind: (value: PersonnelChangeKind | '') => {
      setKindState(value)
      setPage(0)
    },
    people,
    userId,
    personName: people.find((person) => person.id === userId)?.fullName ?? '',
    setUserId: (value: string) => {
      setUserIdState(value)
      setPage(0)
    },
    fromText,
    setFromText,
    toText,
    setToText,
    rangeError,
    rangeLabel,
    applyRange: () => {
      const parsed = parseLogRange(fromText, toText)
      if (!parsed.ok) return setRangeError({ field: parsed.field, message: parsed.message })
      applyRange({ from: parsed.from ?? '', to: parsed.to ?? '' })
    },
    clearRange: () => applyRange({ from: '', to: '' }),
    clearFilters: () => {
      setTermIdState('')
      setKindState('')
      setUserIdState('')
      applyRange({ from: '', to: '' })
    },
    rows: list.data?.content ?? [],
    loading: list.isPending,
    refreshing: list.isPlaceholderData,
    error: list.error,
    refetch: () => void list.refetch(),
    page: list.data?.page ?? 0,
    totalPages: list.data?.totalPages ?? 0,
    totalElements: list.data?.totalElements ?? 0,
    setPage,
  }
}

export type PersonnelHistoryViewModel = ReturnType<typeof usePersonnelHistoryViewModel>
