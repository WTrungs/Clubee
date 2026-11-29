import { QueryClient } from '@tanstack/react-query'
import { isUnauthorized } from './apiError'

export const sessionQueryKey = ['auth', 'me'] as const

export function createAppQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: (failureCount, error) => !isUnauthorized(error) && failureCount < 1,
        staleTime: 30_000,
      },
      mutations: {
        retry: false,
      },
    },
  })
}

/**
 * Xóa cache dữ liệu các module nghiệp vụ khi đổi tài khoản / đăng xuất,
 * nhưng KHÔNG dùng queryClient.clear() để tránh ngắt observer của `sessionQueryKey`.
 */
export function clearUserScopedQueries(queryClient: QueryClient): void {
  queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== 'auth' })
}
