import { KeyRound } from 'lucide-react'
import { groupByModule, scopeTypeLabel } from '../viewModel/roleEditorRules'
import type { PermissionDefinition, PermissionModule } from '@/shared/lib/permissionCatalog'
import { RoleBadge } from '@/shared/ui/RoleBadge'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { EffectivePermissions } from '../model/roleTypes'

interface EffectivePermissionsPanelProps {
  data: EffectivePermissions | null
  loading: boolean
  error: unknown
  onRetry: () => void
  modules: Array<{ key: PermissionModule; label: string }>
  permissions: PermissionDefinition[]
  catalogLoading: boolean
  catalogError: unknown
  onRetryCatalog: () => void
  self: boolean
}

export function EffectivePermissionsPanel({ data, loading, error, onRetry, modules, permissions, catalogLoading, catalogError, onRetryCatalog, self }: EffectivePermissionsPanelProps) {
  if (loading || catalogLoading) return <Skeleton className="h-48 rounded-2xl" />
  if (error) return <ErrorState error={error} onRetry={onRetry} />
  if (catalogError) return <ErrorState error={catalogError} onRetry={onRetryCatalog} />
  if (!data) return null
  const granted = new Map(data.permissions.map((permission) => [permission.code, permission.roleIds]))
  const roleOf = (roleId: string) => data.roles.find((role) => role.id === roleId)
  const grouped = groupByModule(permissions.filter((permission) => granted.has(permission.code)))

  return (
    <div className="space-y-4">
      <section aria-label="Role đang giữ" className="space-y-2 rounded-2xl border bg-card p-4">
        <h3 className="text-sm font-bold">{self ? 'Role bạn đang giữ' : `Role của ${data.member.fullName}`}</h3>
        {data.roles.length === 0 ? (
          <p className="text-sm text-muted-foreground">Chưa giữ role nào. Thành viên không giữ role chỉ có các quyền chung của thành viên.</p>
        ) : (
          <ul className="flex flex-wrap gap-2">
            {data.roles.map((role, index) => (
              <li key={`${role.id}-${index}`} className="flex flex-wrap items-center gap-1.5 text-sm">
                <RoleBadge color={role.color}>{role.name}</RoleBadge>
                <span className="text-muted-foreground">
                  cấp {role.level} · {role.scopeName}
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>

      {data.permissions.length === 0 ? (
        <EmptyState icon={KeyRound} title="Không có quyền nhỏ nào từ role." />
      ) : (
        <section aria-label="Quyền hiệu lực" className="space-y-3">
          <p className="text-sm text-muted-foreground">
            {data.permissions.length} quyền, là hợp quyền của các role đang giữ. Mỗi quyền ghi role nào cho quyền đó.
          </p>
          {modules
            .filter((module) => grouped.has(module.key))
            .map((module) => (
              <div key={module.key} className="rounded-2xl border bg-card">
                <h4 className="border-b px-4 py-2.5 text-sm font-bold">
                  {module.label} <span className="font-normal text-muted-foreground">({grouped.get(module.key)?.length ?? 0})</span>
                </h4>
                <ul className="divide-y">
                  {(grouped.get(module.key) ?? []).map((permission) => (
                    <li key={permission.code} className="flex flex-col gap-1.5 px-4 py-2.5 sm:flex-row sm:items-center sm:justify-between">
                      <span className="min-w-0 text-sm">
                        <span className="mr-2 font-mono text-xs text-muted-foreground">{permission.code}</span>
                        {permission.label}
                      </span>
                      <span className="flex flex-wrap gap-1">
                        {(granted.get(permission.code) ?? []).map((roleId) => {
                          const role = roleOf(roleId)
                          return role ? (
                            <RoleBadge key={roleId} color={role.color} title={`${scopeTypeLabel[role.scopeType]}`}>
                              {role.name}
                            </RoleBadge>
                          ) : null
                        })}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
        </section>
      )}
    </div>
  )
}
