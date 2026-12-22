const club = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}`

export const memberPath = (clubId: string, membershipId: string) => `${club(clubId)}/members/${encodeURIComponent(membershipId)}`

export const membersPath = (clubId: string) => `${club(clubId)}/members`

export const backlogPath = (clubId: string, formerMemberId: string) => `${club(clubId)}/members?tab=backlog&former=${encodeURIComponent(formerMemberId)}`

export function legacyMemberRedirect(clubId: string, search: string): { to: string; returnTo: string } | null {
  const params = new URLSearchParams(search)
  const membershipId = params.get('member')
  if (!membershipId) return null
  params.delete('member')
  const rest = params.toString()
  return { to: memberPath(clubId, membershipId), returnTo: rest ? `${membersPath(clubId)}?${rest}` : membersPath(clubId) }
}
