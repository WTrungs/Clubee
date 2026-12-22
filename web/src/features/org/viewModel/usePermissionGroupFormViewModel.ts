import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { toast } from 'sonner'
import { ApiError, getErrorMessage, isConflict } from '@/api/apiError'
import { PERMISSION_CODES } from '@/shared/lib/permissionCatalog'
import { roleRepository } from '../model/roleRepository'
import type { PermissionCatalog, PermissionGroupView } from '../model/roleTypes'
import { groupByModule, matchesPermission } from './roleEditorRules'
import { roleQueryKeys } from './roleQueryKeys'

export function usePermissionGroupFormViewModel(clubId: string, group: PermissionGroupView | null, grantable: readonly string[], catalog: PermissionCatalog, onDone: () => void) {
  const queryClient = useQueryClient()
  const usable = useMemo(() => new Set(grantable), [grantable])
  const [name, setName] = useState(group?.name ?? '')
  const [codes, setCodes] = useState<string[]>(group?.permissions ?? [])
  const [query, setQuery] = useState('')
  const [conflict, setConflict] = useState(false)
  const selected = useMemo(() => new Set(codes), [codes])

  const modules = useMemo(() => {
    const grouped = groupByModule(catalog.permissions.filter((permission) => matchesPermission(permission, query)))
    return catalog.modules
      .filter((module) => grouped.has(module.key))
      .map((module) => ({
        key: module.key,
        label: module.label,
        permissions: (grouped.get(module.key) ?? []).map((permission) => ({ ...permission, selected: selected.has(permission.code), locked: !usable.has(permission.code) })),
      }))
  }, [catalog, query, selected, usable])

  const mutation = useMutation({
    mutationFn: () =>
      group
        ? roleRepository.updateGroup(clubId, group.id, { name: name.trim(), permissions: codes, version: group.version })
        : roleRepository.createGroup(clubId, { name: name.trim(), permissions: codes }),
    meta: { silentError: true },
    onSuccess: async (saved) => {
      await queryClient.invalidateQueries({ queryKey: roleQueryKeys.groups(clubId) })
      toast.success(group ? `Đã lưu nhóm quyền ${saved.name}.` : `Đã tạo nhóm quyền ${saved.name}.`)
      onDone()
    },
    onError: (error) => {
      if (isConflict(error)) setConflict(true)
    },
  })

  const fieldError = (field: string) =>
    mutation.error instanceof ApiError ? (mutation.error.fieldErrors.filter((error) => error.field === field).map((error) => error.message).join(' ') || null) : null
  const trimmed = name.trim()

  return {
    editing: group !== null,
    name,
    setName,
    nameError: trimmed.length > 0 && trimmed.length < 2 ? 'Tên từ 2 đến 50 ký tự.' : fieldError('name'),
    query,
    setQuery,
    modules,
    count: codes.length,
    toggle: (code: string, next: boolean) => {
      if (!usable.has(code)) return
      setCodes((current) => (next ? PERMISSION_CODES.filter((candidate) => candidate === code || current.includes(candidate)) : current.filter((candidate) => candidate !== code)))
    },
    canSave: trimmed.length >= 2 && trimmed.length <= 50 && codes.length > 0,
    save: () => mutation.mutate(),
    pending: mutation.isPending,
    permissionsError: fieldError('permissions'),
    errorMessage: mutation.error && !isConflict(mutation.error) ? getErrorMessage(mutation.error) : null,
    conflict,
    reload: async () => {
      await queryClient.invalidateQueries({ queryKey: roleQueryKeys.groups(clubId) })
      onDone()
    },
  }
}
