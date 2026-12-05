export interface ScheduledLoan {
  id: string
  quantity: number
  borrowOn: string
  dueOn: string
  programId: string | null
  requestedAt: string
}

const OPEN_END = '9999-12-31'

export const heldUntil = (loan: Pick<ScheduledLoan, 'dueOn'>, today: string) => (loan.dueOn < today ? OPEN_END : loan.dueOn)

const overlaps = (loan: ScheduledLoan, from: string, to: string, today: string) => loan.borrowOn <= to && heldUntil(loan, today) >= from

export function peakUsage(loans: readonly ScheduledLoan[], from: string, to: string, today: string): number {
  const inRange = loans.filter((loan) => overlaps(loan, from, to, today))
  const days = new Set([from, ...inRange.map((loan) => loan.borrowOn).filter((day) => day > from && day <= to)])
  let peak = 0
  for (const day of days) {
    const used = inRange.filter((loan) => loan.borrowOn <= day && heldUntil(loan, today) >= day).reduce((sum, loan) => sum + loan.quantity, 0)
    peak = Math.max(peak, used)
  }
  return peak
}

export const availableBetween = (good: number, held: readonly ScheduledLoan[], from: string, to: string, today: string) => Math.max(0, good - peakUsage(held, from, to, today))

export function comparePriority(a: ScheduledLoan, b: ScheduledLoan): number {
  return Number(a.programId === null) - Number(b.programId === null) || a.borrowOn.localeCompare(b.borrowOn) || a.requestedAt.localeCompare(b.requestedAt)
}

export interface PendingPlan {
  rank: number
  total: number
  enough: boolean
  blockers: string[]
}

export function planPending(good: number, held: readonly ScheduledLoan[], pending: readonly ScheduledLoan[], today: string): Map<string, PendingPlan> {
  const ordered = pending.toSorted(comparePriority)
  const taken: ScheduledLoan[] = [...held]
  const plans = new Map<string, PendingPlan>()
  ordered.forEach((loan, index) => {
    const enough = loan.quantity <= availableBetween(good, taken, loan.borrowOn, loan.dueOn, today)
    const blockers = enough ? [] : taken.filter((other) => overlaps(other, loan.borrowOn, loan.dueOn, today)).map((other) => other.id)
    if (enough) taken.push(loan)
    plans.set(loan.id, { rank: index + 1, total: ordered.length, enough, blockers })
  })
  return plans
}

export function approvalConflicts(good: number, held: readonly ScheduledLoan[], pending: readonly ScheduledLoan[], loanId: string, today: string): string[] {
  const target = pending.find((loan) => loan.id === loanId)
  if (!target) return []
  const before = planPending(good, held, pending, today)
  const others = pending.filter((loan) => loan.id !== loanId)
  const after = planPending(good, [...held, target], others, today)
  const rankOf = (id: string) => before.get(id)?.rank ?? Number.MAX_SAFE_INTEGER
  return others
    .filter((loan) => rankOf(loan.id) < rankOf(target.id) && before.get(loan.id)?.enough === true && after.get(loan.id)?.enough === false)
    .toSorted((a, b) => rankOf(a.id) - rankOf(b.id))
    .map((loan) => loan.id)
}
