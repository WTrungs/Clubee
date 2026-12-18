import type { AdminAccountQuery, AdminClubQuery } from '../model/adminTypes'

export const adminQueryKeys = {
  all: ['admin'] as const,
  metrics: ['admin', 'metrics'] as const,
  accountLists: ['admin', 'accounts'] as const,
  accounts: (query: AdminAccountQuery) => ['admin', 'accounts', query] as const,
  accountDetails: ['admin', 'account'] as const,
  account: (userId: string) => ['admin', 'account', userId] as const,
  clubs: (query: AdminClubQuery) => ['admin', 'clubs', query] as const,
}
