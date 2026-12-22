import { zodResolver } from '@hookform/resolvers/zod'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { toast } from 'sonner'
import { getErrorMessage, isConflict } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { assetRepository } from '../model/assetRepository'
import type { AssetCategory, AssetDetail } from '../model/assetTypes'
import { ASSET_SERVER_FIELD_RENAME, assetFormSchema, quantitiesChanged, toAssetFormValues, toAssetRequest, type AssetFormValues } from './assetFormSchema'
import { assetQueryKeys } from './assetQueryKeys'

export type AssetTab = 'catalog' | 'loans' | 'incidents'

/** Đặt hoặc bỏ một tham số trên URL, giữ các tham số khác. */
export function useUrlParam(name: string) {
  const [searchParams, setSearchParams] = useQueryParams()
  const value = searchParams.get(name)
  const set = (next: string | null) =>
    setSearchParams(
      (current) => {
        const params = new URLSearchParams(current)
        if (next) params.set(name, next)
        else params.delete(name)
        return params
      },
      { replace: true },
    )
  return [value, set] as const
}

/** FR-AST-01: danh mục tài sản; mọi thành viên xem, người có quyền Quản lý tài sản thêm, sửa. */
export function useAssetCatalogViewModel() {
  const { clubId, club } = useCurrentClub()
  const [keyword, setKeyword] = useState('')
  const [category, setCategory] = useState<AssetCategory | ''>('')
  const [page, setPage] = useState(0)
  const [openedId, setOpenedId] = useUrlParam('asset')
  const [editor, setEditor] = useState<{ open: boolean; editing: AssetDetail | null }>({ open: false, editing: null })
  const q = useDebouncedValue(keyword.trim())
  const query = { q: q || undefined, category: category || undefined, page }
  const list = useQuery({ queryKey: assetQueryKeys.list(clubId, query), queryFn: () => assetRepository.list(clubId, query), placeholderData: keepPreviousData })
  return {
    clubId,
    canManage: club.allowedActions.includes('MANAGE_ASSETS'),
    keyword,
    setKeyword: (value: string) => {
      setKeyword(value)
      setPage(0)
    },
    category,
    setCategory: (value: AssetCategory | '') => {
      setCategory(value)
      setPage(0)
    },
    filtered: q !== '' || category !== '',
    rows: list.data?.content ?? [],
    loading: list.isPending,
    error: list.error,
    retry: () => void list.refetch(),
    page: list.data?.page ?? 0,
    totalPages: list.data?.totalPages ?? 0,
    totalElements: list.data?.totalElements ?? 0,
    pageSize: list.data?.size ?? 20,
    setPage,
    openedId,
    open: (assetId: string) => setOpenedId(assetId),
    close: () => setOpenedId(null),
    editor,
    openCreate: () => setEditor({ open: true, editing: null }),
    openEdit: (asset: AssetDetail) => setEditor({ open: true, editing: asset }),
    closeEditor: () => setEditor((current) => ({ ...current, open: false })),
    afterSave: (saved: AssetDetail) => {
      setEditor((current) => ({ ...current, open: false }))
      setOpenedId(saved.id)
    },
  }
}

export function useAssetDetailViewModel(assetId: string | null) {
  const { clubId } = useCurrentClub()
  const detail = useQuery({ queryKey: assetQueryKeys.detail(clubId, assetId ?? ''), queryFn: () => assetRepository.get(clubId, assetId ?? ''), enabled: assetId !== null })
  const asset = detail.data ?? null
  return {
    asset,
    loading: detail.isPending && assetId !== null,
    error: detail.error,
    retry: () => void detail.refetch(),
    canEdit: asset?.allowedActions.includes('EDIT') ?? false,
    canBorrow: asset?.allowedActions.includes('REQUEST_LOAN') ?? false,
    canRecordIncident: asset?.allowedActions.includes('RECORD_INCIDENT') ?? false,
  }
}

const SERVER_FIELDS = ['name', 'category', 'unitValue', 'location', 'custodianId', 'note', 'good', 'damaged', 'lost', 'disposed', 'changeNote'] as const

/** Thêm hoặc sửa tài sản; đổi số chiếc theo tình trạng thì bắt buộc lý do và ghi vào lịch sử. */
export function useAssetFormViewModel(open: boolean, editing: AssetDetail | null, onSaved: (saved: AssetDetail) => void) {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const form = useForm<AssetFormValues>({ resolver: zodResolver(assetFormSchema), defaultValues: toAssetFormValues(null) })
  const [wasOpen, setWasOpen] = useState(open)
  const custodians = useQuery({ queryKey: assetQueryKeys.custodians(clubId), queryFn: () => assetRepository.custodianCandidates(clubId), enabled: open })
  const mutation = useMutation({
    mutationFn: (values: AssetFormValues) => {
      const request = toAssetRequest(values)
      return editing ? assetRepository.update(clubId, editing.id, { ...request, changeNote: values.changeNote.trim() || null, version: editing.version }) : assetRepository.create(clubId, request)
    },
    meta: { silentError: true },
    onSuccess: (saved) => {
      queryClient.setQueryData(assetQueryKeys.detail(clubId, saved.id), saved)
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
      toast.success(editing ? 'Đã lưu tài sản.' : 'Đã thêm tài sản.')
      onSaved(saved)
    },
    onError: (error) => applyServerFieldErrors(error, form.setError, SERVER_FIELDS, ASSET_SERVER_FIELD_RENAME),
  })

  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) {
      form.reset(toAssetFormValues(editing))
      mutation.reset()
    }
  }

  const values = useWatch({ control: form.control }) as AssetFormValues
  const conflict = isConflict(mutation.error)
  return {
    form,
    editing: editing !== null,
    custodians: custodians.data ?? [],
    needsChangeNote: quantitiesChanged(values),
    submit: form.handleSubmit((submitted) => mutation.mutate(submitted)),
    pending: mutation.isPending,
    conflict,
    reload: () => {
      mutation.reset()
      void queryClient.invalidateQueries({ queryKey: assetQueryKeys.all(clubId) })
      if (editing) onSaved(editing)
    },
    errorMessage: mutation.error && !conflict ? getErrorMessage(mutation.error) : null,
  }
}
