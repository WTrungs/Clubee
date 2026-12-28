import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { toast } from 'sonner'
import { ApiError, getErrorMessage, isConflict } from '@/api/apiError'
import { sessionQueryKey } from '@/api/queryClient'
import { clubQueryKeys } from '@/features/club/viewModel/useClubDetail'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { permissionOf, type PermissionModule, type RoleScopeType } from '@/shared/lib/permissionCatalog'
import { ROLE_TEMPLATES, type RoleColor } from '@/shared/lib/roleTemplates'
import { roleRepository } from '../model/roleRepository'
import type { PermissionCatalog, PermissionGroupView, RoleList, RoleView } from '../model/roleTypes'
import { orgQueryKeys } from './orgQueryKeys'
import {
  changeSummary,
  disableCodes,
  enableCodes,
  groupByModule,
  groupTogglePlan,
  lockReasonOf,
  moduleState,
  startingPermissions,
  type DisablePlan,
  type EditorContext,
} from './roleEditorRules'
import { roleQueryKeys } from './roleQueryKeys'

export const LEVEL_MAX = 9
export const NAME_MAX = 50

export interface StartingOption {
  value: string
  label: string
  permissions: string[]
  scopeType: RoleScopeType | null
}

const BLANK: StartingOption = { value: 'blank', label: 'Trống', permissions: [], scopeType: null }

export function startingOptions(groups: PermissionGroupView[]): StartingOption[] {
  return [
    BLANK,
    ...ROLE_TEMPLATES.filter((template) => template.key !== 'JUDGE').map((template) => ({ value: `template:${template.key}`, label: `Role mẫu: ${template.name}`, permissions: template.permissions, scopeType: template.scopeType })),
    ...groups.map((group) => ({ value: `group:${group.id}`, label: `Nhóm quyền: ${group.name}`, permissions: group.permissions, scopeType: null })),
  ]
}

export function levelOptions(authority: number | null): number[] {
  if (authority === null) return []
  return Array.from({ length: LEVEL_MAX - authority }, (_, index) => authority + 1 + index)
}

export function useRoleEditorData() {
  const { clubId } = useCurrentClub()
  const { roleId } = useParams()
  const list = useQuery({ queryKey: roleQueryKeys.list(clubId), queryFn: () => roleRepository.roles(clubId) })
  const catalog = useQuery({ queryKey: roleQueryKeys.catalog, queryFn: () => roleRepository.catalog(), staleTime: Infinity })
  const groups = useQuery({ queryKey: roleQueryKeys.groups(clubId), queryFn: () => roleRepository.groups(clubId), enabled: list.data?.seesAll === true })
  const role = roleId ? list.data?.roles.find((candidate) => candidate.id === roleId) : undefined
  const groupsReady = list.data?.seesAll !== true || groups.isFetched
  return {
    clubId,
    roleId: roleId ?? null,
    list: list.data ?? null,
    catalog: catalog.data ?? null,
    groups: groups.data ?? [],
    groupsVisible: list.data?.seesAll === true,
    groupsLoading: groups.isFetching,
    groupsError: groups.error,
    retryGroups: () => {
      if (list.data?.seesAll === true) void groups.refetch()
    },
    role,
    ready: list.data !== undefined && catalog.data !== undefined && groupsReady,
    error: list.error ?? catalog.error,
    retry: () => {
      void list.refetch()
      void catalog.refetch()
    },
    notFound: roleId !== undefined && list.data !== undefined && role === undefined,
    cannotCreate: roleId === undefined && list.data !== undefined && !list.data.allowedActions.includes('CREATE_ROLE'),
  }
}

interface EditorInput {
  clubId: string
  list: RoleList
  catalog: PermissionCatalog
  groups: PermissionGroupView[]
  role: RoleView | undefined
}

export function useRoleEditorViewModel({ clubId, list, catalog, groups, role }: EditorInput) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [searchParams] = useQueryParams()
  const editing = role !== undefined
  const grantable = useMemo(() => new Set(list.grantable), [list.grantable])
  const options = useMemo(() => startingOptions(groups), [groups])
  const initialFrom = searchParams.get('from') ?? 'blank'
  const initialOption = options.find((option) => option.value === initialFrom) ?? BLANK
  const initialScope: RoleScopeType = role?.scopeType ?? initialOption.scopeType ?? 'CLUB'
  const authority = editing ? list.authority.edit : list.authority.create
  const levels = levelOptions(authority)

  const [name, setName] = useState(role?.name ?? '')
  const [color, setColor] = useState<RoleColor>(role?.color ?? 'blue')
  const [level, setLevel] = useState<number>(role?.level ?? levels.at(-1) ?? LEVEL_MAX)
  const [scopeType, setScopeTypeState] = useState<RoleScopeType>(initialScope)
  const [validFrom, setValidFrom] = useState(role?.validFrom ?? '')
  const [validUntil, setValidUntil] = useState(role?.validUntil ?? '')
  const [confirmPeriod, setConfirmPeriod] = useState(false)
  const [from, setFrom] = useState(initialOption.value)
  const [permissions, setPermissions] = useState<string[]>(() => role?.permissions ?? startingPermissions(initialOption.permissions, initialScope, grantable))
  const [pendingDisable, setPendingDisable] = useState<(DisablePlan & { labels: string[]; groupId?: string }) | null>(null)
  const [conflict, setConflict] = useState(false)

  const readOnly = editing && !role.allowedActions.includes('EDIT')
  const context: EditorContext = useMemo(
    () => ({ scopeType, grantable, original: new Set(role?.permissions ?? []), ownRole: role?.heldByMe ?? false, readOnly }),
    [scopeType, grantable, role, readOnly],
  )
  const enabled = useMemo(() => new Set(permissions), [permissions])
  const modules = useMemo(() => {
    const grouped = groupByModule(catalog.permissions)
    return catalog.modules.map((module) => {
      const items = grouped.get(module.key) ?? []
      const codes = items.map((permission) => permission.code)
      return {
        key: module.key,
        label: module.label,
        state: moduleState(codes, enabled),
        enabledCount: codes.filter((code) => enabled.has(code)).length,
        total: codes.length,
        permissions: items.map((permission) => ({ ...permission, enabled: enabled.has(permission.code), lock: lockReasonOf(permission.code, enabled, context) })),
      }
    })
  }, [catalog, enabled, context])

  const permissionGroups = groups.map((group) => {
    const state = moduleState(group.permissions, enabled)
    const plan = groupTogglePlan(group.permissions, state !== 'ON', enabled, context)
    return {
      id: group.id,
      name: group.name,
      state,
      enabledCount: group.permissions.filter((code) => enabled.has(code)).length,
      total: group.permissions.length,
      blocked: plan.blocked,
    }
  })

  const toggleGroup = (id: string, next: boolean) => {
    const group = groups.find((candidate) => candidate.id === id)
    if (!group || group.permissions.length === 0 || readOnly) return
    const plan = groupTogglePlan(group.permissions, next, enabled, context)
    if (plan.blocked.length > 0) return
    if (next) setPermissions(plan.next)
    else setPendingDisable({
      next: plan.next,
      cascaded: [],
      groupId: id,
      labels: plan.removed.map((code) => `${code} ${permissionOf(code)?.label ?? ''}`.trim()),
    })
  }

  const requestDisable = (codes: string[]) => {
    const plan = disableCodes(codes, enabled, context)
    if (plan.cascaded.length === 0) setPermissions(plan.next)
    else setPendingDisable({ ...plan, labels: plan.cascaded.map((code) => `${code} ${permissionOf(code)?.label ?? ''}`.trim()) })
  }

  const toggle = (code: string, next: boolean) => (next ? setPermissions(enableCodes([code], enabled, context)) : requestDisable([code]))
  const toggleModule = (key: PermissionModule, next: boolean) => {
    const codes = catalog.permissions.filter((permission) => permission.module === key).map((permission) => permission.code)
    if (next) setPermissions(enableCodes(codes, enabled, context))
    else requestDisable(codes)
  }

  const setScopeType = (value: RoleScopeType) => {
    setScopeTypeState(value)
    if (!editing) setPermissions((current) => startingPermissions(current, value, grantable))
  }

  const chooseStart = (value: string) => {
    const option = options.find((candidate) => candidate.value === value) ?? BLANK
    setFrom(option.value)
    const scope = option.scopeType ?? scopeType
    setScopeTypeState(scope)
    setPermissions(startingPermissions(option.permissions, scope, grantable))
  }

  const mutation = useMutation({
    mutationFn: () =>
      role
        ? roleRepository.updateRole(clubId, role.id, { name: name.trim(), color, level, scopeType, validFrom: validFrom || null, validUntil: validUntil || null, permissions, version: role.version })
        : roleRepository.createRole(clubId, { name: name.trim(), color, level, scopeType, validFrom: validFrom || null, validUntil: validUntil || null, permissions }),
    meta: { silentError: true },
    onSuccess: async (saved) => {
      await queryClient.invalidateQueries({ queryKey: roleQueryKeys.all })
      await queryClient.invalidateQueries({ queryKey: orgQueryKeys.all })
      await queryClient.invalidateQueries({ queryKey: clubQueryKeys.detail(clubId) })
      await queryClient.invalidateQueries({ queryKey: sessionQueryKey })
      toast.success(editing ? `Đã lưu role ${saved.name}.` : `Đã tạo role ${saved.name}.`)
      void navigate(`/clubs/${clubId}/roles?tab=roles`)
    },
    onError: (error) => {
      if (isConflict(error)) setConflict(true)
    },
  })

  const fieldError = (field: string) =>
    mutation.error instanceof ApiError ? (mutation.error.fieldErrors.filter((error) => error.field === field).map((error) => error.message).join(' ') || null) : null
  const trimmed = name.trim()
  const nameError = trimmed.length > 0 && trimmed.length < 2 ? 'Tên từ 2 đến 50 ký tự.' : fieldError('name')
  const summary = changeSummary(role?.permissions ?? [], permissions)
  const periodChanged = validFrom !== (role?.validFrom ?? '') || validUntil !== (role?.validUntil ?? '')
  const periodError = validFrom && validUntil && validUntil < validFrom ? 'Ngày kết thúc phải từ ngày bắt đầu trở đi.' : fieldError('validUntil')
  const invalidScope = permissions.some((code) => !permissionOf(code)?.scopes.includes(scopeType))
  const dirty = periodChanged || (editing && scopeType !== role.scopeType) || !editing || trimmed !== role.name || color !== role.color || level !== role.level || summary.added.length > 0 || summary.removed.length > 0

  return {
    editing,
    role: role ?? null,
    readOnly,
    ownRole: context.ownRole,
    name,
    setName,
    nameError,
    color,
    setColor,
    level,
    setLevel,
    levels: role && !levels.includes(role.level) ? [role.level, ...levels] : levels,
    levelLocked: readOnly || (editing && context.ownRole),
    authority,
    scopeType,
    setScopeType,
    scopeLocked: readOnly || (editing && (!role.scopeEditable || context.ownRole)),
    validFrom, setValidFrom, validUntil, setValidUntil, periodError,
    periodLocked: readOnly || context.ownRole || role?.periodEditable === false,
    confirmPeriod,
    cancelPeriod: () => setConfirmPeriod(false),
    confirmPeriodSave: () => { setConfirmPeriod(false); mutation.mutate() },
    from,
    startOptions: options,
    chooseStart,
    modules,
    permissionGroups,
    toggleGroup,
    enabledCount: permissions.length,
    toggle,
    toggleModule,
    pendingDisable,
    confirmDisable: () => {
      if (pendingDisable?.groupId) {
        const group = groups.find((candidate) => candidate.id === pendingDisable.groupId)
        if (group) {
          const plan = groupTogglePlan(group.permissions, false, enabled, context)
          const labels = plan.removed.map((code) => `${code} ${permissionOf(code)?.label ?? ''}`.trim())
          if (plan.blocked.length === 0 && labels.join('\n') === pendingDisable.labels.join('\n')) setPermissions(plan.next)
        }
      } else if (pendingDisable) setPermissions(pendingDisable.next)
      setPendingDisable(null)
    },
    cancelDisable: () => setPendingDisable(null),
    summary,
    dirty,
    canSave: !readOnly && !periodError && !invalidScope && dirty && trimmed.length >= 2 && trimmed.length <= NAME_MAX && levels.length > 0,
    save: () => {
      if (editing && periodChanged) setConfirmPeriod(true)
      else mutation.mutate()
    },
    pending: mutation.isPending,
    permissionsError: invalidScope ? 'Có quyền không phù hợp với phạm vi mới. Hãy tắt các quyền đó trước khi lưu.' : fieldError('permissions'),
    errorMessage: mutation.error && !isConflict(mutation.error) ? getErrorMessage(mutation.error) : null,
    conflict,
    reload: async () => {
      setConflict(false)
      mutation.reset()
      await queryClient.invalidateQueries({ queryKey: roleQueryKeys.list(clubId) })
    },
    cancel: () => void navigate(`/clubs/${clubId}/roles?tab=roles`),
  }
}

export type RoleEditorViewModel = ReturnType<typeof useRoleEditorViewModel>
