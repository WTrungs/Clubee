const GUEST_DETAIL_PATHS = ['tasks', 'finance/transactions']

export function guestCanOpen(clubId: string, pathname: string): boolean {
  const base = `/clubs/${clubId}`
  const rest = pathname.startsWith(`${base}/`) ? pathname.slice(base.length + 1).replace(/\/$/, '') : ''
  if (rest === 'events' || rest.startsWith('events/')) return true
  return GUEST_DETAIL_PATHS.some((prefix) => rest.startsWith(`${prefix}/`) && !rest.slice(prefix.length + 1).includes('/') && rest.length > prefix.length + 1)
}
