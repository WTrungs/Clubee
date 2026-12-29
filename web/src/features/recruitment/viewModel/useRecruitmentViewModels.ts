import { zodResolver } from '@hookform/resolvers/zod'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useFieldArray, useForm, type Path } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { toast } from 'sonner'
import { ApiError, getErrorMessage, isConflict, isForbidden } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { orgRepository } from '@/features/org/model/orgRepository'
import { roleQueryKeys } from '@/features/org/viewModel/roleQueryKeys'
import { clubQueryKeys } from '@/features/club/viewModel/useClubDetail'
import { sessionQueryKey } from '@/api/queryClient'
import { orgQueryKeys } from '@/features/org/viewModel/orgQueryKeys'
import { recruitmentRepository } from '../model/recruitmentRepository'
import type { RecruitmentDetail, UpdateRecruitmentRequest } from '../model/recruitmentTypes'
import { recruitmentFieldPath, recruitmentFormSchema, toRecruitmentFormValues, toRecruitmentRequest, type RecruitmentFormValues } from './recruitmentFormSchema'
import { recruitmentQueryKeys } from './recruitmentQueryKeys'

export const recruitmentPath = (clubId: string, recruitmentId: string) => `/clubs/${encodeURIComponent(clubId)}/recruitments/${encodeURIComponent(recruitmentId)}`

/** FR-REC-01: danh sách đợt tuyển của CLB cho người có quyền Quản lý thành viên. */
export function useRecruitmentsViewModel() {
  const { clubId, club } = useCurrentClub()
  const [page, setPage] = useState(0)
  const [formOpen, setFormOpen] = useState(false)
  // Giám khảo cũng mở được danh sách, chỉ thấy đợt mình chấm (FR-REC-06).
  const canView = club.allowedActions.includes('MANAGE_RECRUITMENT') || club.allowedActions.includes('VIEW_JUDGING')
  const list = useQuery({
    queryKey: recruitmentQueryKeys.list(clubId, page),
    queryFn: () => recruitmentRepository.list(clubId, page),
    enabled: canView,
    placeholderData: keepPreviousData,
  })
  return {
    clubId,
    clubName: club.name,
    canView,
    /** ST-CLB: CLB tạm ngừng không mở đợt tuyển mới. */
    canCreate: club.allowedActions.includes('CREATE_RECRUITMENT'),
    rows: list.data?.content ?? [],
    loading: canView && list.isPending,
    error: list.error,
    refetch: () => void list.refetch(),
    page: list.data?.page ?? 0,
    totalPages: list.data?.totalPages ?? 0,
    totalElements: list.data?.totalElements ?? 0,
    pageSize: list.data?.size ?? 20,
    setPage,
    formOpen,
    openForm: () => setFormOpen(true),
    closeForm: () => setFormOpen(false),
    detailPath: (recruitmentId: string) => recruitmentPath(clubId, recruitmentId),
  }
}

/** FR-REC-01: chi tiết một đợt tuyển phía ban chủ nhiệm. */
export function useRecruitmentDetailViewModel() {
  const { clubId, club } = useCurrentClub()
  const { recruitmentId = '' } = useParams()
  const [searchParams, setSearchParams] = useQueryParams()
  const [editOpen, setEditOpen] = useState(false)
  const [closeOpen, setCloseOpen] = useState(false)
  const [closeConflicted, setCloseConflicted] = useState(false)
  const [closeReloading, setCloseReloading] = useState(false)
  const queryClient = useQueryClient()
  const closeMutation = useMutation({
    mutationFn: (reason: string) => recruitmentRepository.earlyClose(clubId, recruitmentId, detail.data!.version, reason),
    meta: { silentError: true },
    onSuccess: async () => {
      setCloseOpen(false)
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.all }),
        queryClient.invalidateQueries({ queryKey: roleQueryKeys.all }),
        queryClient.invalidateQueries({ queryKey: orgQueryKeys.all }),
        queryClient.invalidateQueries({ queryKey: clubQueryKeys.detail(clubId) }),
        queryClient.invalidateQueries({ queryKey: sessionQueryKey }),
      ])
      toast.success('Đã đóng đợt tuyển và kết thúc quyền Giám khảo.')
    },
    onError: (error) => {
      toast.error(getErrorMessage(error))
      if (isConflict(error)) setCloseConflicted(true)
    },
  })
  const detail = useQuery({ queryKey: recruitmentQueryKeys.detail(clubId, recruitmentId), queryFn: () => recruitmentRepository.get(clubId, recruitmentId) })
  const canViewApplications = detail.data?.allowedActions.includes('VIEW_APPLICATIONS') ?? false
  const boardTabs = [
    { value: 'applications', label: 'Đơn ứng tuyển', count: detail.data?.actionCount || undefined },
    { value: 'rounds', label: 'Lọc theo vòng' },
    { value: 'interviews', label: 'Ca phỏng vấn' },
    { value: 'results', label: 'Kết quả' },
  ]
  const judges = detail.data?.allowedActions.includes('JUDGE') ?? false
  const tabs = [{ value: 'info', label: 'Thông tin' }, ...(judges ? [{ value: 'judging', label: 'Chấm phiếu' }] : []), ...(canViewApplications ? boardTabs : [])]
  const tab = tabs.find((candidate) => candidate.value === searchParams.get('tab'))?.value ?? 'info'
  return {
    tabs,
    tab,
    setTab: (value: string) => setSearchParams(value === 'info' ? {} : { tab: value }, { replace: true }),
    clubId,
    clubName: club.name,
    recruitment: detail.data ?? null,
    loading: detail.isPending,
    error: detail.error,
    refetch: () => void detail.refetch(),
    canEdit: detail.data?.allowedActions.some((action) => action === 'EDIT' || action === 'ASSIGN_JUDGES') ?? false,
    canEarlyClose: detail.data?.allowedActions.includes('EARLY_CLOSE') ?? false,
    closeOpen,
    setCloseOpen: (open: boolean) => { setCloseOpen(open); if (!open) setCloseConflicted(false) },
    closePending: closeMutation.isPending || closeReloading,
    closeConflicted,
    reloadClose: async () => {
      if (closeReloading) return
      setCloseReloading(true)
      try {
        const latest = await detail.refetch({ throwOnError: true })
        if (latest.data?.allowedActions.includes('EARLY_CLOSE')) setCloseConflicted(false)
        else toast.error('Đợt tuyển không còn đủ điều kiện đóng sớm.')
      } catch (error) { toast.error(getErrorMessage(error)) }
      finally { setCloseReloading(false) }
    },
    earlyClose: (reason: string) => { if (!closeConflicted && !closeMutation.isPending && !closeReloading) closeMutation.mutate(reason) },
    editOpen,
    openEdit: () => setEditOpen(true),
    closeEdit: () => setEditOpen(false),
  }
}

/** FR-REC-01: mở hoặc sửa đợt tuyển; sau giờ mở chỉ gửi phần còn sửa được (tên, mô tả, giờ đóng, chỉ tiêu, giám khảo). */
export function useRecruitmentFormViewModel(initialEditing: RecruitmentDetail | null, onDone: () => void) {
  const [editing, setEditing] = useState(initialEditing)
  const [conflicted, setConflicted] = useState(false)
  const [reloading, setReloading] = useState(false)
  const { clubId, club } = useCurrentClub()
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const locked = editing?.structureLocked ?? false
  const metadataReadOnly = editing !== null && !editing.allowedActions.includes('EDIT')
  const canAssignJudges = editing ? editing.allowedActions.includes('ASSIGN_JUDGES') : club.allowedActions.includes('ASSIGN_RECRUITMENT_JUDGES')
  const form = useForm<RecruitmentFormValues>({ resolver: zodResolver(recruitmentFormSchema), defaultValues: toRecruitmentFormValues(editing) })
  const quotas = useFieldArray({ control: form.control, name: 'quotas' })
  const rounds = useFieldArray({ control: form.control, name: 'rounds' })
  const questions = useFieldArray({ control: form.control, name: 'questions' })
  const criteria = useFieldArray({ control: form.control, name: 'criteria' })
  const departments = useQuery({ queryKey: orgQueryKeys.departments(clubId, 'ACTIVE'), queryFn: () => orgRepository.departments(clubId, 'ACTIVE') })
  const judges = useQuery({ queryKey: recruitmentQueryKeys.judges(clubId), queryFn: () => recruitmentRepository.judgeCandidates(clubId), enabled: canAssignJudges })
  const [fieldErrorsApplied, setFieldErrorsApplied] = useState(false)

  const refresh = () => queryClient.invalidateQueries({ queryKey: recruitmentQueryKeys.all })
  const mutation = useMutation({
    mutationFn: (values: RecruitmentFormValues) => {
      const request = toRecruitmentRequest(values)
      if (!editing) return recruitmentRepository.create(clubId, request)
      if (metadataReadOnly) return recruitmentRepository.update(clubId, editing.id, { judgeIds: request.judgeIds, version: editing.version })
      const update: UpdateRecruitmentRequest = locked
        ? { name: request.name, description: request.description, closesAt: request.closesAt, quotas: request.quotas, judgeIds: request.judgeIds, version: editing.version }
        : { ...request, version: editing.version }
      // Đã có phiếu chấm thì bộ tiêu chí khóa nên không gửi lại.
      if (!editing.criteriaLocked) update.criteria = request.criteria
      return recruitmentRepository.update(clubId, editing.id, update)
    },
    meta: { silentError: true },
    onMutate: () => setFieldErrorsApplied(false),
    onSuccess: async (saved) => {
      await refresh()
      await Promise.all([queryClient.invalidateQueries({ queryKey: roleQueryKeys.all }), queryClient.invalidateQueries({ queryKey: orgQueryKeys.all }), queryClient.invalidateQueries({ queryKey: clubQueryKeys.detail(clubId) }), queryClient.invalidateQueries({ queryKey: sessionQueryKey })])
      toast.success(editing ? `Đã lưu ${saved.name}.` : `Đã mở đợt tuyển ${saved.name}.`)
      onDone()
      if (!editing) void navigate(recruitmentPath(clubId, saved.id))
    },
    onError: (error) => {
      if (isConflict(error)) {
        setConflicted(true)
        toast.error('Dữ liệu đã thay đổi. Bản nháp của bạn vẫn được giữ; tải lại để lấy phiên bản mới nhất.')
        return
      }
      if (isForbidden(error) || (error instanceof ApiError && error.status === 422)) {
        toast.error(getErrorMessage(error))
        void refresh()
        onDone()
        return
      }
      if (!(error instanceof ApiError)) return
      for (const fieldError of error.fieldErrors) form.setError(recruitmentFieldPath(fieldError.field) as Path<RecruitmentFormValues>, { type: 'server', message: fieldError.message })
      setFieldErrorsApplied(error.fieldErrors.length > 0)
    },
  })

  const reloadCurrent = async () => {
    if (!editing || reloading) return
    setReloading(true)
    try {
      const latest = await queryClient.fetchQuery({
        queryKey: recruitmentQueryKeys.detail(clubId, editing.id),
        queryFn: () => recruitmentRepository.get(clubId, editing.id),
        staleTime: 0,
      })
      form.reset(toRecruitmentFormValues(latest))
      setEditing(latest)
      setConflicted(false)
      mutation.reset()
    } catch (error) {
      toast.error(getErrorMessage(error))
    } finally {
      setReloading(false)
    }
  }

  const error = mutation.error
  return {
    form,
    editing: editing !== null,
    locked,
    metadataReadOnly,
    canAssignJudges,
    criteriaLocked: editing?.criteriaLocked ?? false,
    quotas,
    rounds,
    questions,
    criteria,
    // Ban, giám khảo đã lưu mà nay không còn hợp lệ vẫn hiện (kèm ghi chú) để bỏ được.
    departmentOptions: [
      ...(departments.data ?? []).map((department) => ({ id: department.id, name: department.name })),
      ...(editing?.quotas ?? [])
        .filter((quota) => departments.data !== undefined && !departments.data.some((department) => department.id === quota.departmentId))
        .map((quota) => ({ id: quota.departmentId, name: `${quota.departmentName} (đã đóng)` })),
    ],
    judgeOptions: [
      ...(judges.data ?? []).map((candidate) => ({ ...candidate, note: null as string | null })),
      ...(editing?.judges ?? [])
        .filter((judge) => (!canAssignJudges || judges.data !== undefined) && !judges.data?.some((candidate) => candidate.id === judge.id))
        .map((judge) => ({ id: judge.id, fullName: judge.fullName, departmentName: null, note: canAssignJudges ? 'Không còn là thành viên Chính thức' : null })),
    ],
    optionsError: departments.error ?? judges.error,
    submit: form.handleSubmit((values) => { if (!conflicted && !mutation.isPending && !reloading) mutation.mutate(values) }),
    conflicted,
    reloadCurrent,
    pending: mutation.isPending || reloading,
    errorMessage: error && !(fieldErrorsApplied && error instanceof ApiError) ? getErrorMessage(error) : null,
  }
}

export type RecruitmentFormViewModel = ReturnType<typeof useRecruitmentFormViewModel>
