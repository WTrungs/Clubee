export const contributionQueryKeys = {
  all: (clubId: string) => ['contributions', clubId] as const,
  rules: (clubId: string) => ['contributions', clubId, 'rules'] as const,
}
