export const NAV_COUNT_KEYS = ['members', 'events', 'sessions', 'tasks', 'assets', 'finance', 'recruitments', 'terms', 'myTasks'] as const

export type NavCountKey = (typeof NAV_COUNT_KEYS)[number]

export interface ClubNavCount {
  clubId: string
  total: number
}

export interface NavCounts {
  items: Record<NavCountKey, number>
  clubs: ClubNavCount[]
}
