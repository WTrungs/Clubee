import { zodResolver } from '@hookform/resolvers/zod'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { toast } from 'sonner'
import { z } from 'zod'
import { getErrorMessage } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { assetRepository } from '../model/assetRepository'
import type { AssetDetail, IncidentKind, IncidentResolution } from '../model/assetTypes'
import { parseQuantity } from './assetFormSchema'
import { assetQueryKeys } from './assetQueryKeys'

export const incidentFormSchema = z
  .object({
    kind: z.enum(['DAMAGED', 'LOST']),
    quantity: z.string(),
    description: z.string().trim().min(REASON_MIN, `Mô tả cần ít nhất ${REASON_MIN} ký tự.`).max(REASON_MAX, `Tối đa ${REASON_MAX} ký tự.`),
    resolution: z.string().min(1, 'Chọn hướng xử lý.'),
    resolutionNote: z.string().max(REASON_MAX, `Tối đa ${REASON_MAX} ký tự.`),
    available: z.number(),
  })
  .superRefine((values, context) => {
    const quantity = parseQuantity(values.quantity)
    if (quantity === null || quantity < 1) context.addIssue({ code: 'custom', path: ['quantity'], message: 'Số chiếc ít nhất là 1.' })
    else if (quantity > values.available) context.addIssue({ code: 'custom', path: ['quantity'], message: `Chỉ còn ${values.available} chiếc Tốt chưa cho mượn.` })
  })

export type IncidentFormValues = z.infer<typeof incidentFormSchema>

/** Tải ảnh trước rồi gửi mã ảnh kèm sự cố (ảnh lưu ở kho tệp, IF-05). */
export async function uploadPhotos(clubId: string, files: File[]): Promise<string[]> {
  const refs = await Promise.all(files.map((file) => assetRepository.uploadIncidentPhoto(clubId, file)))
  return refs.map((ref) => ref.id)
}

/** FR-AST-04: ghi hỏng, mất kèm mô tả, ảnh, hướng xử lý; chiếc Tốt chưa cho mượn chuyển sang Hỏng, Mất. */
export function useIncidentFormViewModel(asset: AssetDetail | null, open: boolean, onDone: () => void) {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const form = useForm<IncidentFormValues>({
    resolver: zodResolver(incidentFormSchema),
    defaultValues: { kind: 'DAMAGED', quantity: '1', description: '', resolution: '', resolutionNote: '', available: 0 },
  })
  const [photos, setPhotos] = useState<File[]>([])
  const [wasOpen, setWasOpen] = useState(open)
  const mutation = useMutation({
    mutationFn: async (values: IncidentFormValues) => {
      const photoIds = await uploadPhotos(clubId, photos)
      return assetRepository.recordIncident(clubId, asset?.id ?? '', {
        kind: values.kind as IncidentKind,
        quantity: parseQuantity(values.quantity) ?? 0,
        description: values.description.trim(),
        resolution: values.resolution as IncidentResolution,
        resolutionNote: values.resolutionNote.trim() || null,
        photoIds,
      })
    },
    meta: { silentError: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
      toast.success('Đã ghi sự cố.')
      onDone()
    },
    onError: (error) => {
      applyServerFieldErrors(error, form.setError, ['kind', 'quantity', 'description', 'resolution', 'resolutionNote'])
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
    },
  })
  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) {
      form.reset({ kind: 'DAMAGED', quantity: '1', description: '', resolution: '', resolutionNote: '', available: asset?.available ?? 0 })
      setPhotos([])
      mutation.reset()
    }
  }
  return {
    form,
    photos,
    setPhotos,
    submit: form.handleSubmit((values) => mutation.mutate(values)),
    pending: mutation.isPending,
    errorMessage: mutation.error ? getErrorMessage(mutation.error) : null,
  }
}

/** Sự cố của CLB hoặc của một tài sản; chỉ người quản lý tài sản xem. */
export function useAssetIncidentsViewModel(assetId: string | null, enabled: boolean) {
  const { clubId } = useCurrentClub()
  const [page, setPage] = useState(0)
  const query = { assetId: assetId ?? undefined, page }
  const list = useQuery({ queryKey: assetQueryKeys.incidents(clubId, query), queryFn: () => assetRepository.incidents(clubId, query), placeholderData: keepPreviousData, enabled })
  return {
    rows: list.data?.content ?? [],
    loading: list.isPending && enabled,
    error: list.error,
    retry: () => void list.refetch(),
    page: list.data?.page ?? 0,
    totalPages: list.data?.totalPages ?? 0,
    totalElements: list.data?.totalElements ?? 0,
    pageSize: list.data?.size ?? 20,
    setPage,
  }
}
