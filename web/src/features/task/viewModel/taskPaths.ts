export const taskPath = (clubId: string, taskId: string) => `/clubs/${encodeURIComponent(clubId)}/tasks/${encodeURIComponent(taskId)}`

export interface LegacyRedirect {
  to: string
  returnTo: string
}

export function legacyTaskRedirect(pathname: string, search: string, routeClubId?: string): LegacyRedirect | null {
  const params = new URLSearchParams(search)
  const taskId = params.get('task')
  const clubId = routeClubId ?? params.get('taskClub')
  if (!taskId || !clubId) return null
  params.delete('task')
  params.delete('taskClub')
  const rest = params.toString()
  return { to: taskPath(clubId, taskId), returnTo: rest ? `${pathname}?${rest}` : pathname }
}
