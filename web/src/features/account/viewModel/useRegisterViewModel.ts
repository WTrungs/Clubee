import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/mockMode'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { accountRepository } from '../model/accountRepository'
import { registerSchema, type RegisterValues } from './accountSchemas'
import { classesOf, useFaculties } from './useSchoolDirectory'

const SERVER_FIELDS = ['fullName', 'email', 'studentId', 'facultyId', 'className', 'password'] as const

async function demoMailboxLink(email: string): Promise<string | null | undefined> {
  if (!USE_MOCK) return undefined
  const { latestVerificationLinkFor } = await import('@/api/mocks/mockEmailVerifications')
  return latestVerificationLinkFor(email)
}

export function useRegisterViewModel() {
  const school = useFaculties()
  const form = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { fullName: '', email: '', studentId: '', facultyId: '', className: '', password: '', confirmPassword: '' },
  })
  const [fieldErrorsApplied, setFieldErrorsApplied] = useState(false)

  const mutation = useMutation({
    mutationFn: async (values: RegisterValues) => {
      const receipt = await accountRepository.register({
        fullName: values.fullName,
        email: values.email,
        password: values.password,
        studentId: values.studentId.trim(),
        facultyId: values.facultyId,
        className: values.className,
      })
      return { ...receipt, demoLink: await demoMailboxLink(receipt.email) }
    },
    meta: { silentError: true, authRequest: true },
    onMutate: () => setFieldErrorsApplied(false),
    onError: (error) => {
      setFieldErrorsApplied(applyServerFieldErrors(error, form.setError, SERVER_FIELDS))
    },
  })

  return {
    form,
    faculties: school.faculties,
    facultiesLoading: school.loading,
    facultiesError: school.error,
    retryFaculties: school.refetch,
    classesOf: (facultyId: string) => classesOf(school.faculties, facultyId),
    submit: form.handleSubmit((values) => mutation.mutate(values)),
    pending: mutation.isPending,
    /** Lỗi chung; lỗi đã gắn được vào ô nào (ví dụ email trùng) thì không lặp lại ở đây. */
    errorMessage: mutation.error && !fieldErrorsApplied ? getErrorMessage(mutation.error) : null,
    /** FR-ACC-01: tài khoản ở Chờ xác thực cho đến khi bấm liên kết trong email. */
    registeredEmail: mutation.data?.email ?? null,
    demoVerificationLink: mutation.data?.demoLink,
  }
}
