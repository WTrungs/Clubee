import { parseVnDate } from '@/shared/format/formatDate'
import type { PeriodKind, PeriodOption, PeriodQuery, ReportPeriods } from '../model/reportTypes'

const MAX_CUSTOM_YEARS = 5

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

/** Cùng ngày của 5 năm sau; 29/02 lùi về 28/02 khi năm đó không nhuận, giống cách máy chủ tính. */
function latestEndOf(from: string): string {
  const year = Number(from.slice(0, 4)) + MAX_CUSTOM_YEARS
  return `${year}${from.endsWith('-02-29') ? '-02-28' : from.slice(4)}`
}

export function parseCustomPeriod(fromText: string, toText: string): CustomPeriod | null {
  const from = parseVnDate(fromText)
  const to = parseVnDate(toText)
  if (!from || !to || from > to || to > latestEndOf(from)) return null
  return { period: 'CUSTOM', from, to }
}
