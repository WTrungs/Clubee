import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { ApiError, getErrorMessage } from '@/api/apiError'
import { sessionQueryKey } from '@/api/queryClient'
import { accountRepository } from '../model/accountRepository'
import { useSession } from './useSession'

export type VerifyEmailState = 'missing' | 'ready' | 'done' | 'notFound' | 'used' | 'expired' | 'emailTaken'

export function verifyEmailState({ token, done, error }: { token: string; done: boolean; error: unknown }): VerifyEmailState {
  if (done) return 'done'
  if (token === '') return 'missing'
  if (error instanceof ApiError) {
    if (error.code === 'VERIFICATION_LINK_NOT_FOUND') return 'notFound'
    if (error.code === 'VERIFICATION_LINK_USED') return 'used'
    if (error.code === 'VERIFICATION_LINK_EXPIRED') return 'expired'
    if (error.code === 'EMAIL_TAKEN') return 'emailTaken'
  }
  return 'ready'
}

export function useVerifyEmailViewModel() {
  const [searchParams] = useQueryParams()
  const token = (searchParams.get('token') ?? '').trim()
  const queryClient = useQueryClient()
  const session = useSession()
  const mutation = useMutation({
    mutationFn: () => accountRepository.completeEmailVerification(token),
    meta: { silentError: true, authRequest: true },
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: sessionQueryKey }),
  })
  const state = verifyEmailState({ token, done: mutation.isSuccess, error: mutation.error })

  return {
    state,
    signedIn: Boolean(session.data),
    submit: () => mutation.mutate(),
    pending: mutation.isPending || session.isPending,
    errorMessage: state === 'ready' && mutation.error ? getErrorMessage(mutation.error) : null,
  }
}
