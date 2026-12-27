import { useMutation, useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/apiError'
import { useNavCount } from '@/features/account/viewModel/useNavCounts'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { useRefreshMemberData } from '@/features/member/viewModel/useRefreshMemberData'
import type { HandoverManagement } from '../model/handoverTypes'
import { termRepository } from '../model/termRepository'
import type { Term, TermListItem } from '../model/termTypes'
import { groupTerms, overdueHintText } from './termDisplay'
import { termQueryKeys } from './termQueryKeys'

export type TermFormState = { mode: 'create' } | { mode: 'edit'; term: Term } | null

/** Trang Nhiệm kỳ: nhiệm kỳ đang phụ trách, nhiệm kỳ Chuẩn bị kèm kế hoạch ban, các nhiệm kỳ đã qua (FR-TERM-01, 03). */
export function useTermsPageViewModel() {
  const { clubId, club } = useCurrentClub()
  const navigate = useNavigate()
  // Bắt đầu bàn giao đổi cả quyền gán chức vụ ở Cơ cấu, Thành viên và hồ sơ CLB.
  const refresh = useRefreshMemberData(clubId)
  const query = useQuery({ queryKey: termQueryKeys.list(clubId), queryFn: () => termRepository.list(clubId) })
  const handoverPendingCount = useNavCount(clubId, 'terms')
  const groups = useMemo(() => groupTerms(query.data ?? []), [query.data])
  const [termForm, setTermForm] = useState<TermFormState>(null)
  // Nhớ theo mã nhiệm kỳ, để nhiệm kỳ Chuẩn bị biến mất rồi có nhiệm kỳ khác thì sheet không tự mở lại.
  const [planTermId, setPlanTermId] = useState<string | null>(null)
  const [startOpen, setStartOpen] = useState(false)
  const [appointments, setAppointments] = useState<HandoverManagement | null>(null)
  const appointmentLoad = useMutation({
    mutationFn: (id: string) => termRepository.appointments(clubId, id),
    onSuccess: setAppointments,
    onError: (error) => toast.error(getErrorMessage(error)),
  })
  const [extendTermId, setExtendTermId] = useState<string | null>(null)
  const { current, preparing } = groups
  const currentDetail = useQuery({
    queryKey: termQueryKeys.detail(clubId, current?.id ?? ''),
    queryFn: () => termRepository.getDetail(clubId, current?.id ?? ''),
    enabled: current?.allowedActions.includes('VIEW_DETAILS') ?? false,
  })
  const preparingDetail = useQuery({
    queryKey: termQueryKeys.detail(clubId, preparing?.id ?? ''),
    queryFn: () => termRepository.getDetail(clubId, preparing?.id ?? ''),
    enabled: preparing?.allowedActions.includes('VIEW_DETAILS') ?? false,
  })
  const currentTerm = current?.allowedActions.includes('VIEW_DETAILS') ? currentDetail.data : undefined
  const preparingTerm = preparing?.allowedActions.includes('VIEW_DETAILS') ? preparingDetail.data : undefined

  const start = useMutation({
    mutationFn: ({ fromTermId, toTermId }: { fromTermId: string; toTermId: string }) => termRepository.startHandover(clubId, { fromTermId, toTermId }),
    meta: { silentError: true },
    onSuccess: async (handover) => {
      await refresh()
      setStartOpen(false)
      toast.success('Đã bắt đầu bàn giao. Hãy ghi kết quả bầu.')
      if (handover.allowedActions.includes('VIEW_HANDOVER')) {
        void navigate(`/clubs/${encodeURIComponent(clubId)}/handovers/${encodeURIComponent(handover.id)}`)
      } else {
        setAppointments(handover)
      }
    },
    onError: (error) => {
      // Phiên đã có hoặc nhiệm kỳ vừa đổi ở nơi khác: báo lý do của máy chủ rồi tải lại trang.
      toast.error(getErrorMessage(error))
      setStartOpen(false)
      void refresh()
    },
  })

  const canCreate = club.allowedActions.includes('CREATE_TERM')
  const canStartHandover = (current !== null && preparing?.allowedActions.includes('START_HANDOVER') && preparingTerm?.allowedActions.includes('START_HANDOVER')) ?? false
  const canExtend = (current?.allowedActions.includes('EXTEND') && currentTerm?.allowedActions.includes('EXTEND')) ?? false
  return {
    clubId,
    appointments,
    closeAppointments: () => setAppointments(null),
    appointmentsLoading: appointmentLoad.isPending,
    canEditAppointments: preparingTerm?.allowedActions.includes('EDIT_APPOINTMENTS') ?? false,
    openAppointments: () => { if (preparingTerm?.handoverId) appointmentLoad.mutate(preparingTerm.handoverId) },
    handoverPendingCount,
    clubName: club.name,
    loading: query.isPending,
    error: query.error,
    refetch: () => void query.refetch(),
    current,
    preparing,
    currentDetail: currentTerm ?? null,
    preparingDetail: preparingTerm ?? null,
    currentDetailLoading: currentDetail.isFetching && !currentTerm,
    preparingDetailLoading: preparingDetail.isFetching && !preparingTerm,
    currentDetailError: current?.allowedActions.includes('VIEW_DETAILS') ? currentDetail.error : null,
    preparingDetailError: preparing?.allowedActions.includes('VIEW_DETAILS') ? preparingDetail.error : null,
    refetchCurrentDetail: () => void currentDetail.refetch(),
    refetchPreparingDetail: () => void preparingDetail.refetch(),
    past: groups.past,
    canCreate,
    canEdit: (preparing?.allowedActions.includes('EDIT') && preparingTerm?.allowedActions.includes('EDIT')) ?? false,
    canStartHandover,
    canExtend,
    overdueHint: overdueHintText({ create: canCreate, startHandover: canStartHandover, extend: canExtend }),
    // Lấy nhiệm kỳ mới nhất từ chi tiết để version luôn khớp bản đang có.
    extendTerm: currentTerm && currentTerm.id === extendTermId && canExtend ? currentTerm : null,
    openExtend: () => setExtendTermId(current?.id ?? null),
    closeExtend: () => setExtendTermId(null),
    termForm,
    openCreate: () => setTermForm({ mode: 'create' }),
    openEdit: () => {
      if (preparingTerm?.allowedActions.includes('EDIT')) setTermForm({ mode: 'edit', term: preparingTerm })
    },
    closeTermForm: () => setTermForm(null),
    // Sheet kế hoạch luôn lấy nhiệm kỳ Chuẩn bị mới nhất từ chi tiết, để sau khi tải lại vẫn đúng bản đang có.
    planTerm: preparingTerm && preparingTerm.id === planTermId && preparingTerm.allowedActions.includes('EDIT') ? preparingTerm : null,
    openPlan: () => setPlanTermId(preparing?.id ?? null),
    closePlan: () => setPlanTermId(null),
    startOpen,
    openStart: () => setStartOpen(true),
    closeStart: () => setStartOpen(false),
    startPending: start.isPending,
    confirmStart: () => {
      if (current && preparing && canStartHandover) start.mutate({ fromTermId: current.id, toTermId: preparing.id })
    },
    /** FR-TERM-08: trang tra cứu nhiệm kỳ (cơ cấu, chức vụ, sự kiện, sổ quỹ). */
    detailPath: (term: TermListItem) => term.allowedActions.includes('VIEW_OVERVIEW') ? `/clubs/${encodeURIComponent(clubId)}/terms/${encodeURIComponent(term.id)}` : null,
    handoverPath: (term: TermListItem) => {
      const detail = term.id === current?.id ? currentTerm : preparingTerm
      return detail?.handoverId && term.allowedActions.includes('VIEW_HANDOVER') && detail.allowedActions.includes('VIEW_HANDOVER')
        ? `/clubs/${encodeURIComponent(clubId)}/handovers/${encodeURIComponent(detail.handoverId)}` : null
    },
  }
}
