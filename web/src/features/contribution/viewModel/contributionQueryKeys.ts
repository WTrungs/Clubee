export const contributionQueryKeys = {
  all: (clubId: string) => ['contributions', clubId] as const,
  rules: (clubId: string) => ['contributions', clubId, 'rules'] as const,
  leaderboard: (clubId: string, period: object) => ['contributions', clubId, 'leaderboard', period] as const,
  periods: (clubId: string) => ['contributions', clubId, 'periods'] as const,
  mine: (clubId: string, period: object) => ['contributions', clubId, 'mine', period] as const,
  members: (clubId: string, query: object) => ['contributions', clubId, 'members', query] as const,
  member: (clubId: string, userId: string, period: object) => ['contributions', clubId, 'member', userId, period] as const,
}
