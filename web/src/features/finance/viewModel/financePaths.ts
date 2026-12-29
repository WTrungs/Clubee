export const financePath = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}/finance`

export function transactionPath(clubId: string, transactionId: string, fundId?: string | null): string {
  const base = `${financePath(clubId)}/transactions/${encodeURIComponent(transactionId)}`
  return fundId ? `${base}?fund=${encodeURIComponent(fundId)}` : base
}

export function legacyTransactionRedirect(clubId: string, pathname: string, search: string, fundId: string | null): { to: string; returnTo: string } | null {
  const params = new URLSearchParams(search)
  const transactionId = params.get('tx')
  if (!transactionId) return null
  params.delete('tx')
  const rest = params.toString()
  return { to: transactionPath(clubId, transactionId, fundId), returnTo: rest ? `${pathname}?${rest}` : pathname }
}
