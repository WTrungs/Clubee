import { useQuery, useQueryClient } from '@tanstack/react-query'
import * as SecureStore from 'expo-secure-store'
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { isServerUnreachable } from '@/api/apiError'
import { cookieStore } from '@/api/cookieStore'
import { registerUnauthorizedHandler } from '@/api/httpClient'
import { clearUserScopedQueries, sessionQueryKey } from '@/api/queryClient'
import { accountRepository } from '@/features/account/model/accountRepository'
import type { ClubMembershipSummary, CurrentUser, StaffEventSummary } from '@/features/account/model/accountTypes'

const ACTIVE_CONTEXT_KEY = 'clubee_active_workspace'
const SESSION_REFRESH_MS = 30_000

export type ActiveWorkspace =
  | { kind: 'CLUB'; club: ClubMembershipSummary }
  | { kind: 'STAFF_EVENT'; event: StaffEventSummary }
  | null

interface SessionContextValue {
  user: CurrentUser | null
  loading: boolean
  /** Lỗi khi mở app mà không tới được máy chủ. Lúc này chưa biết phiên còn hay hết nên không được coi là đã đăng xuất. */
  connectionError: Error | null
  activeWorkspace: ActiveWorkspace
  activeClub: ClubMembershipSummary | null
  /** CLB đang đọc được dữ liệu; null khi yêu cầu gia nhập còn chờ duyệt. */
  activeClubId: string | null
  selectClub: (clubId: string) => void
  selectStaffEvent: (eventId: string) => void
  signInUser: (nextUser: CurrentUser) => void
  /** Tải lại phiên và trả về người dùng mới nhất. */
  refreshSession: () => Promise<CurrentUser | null>
  logout: () => Promise<void>
}

const SessionContext = createContext<SessionContextValue | null>(null)

/**
 * Quản lý phiên người dùng + Ngữ cảnh CLB đang làm việc (FR-ACC-06).
 * Tên CLB hiện hành luôn lấy từ đây để hiển thị cố định trên thanh đầu màn hình (IF-01).
 */
export function SessionProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [selectedKey, setSelectedKey] = useState<string | null>(null)

  const meQuery = useQuery({
    queryKey: sessionQueryKey,
    queryFn: accountRepository.getMe,
    retry: false,
    // Tư cách và chức vụ đổi từ máy người khác (được duyệt vào CLB, được gán chức), nên phải tự hỏi lại.
    refetchInterval: (query) => (query.state.data ? SESSION_REFRESH_MS : false),
  })

  const user = meQuery.data ?? null
  const unreachable = meQuery.data === undefined && isServerUnreachable(meQuery.error)
  const connectionError = unreachable && !meQuery.isFetching ? meQuery.error : null
  const loading = meQuery.isPending || (unreachable && meQuery.isFetching)

  useEffect(() => {
    void SecureStore.getItemAsync(ACTIVE_CONTEXT_KEY)
      .then((saved) => {
        if (saved) setSelectedKey(saved)
      })
      .catch(() => {})
  }, [])

  const persistKey = useCallback((key: string | null) => {
    setSelectedKey(key)
    if (key) void SecureStore.setItemAsync(ACTIVE_CONTEXT_KEY, key).catch(() => {})
    else void SecureStore.deleteItemAsync(ACTIVE_CONTEXT_KEY).catch(() => {})
  }, [])

  // Tự động dọn phiên và chuyển về màn Đăng nhập khi API trả về 401 ở chế độ Backend thật.
  useEffect(() => {
    registerUnauthorizedHandler(() => {
      persistKey(null)
      queryClient.setQueryData(sessionQueryKey, null)
      clearUserScopedQueries(queryClient)
    })
    return () => registerUnauthorizedHandler(null)
  }, [persistKey, queryClient])

  const activeWorkspace = useMemo<ActiveWorkspace>(() => {
    if (!user) return null
    if (selectedKey?.startsWith('CLUB:')) {
      const clubId = selectedKey.slice(5)
      const found = user.memberships.find((m) => m.clubId === clubId)
      if (found) return { kind: 'CLUB', club: found }
    }
    if (selectedKey?.startsWith('STAFF:')) {
      const eventId = selectedKey.slice(6)
      const found = user.staffEvents.find((e) => e.eventId === eventId)
      if (found) return { kind: 'STAFF_EVENT', event: found }
    }
    const activeMembership =
      user.memberships.find((m) => m.memberStatus === 'ACTIVE' || m.memberStatus === 'PROBATION') ??
      user.memberships.find((m) => m.memberStatus !== 'PENDING')
    if (activeMembership) return { kind: 'CLUB', club: activeMembership }
    if (user.staffEvents[0]) return { kind: 'STAFF_EVENT', event: user.staffEvents[0] }
    return user.memberships[0] ? { kind: 'CLUB', club: user.memberships[0] } : null
  }, [user, selectedKey])

  // Chưa chọn CLB nào thì giữ luôn CLB mặc định. Nếu không, tải lại phiên lúc tư cách vừa đổi
  // (ví dụ chuyển sang Tạm nghỉ) sẽ tự nhảy sang CLB khác ngay trên màn hình đang mở.
  const defaultClub = activeWorkspace?.kind === 'CLUB' ? activeWorkspace.club : null
  const defaultClubId = defaultClub && defaultClub.memberStatus !== 'PENDING' ? defaultClub.clubId : null
  useEffect(() => {
    if (selectedKey === null && defaultClubId) setSelectedKey(`CLUB:${defaultClubId}`)
  }, [selectedKey, defaultClubId])

  const selectClub = useCallback(
    (clubId: string) => {
      persistKey(`CLUB:${clubId}`)
    },
    [persistKey],
  )

  const selectStaffEvent = useCallback(
    (eventId: string) => {
      persistKey(`STAFF:${eventId}`)
    },
    [persistKey],
  )

  const signInUser = useCallback(
    (nextUser: CurrentUser) => {
      clearUserScopedQueries(queryClient)
      persistKey(null)
      queryClient.setQueryData(sessionQueryKey, nextUser)
    },
    [persistKey, queryClient],
  )

  const refreshSession = useCallback(async () => {
    await queryClient.invalidateQueries({ queryKey: sessionQueryKey })
    return queryClient.getQueryData<CurrentUser | null>(sessionQueryKey) ?? null
  }, [queryClient])

  const logout = useCallback(async () => {
    try {
      await accountRepository.logout()
    } catch {
      // Vẫn dọn phiên phía máy nếu mạng lỗi.
    }
    await cookieStore.clearSession()
    // Lượt hỏi phiên đang chạy dở mà về sau bước này sẽ đưa người vừa đăng xuất vào lại app.
    await queryClient.cancelQueries({ queryKey: sessionQueryKey })
    persistKey(null)
    queryClient.setQueryData(sessionQueryKey, null)
    clearUserScopedQueries(queryClient)
  }, [persistKey, queryClient])

  const activeClub = activeWorkspace?.kind === 'CLUB' ? activeWorkspace.club : null
  // Đang chờ duyệt thì chưa đọc được dữ liệu nào của CLB, gọi lên máy chủ chỉ nhận lỗi.
  const readableClubId = activeClub && activeClub.memberStatus !== 'PENDING' ? activeClub.clubId : null
  const activeClubId = activeWorkspace?.kind === 'STAFF_EVENT' ? activeWorkspace.event.clubId : readableClubId

  const value = useMemo<SessionContextValue>(
    () => ({
      user,
      loading,
      connectionError,
      activeWorkspace,
      activeClub,
      activeClubId,
      selectClub,
      selectStaffEvent,
      signInUser,
      refreshSession,
      logout,
    }),
    [user, loading, connectionError, activeWorkspace, activeClub, activeClubId, selectClub, selectStaffEvent, signInUser, refreshSession, logout],
  )

  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>
}

export function useSession(): SessionContextValue {
  const ctx = useContext(SessionContext)
  if (!ctx) throw new Error('useSession must be used inside SessionProvider')
  return ctx
}
