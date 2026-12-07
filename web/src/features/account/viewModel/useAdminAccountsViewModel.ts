import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { toast } from 'sonner'
import { getErrorMessage, isConflict } from '@/api/apiError'
import { useClampPage } from '@/shared/hooks/useClampPage'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { adminRepository } from '../model/adminRepository'
import type { AccountType } from '../model/accountTypes'
import type { AccountStatus, AdminAccount, AdminAccountQuery } from '../model/adminTypes'
import { adminQueryKeys } from './adminQueryKeys'

const PAGE_SIZE = 20

export type AdminAccountDialog = { account: AdminAccount; mode: 'LOCK' | 'UNLOCK' | 'SEND_PASSWORD_RESET' }

/** FR-ACC-09: danh sách mọi tài khoản, xem chi tiết, khóa, mở khóa hoặc gửi lại liên kết đặt mật khẩu; 409 thì báo và tải lại. */
export function useAdminAccountsViewModel() {
  const queryClient = useQueryClient()
  const [keyword, setKeyword] = useState('')
  const debouncedKeyword = useDebouncedValue(keyword.trim(), 300)
  const [status, setStatus] = useState<AccountStatus | ''>('')
  const [type, setType] = useState<AccountType | ''>('')
  const [page, setPage] = useState(0)
  const [searchParams, setSearchParams] = useQueryParams()
  const openedId = searchParams.get('account')
  const setOpenedId = (next: string | null) =>
    setSearchParams(
      (current) => {
        const params = new URLSearchParams(current)
        if (next) params.set('account', next)
        else params.delete('account')
        return params
      },
      { replace: true },
    )
  const [dialog, setDialog] = useState<AdminAccountDialog | null>(null)
  // Hộp thoại vừa đóng vẫn cần chữ cũ trong lúc chạy hiệu ứng đóng.
  const [shownDialog, setShownDialog] = useState<AdminAccountDialog | null>(null)
  const [conflict, setConflict] = useState(false)
  const query: AdminAccountQuery = { q: debouncedKeyword, status, type, page, size: PAGE_SIZE }

  const accounts = useQuery({
    queryKey: adminQueryKeys.accounts(query),
    queryFn: () => adminRepository.accounts(query),
    placeholderData: keepPreviousData,
  })
  const detail = useQuery({
    queryKey: adminQueryKeys.account(openedId ?? ''),
    queryFn: () => adminRepository.account(openedId ?? ''),
    enabled: openedId !== null,
  })
  useClampPage(page, accounts.data?.totalPages, setPage)
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: adminQueryKeys.accountLists }),
      queryClient.invalidateQueries({ queryKey: adminQueryKeys.accountDetails }),
      queryClient.invalidateQueries({ queryKey: adminQueryKeys.metrics }),
    ])
  const resetPage = <T,>(setter: (value: T) => void) => (value: T) => {
    setter(value)
    setPage(0)
  }

  const onError = (error: unknown) => {
    setDialog(null)
    if (isConflict(error)) setConflict(true)
    else toast.error(getErrorMessage(error))
    void refresh()
  }

  const transition = useMutation({
    mutationFn: ({ account, action, reason }: { account: AdminAccount; action: 'LOCK' | 'UNLOCK'; reason: string }) =>
      adminRepository.transition(account.id, { action, reason, version: account.version }),
    meta: { silentError: true },
    onSuccess: async (saved, { action }) => {
      setDialog(null)
      await refresh()
      toast.success(action === 'LOCK' ? `Đã khóa tài khoản ${saved.email}.` : `Đã mở khóa tài khoản ${saved.email}.`)
    },
    onError,
  })

  const sendReset = useMutation({
    mutationFn: (account: AdminAccount) => adminRepository.sendPasswordReset(account.id),
    meta: { silentError: true },
    onSuccess: (_, account) => {
      setDialog(null)
      toast.success(`Đã gửi liên kết đặt mật khẩu tới ${account.email}.`)
    },
    onError,
  })

  const pending = transition.isPending || sendReset.isPending
  return {
    keyword,
    setKeyword: resetPage(setKeyword),
    status,
    setStatus: resetPage(setStatus),
    type,
    setType: resetPage(setType),
    clearFilters: () => {
      setStatus('')
      setType('')
      setPage(0)
    },
    accounts: accounts.data?.content ?? [],
    loading: accounts.isPending,
    refreshing: accounts.isPlaceholderData,
    error: accounts.error,
    refetch: () => void accounts.refetch(),
    page: accounts.data?.page ?? 0,
    totalPages: accounts.data?.totalPages ?? 0,
    totalElements: accounts.data?.totalElements ?? 0,
    setPage,
    openedId,
    openDetail: (account: AdminAccount) => setOpenedId(account.id),
    closeDetail: () => setOpenedId(null),
    detail: detail.data ?? null,
    detailLoading: openedId !== null && detail.isPending,
    detailError: openedId !== null ? detail.error : null,
    retryDetail: () => void detail.refetch(),
    dialog,
    shownDialog,
    openDialog: (account: AdminAccount, mode: AdminAccountDialog['mode']) => {
      if (pending) return
      setDialog({ account, mode })
      setShownDialog({ account, mode })
    },
    closeDialog: () => {
      if (!pending) setDialog(null)
    },
    confirmTransition: (reason: string) => {
      if (dialog && dialog.mode !== 'SEND_PASSWORD_RESET') transition.mutate({ account: dialog.account, action: dialog.mode, reason })
    },
    confirmReset: () => {
      if (dialog?.mode === 'SEND_PASSWORD_RESET') sendReset.mutate(dialog.account)
    },
    pending,
    conflict,
    reloadAfterConflict: () => {
      setConflict(false)
      void refresh()
    },
  }
}

export type AdminAccountsViewModel = ReturnType<typeof useAdminAccountsViewModel>
