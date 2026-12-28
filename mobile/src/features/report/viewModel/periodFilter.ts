import { parseVnDate } from '@/shared/format/formatDate'
import type { PeriodKind, PeriodOption, PeriodQuery, ReportPeriods } from '../model/reportTypes'

const MAX_CUSTOM_RANGE_MS = 5 * 366 * 86_400_000

export interface CustomPeriod extends PeriodQuery {
  period: 'CUSTOM'
  from: string
  to: string
}

export function periodOptionsOf(periods: ReportPeriods | undefined, kind: PeriodKind): PeriodOption[] {
  if (!periods) return []
  if (kind === 'MONTH') return periods.months
  if (kind === 'SEMESTER') return periods.semesters
  if (kind === 'TERM') return periods.terms
  return []
}

export function resolvePeriodOption(options: PeriodOption[], key: string | null, currentMonth: string): PeriodOption | null {
  return options.find((option) => option.key === key) ?? options.find((option) => option.key === currentMonth) ?? options[0] ?? null
}

export function parseCustomPeriod(fromText: string, toText: string): CustomPeriod | null {
  const from = parseVnDate(fromText)
  const to = parseVnDate(toText)
  if (!from || !to || from > to || Date.parse(to) - Date.parse(from) > MAX_CUSTOM_RANGE_MS) return null
  return { period: 'CUSTOM', from, to }
}
