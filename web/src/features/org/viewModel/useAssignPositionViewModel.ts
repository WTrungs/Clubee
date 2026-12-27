import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { toast } from 'sonner'
import { ApiError, getErrorMessage, isConflict } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { useRefreshMemberData } from '@/features/member/viewModel/useRefreshMemberData'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { formatDate, parseVnDate } from '@/shared/format/formatDate'
import { orgRepository } from '../model/orgRepository'
import type { AssignableRoleOption } from '../model/orgTypes'
import { assignPositionSchema, eventPositionSchema, type AssignPositionValues } from './assignPositionSchema'
import { positionTitle } from './orgDisplay'
import { orgQueryKeys } from './orgQueryKeys'
import type { AssignPreset } from './useOrgStructureViewModel'

const SERVER_FIELDS = ['userId'] as const
const SERVER_RENAME = { role: 'roleId', roleId: 'roleId', scopeId: 'departmentId', startOn: 'startDate', endOn: 'endDate' } as const

export function useAssignableRolesViewModel() {
  const { clubId } = useCurrentClub()
  const roles = useQuery({ queryKey: orgQueryKeys.assignableRoles(clubId), queryFn: () => orgRepository.assignableRoles(clubId) })
  return {
    options: roles.data ?? null,
    loading: roles.isPending,
    errorMessage: roles.error ? getErrorMessage(roles.error) : null,
    retry: () => void roles.refetch(),
  }
}

/** FR-ORG-02: chọn chức vụ, phạm vi, người giữ (danh sách người đủ điều kiện do máy chủ trả, BR-ORG-01) và thời hạn. */
export function useAssignPositionViewModel(preset: AssignPreset, roleOptions: AssignableRoleOption[], onDone: () => void) {
  const { clubId, club } = useCurrentClub()
  const refresh = useRefreshMemberData(clubId)
  const term = club.currentTerm
  // Lấy ngày hôm nay một lần khi mở form, không gọi Date trong lúc render.
  const [openedAt] = useState(() => new Date())
  const optionOf = (roleId: string) => roleOptions.find((option) => option.roleId === roleId)
  const departmentScoped = (roleId: string) => optionOf(roleId)?.scopeType === 'DEPARTMENT'
  const eventScoped = (roleId: string) => optionOf(roleId)?.kind === 'EVENT_CUSTOM'
  const schema = assignPositionSchema(term ?? { startOn: '', endOn: '' }, departmentScoped)
  const form = useForm<AssignPositionValues>({
    resolver: (values, context, options) => zodResolver(eventScoped(values.roleId) ? eventPositionSchema : schema)(values, context, options),
    defaultValues: {
      roleId: (preset.role && roleOptions.find((option) => option.kind === preset.role)?.roleId) || '',
      departmentId: preset.departmentId ?? '',
      userId: preset.userId ?? '',
      startDate: formatDate(openedAt),
      endDate: term ? formatDate(term.endOn) : '',
    },
  })
  const [roleId, departmentId, userId] = useWatch({ control: form.control, name: ['roleId', 'departmentId', 'userId'] })
  const selected = optionOf(roleId)
  const [serverErrorsApplied, setServerErrorsApplied] = useState(false)
  const scopeId = selected ? (selected.scopeType === 'CLUB' ? clubId : departmentId) : ''

  const departments = useQuery({ queryKey: orgQueryKeys.departments(clubId, 'ACTIVE'), queryFn: () => orgRepository.departments(clubId, 'ACTIVE') })
  const candidates = useQuery({
    queryKey: orgQueryKeys.candidates(clubId, roleId, scopeId),
    queryFn: () => orgRepository.candidates(clubId, selected?.kind ?? 'CUSTOM', scopeId, roleId),
    enabled: Boolean(selected && scopeId),
  })
  const presetEligible = !preset.userId || !candidates.data || candidates.data.some((candidate) => candidate.id === preset.userId)

  // Đổi chức vụ hoặc ban thì danh sách người đủ điều kiện đổi theo, nên bỏ người đã chọn để không gửi người đang bị ẩn.
  const clearPerson = () => {
    if (!preset.userId) form.setValue('userId', '')
  }

  const mutation = useMutation({
    mutationFn: (values: AssignPositionValues) =>
      orgRepository.assign(clubId, {
        role: optionOf(values.roleId)?.kind ?? 'CUSTOM',
        roleId: values.roleId,
        scopeId: optionOf(values.roleId)?.scopeType === 'CLUB' ? clubId : values.departmentId,
        userId: values.userId,
        startOn: parseVnDate(values.startDate) ?? '',
        endOn: parseVnDate(values.endDate) ?? '',
      }),
    meta: { silentError: true },
    onSuccess: async (position) => {
      await refresh()
      toast.success(`Đã gán ${positionTitle(position)} cho ${position.holder.fullName}.`)
      onDone()
    },
    onError: (error) => {
      setServerErrorsApplied(applyServerFieldErrors(error, form.setError, SERVER_FIELDS, SERVER_RENAME))
      // Người được chọn vừa nhận chức vụ này ở nơi khác: tải lại danh sách và bỏ lựa chọn cũ.
      if (isConflict(error)) {
        clearPerson()
        void refresh()
      }
    },
  })

  const error = mutation.error
  return {
    form,
    termMissing: term === null && !eventScoped(roleId),
    termEnd: eventScoped(roleId) ? null : term?.endOn ?? null,
    eventScoped: eventScoped(roleId),
    eventScopes: selected?.scopes ?? [],
    lockedPerson: preset.userId ? { id: preset.userId, fullName: preset.userName ?? '' } : null,
    roleId,
    roleOptions,
    setRoleId: (value: string) => {
      form.setValue('roleId', value, { shouldValidate: form.formState.isSubmitted })
      if (eventScoped(value) || eventScoped(roleId)) form.setValue('departmentId', '')
      if (eventScoped(value) !== eventScoped(roleId)) form.setValue('endDate', eventScoped(value) ? '' : term ? formatDate(term.endOn) : '')
      clearPerson()
    },
    departmentId,
    setDepartmentId: (value: string) => {
      form.setValue('departmentId', value, { shouldValidate: form.formState.isSubmitted })
      clearPerson()
    },
    userId,
    setUserId: (value: string) => form.setValue('userId', value, { shouldValidate: form.formState.isSubmitted }),
    needsDepartment: selected?.scopeType === 'DEPARTMENT',
    departments: departments.data ?? [],
    candidates: candidates.data ?? [],
    candidatesLoading: candidates.isPending && candidates.fetchStatus !== 'idle',
    candidatesError: candidates.error ? getErrorMessage(candidates.error) : null,
    retryCandidates: () => void candidates.refetch(),
    /** Người mở sẵn từ hồ sơ thành viên không có trong danh sách đủ điều kiện của chức vụ, phạm vi đã chọn. */
    presetIneligible: !presetEligible,
    submit: form.handleSubmit((values) => mutation.mutate(values)),
    pending: mutation.isPending,
    errorMessage: error && !(serverErrorsApplied && error instanceof ApiError) ? getErrorMessage(error) : null,
  }
}
