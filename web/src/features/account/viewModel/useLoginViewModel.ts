import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { useLocation, useNavigate } from 'react-router'
import { ApiError, getErrorMessage } from '@/api/apiError'
import { demoAccounts } from '@/api/mocks/demoAccounts'
import { USE_MOCK } from '@/api/mockMode'
import { clearUserScopedQueries, sessionQueryKey } from '@/api/queryClient'
import { accountRepository } from '../model/accountRepository'
import { loginSchema, type LoginValues } from './accountSchemas'
import { resolveRedirect } from './redirect'

async function demoMailboxLink(email: string): Promise<string | null | undefined> {
  if (!USE_MOCK) return undefined
  const { latestVerificationLinkFor } = await import('@/api/mocks/mockEmailVerifications')
  return latestVerificationLinkFor(email)
}

export function useLoginViewModel() {
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const form = useForm<LoginValues>({ resolver: zodResolver(loginSchema), defaultValues: { email: '', password: '' } })

  const mutation = useMutation({
    mutationFn: accountRepository.login,
    meta: { silentError: true, authRequest: true },
    onSuccess: (user) => {
      // Xóa dữ liệu của tài khoản trước rồi mới ghi phiên mới, để trang sau không thấy cache cũ.
      clearUserScopedQueries(queryClient)
      queryClient.setQueryData(sessionQueryKey, user)
      void navigate(resolveRedirect(location.state, user.accountType), { replace: true })
    },
  })

  const resend = useMutation({
    mutationFn: async (email: string) => {
      await accountRepository.requestEmailVerification(email)
      return { demoLink: await demoMailboxLink(email) }
    },
    meta: { silentError: true, authRequest: true },
  })
  const unverified = mutation.error instanceof ApiError && mutation.error.code === 'EMAIL_NOT_VERIFIED'

  return {
    form,
    submit: form.handleSubmit((values) => {
      resend.reset()
      mutation.mutate(values)
    }),
    verification: unverified
      ? {
          send: () => resend.mutate(mutation.variables?.email ?? ''),
          pending: resend.isPending,
          sent: resend.isSuccess,
          errorMessage: resend.error ? getErrorMessage(resend.error) : null,
          demoLink: resend.data?.demoLink,
        }
      : null,
    pending: mutation.isPending,
    errorMessage: mutation.error ? getErrorMessage(mutation.error) : null,
    demoAccounts: USE_MOCK ? demoAccounts : [],
    pickDemoAccount: (email: string) => {
      form.setValue('email', email, { shouldValidate: true })
      form.setFocus('password')
    },
  }
}
