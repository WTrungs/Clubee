import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type { AccountTransitionRequest, AdminAccount, AdminAccountDetail, AdminAccountQuery, AdminClub, AdminClubQuery, AdminMetrics } from './adminTypes'

const account = (userId: string) => `/admin/accounts/${encodeURIComponent(userId)}`

/** FR-ACC-09: chỉ tài khoản Admin gọi được (máy chủ trả 403 `ADMIN_ONLY` với tài khoản thường). */
export const adminRepository = {
  metrics: () => httpClient.get<AdminMetrics>('/admin/metrics'),
  accounts: (query: AdminAccountQuery) =>
    httpClient.get<Page<AdminAccount>>('/admin/accounts', { query: { q: query.q || undefined, status: query.status || undefined, type: query.type || undefined, page: query.page, size: query.size } }),
  account: (userId: string) => httpClient.get<AdminAccountDetail>(account(userId)),
  clubs: (query: AdminClubQuery) => httpClient.get<Page<AdminClub>>('/admin/clubs', { query: { q: query.q || undefined, status: query.status || undefined, page: query.page, size: query.size } }),
  transition: (userId: string, request: AccountTransitionRequest) => httpClient.post<AdminAccount>(`${account(userId)}/transitions`, request),
  sendPasswordReset: (userId: string) => httpClient.post<void>(`${account(userId)}/password-reset-links`),
}
