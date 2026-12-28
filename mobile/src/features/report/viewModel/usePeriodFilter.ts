import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { formatDate, toVnDateKey } from '@/shared/format/formatDate'
import { reportRepository } from '../model/reportRepository'
import type { PeriodKind, PeriodQuery } from '../model/reportTypes'
import { parseCustomPeriod, periodOptionsOf, resolvePeriodOption, type CustomPeriod } from './periodFilter'

const DEFAULT_KIND: PeriodKind = 'MONTH'

export function usePeriodFilter(clubId: string, onChange: () => void) {
  const { user } = useSession()
  const [kind, setKind] = useState<PeriodKind>(DEFAULT_KIND)
  const [key, setKey] = useState<string | null>(null)
  const [custom, setCustom] = useState<CustomPeriod | null>(null)
  const [fromText, setFromText] = useState('')
  const [toText, setToText] = useState('')
  const [error, setError] = useState<string | null>(null)

  const periods = useQuery({
    queryKey: ['member', 'report', 'periods', user?.id, clubId],
    queryFn: () => reportRepository.periods(clubId),
    enabled: Boolean(clubId && user),
  })

  const currentMonth = toVnDateKey(new Date()).slice(0, 7)
  const options = periodOptionsOf(periods.data, kind)
  const option = resolvePeriodOption(options, key, currentMonth)
  const defaultOption = resolvePeriodOption(periodOptionsOf(periods.data, DEFAULT_KIND), null, currentMonth)

  const period: PeriodQuery | null = kind === 'CUSTOM' ? custom : option && { period: option.kind, key: option.key }
  const label = kind === 'CUSTOM' ? custom && `${formatDate(custom.from)} – ${formatDate(custom.to)}` : (option?.label ?? null)

  const selectKind = (next: PeriodKind) => {
    setKind(next)
    setKey(null)
    setCustom(null)
    setError(null)
    onChange()
  }

  return {
    kind,
    period,
    label,
    options,
    fromText,
    toText,
    error,
    loading: periods.isPending,
    loadError: periods.error,
    isDefault: kind === DEFAULT_KIND && option?.key === defaultOption?.key,
    retry: () => void periods.refetch(),
    setFromText,
    setToText,
    selectKind,
    selectKey: (next: string) => {
      setKey(next)
      onChange()
    },
    applyCustom: () => {
      const next = parseCustomPeriod(fromText, toText)
      setCustom(next)
      setError(next ? null : 'Nhập ngày hợp lệ, từ ngày không sau đến ngày, tối đa 5 năm.')
      onChange()
    },
    reset: () => {
      selectKind(DEFAULT_KIND)
      setFromText('')
      setToText('')
    },
  }
}

export type PeriodFilter = ReturnType<typeof usePeriodFilter>
