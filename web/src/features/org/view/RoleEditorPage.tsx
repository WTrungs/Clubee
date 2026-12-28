import { ArrowLeft, Check, ChevronDown, Lock, Minus, SearchX } from 'lucide-react'
import { useId, useState } from 'react'
import { Link } from 'react-router'
import { getErrorMessage } from '@/api/apiError'
import { permissionOf, type PermissionModule, type RoleScopeType } from '@/shared/lib/permissionCatalog'
import { cn } from '@/shared/lib/cn'
import { ROLE_COLORS } from '@/shared/lib/roleTemplates'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, NativeSelect } from '@/shared/ui/Input'
import { PageHeader } from '@/shared/ui/PageHeader'
import { RoleBadge } from '@/shared/ui/RoleBadge'
import { roleColorLabel, roleDotClass } from '@/shared/ui/roleColors'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { Switch } from '@/shared/ui/Switch'
import { WarningNote } from '@/shared/ui/WarningNote'
import { lockReasonText, scopeTypeLabel, type ModuleState } from '../viewModel/roleEditorRules'
import { NAME_MAX, useRoleEditorData, useRoleEditorViewModel, type RoleEditorViewModel } from '../viewModel/useRoleEditorViewModel'

const SCOPE_TYPES: RoleScopeType[] = ['CLUB', 'DEPARTMENT', 'EVENT', 'SUBCOMMITTEE']

function ModuleToggle({ state, disabled, label, onChange }: { state: ModuleState; disabled: boolean; label: string; onChange: (next: boolean) => void }) {
  const Icon = state === 'ON' ? Check : state === 'PARTIAL' ? Minus : null
  return (
    <button
      type="button"
      role="checkbox"
      aria-checked={state === 'ON' ? true : state === 'PARTIAL' ? 'mixed' : false}
      aria-label={label}
      disabled={disabled}
      onClick={() => onChange(state !== 'ON')}
      className={cn(
        'inline-flex size-6 shrink-0 items-center justify-center rounded-md border-2 transition-colors disabled:cursor-not-allowed disabled:opacity-50 pointer-coarse:size-7',
        state === 'OFF' ? 'border-input bg-card' : 'border-primary bg-primary text-primary-foreground',
      )}
    >
      {Icon && <Icon aria-hidden className="size-4" strokeWidth={3} />}
    </button>
  )
}

const moduleStateLabel: Record<ModuleState, string> = { ON: 'Bật hết', PARTIAL: 'Một phần', OFF: 'Tắt' }

function ModuleSection({ vm, module, expanded, onExpand }: { vm: RoleEditorViewModel; module: RoleEditorViewModel['modules'][number]; expanded: boolean; onExpand: () => void }) {
  const panelId = useId()
  const allLocked = module.permissions.every((permission) => permission.lock !== null)
  return (
    <section className="rounded-2xl border bg-card">
      <div className="flex items-center gap-3 px-4 py-3">
        <ModuleToggle state={module.state} disabled={allLocked || vm.pending} label={`Bật tất cả quyền ${module.label}`} onChange={(next) => vm.toggleModule(module.key as PermissionModule, next)} />
        <button type="button" aria-expanded={expanded} aria-controls={panelId} onClick={onExpand} className="flex min-w-0 flex-1 items-center justify-between gap-2 text-left">
          <span className="min-w-0">
            <span className="block font-semibold">{module.label}</span>
            <span className="text-xs text-muted-foreground">
              {moduleStateLabel[module.state]} - {module.enabledCount}/{module.total} quyền
            </span>
          </span>
          <ChevronDown aria-hidden className={cn('size-5 shrink-0 text-muted-foreground transition-transform', expanded && 'rotate-180')} />
        </button>
      </div>
      {expanded && (
        <ul id={panelId} className="divide-y border-t">
          {module.permissions.map((permission) => {
            const switchId = `${panelId}-${permission.code}`
            return (
              <li key={permission.code} className="flex items-start justify-between gap-3 px-4 py-2.5">
                <label htmlFor={switchId} className="min-w-0 text-sm">
                  <span className="mr-1.5 font-mono text-xs text-muted-foreground">{permission.code}</span>
                  {permission.label}
                  {permission.dependsOn.length > 0 && <span className="block text-xs text-muted-foreground">Cần có: {permission.dependsOn.join(', ')}</span>}
                  {permission.lock && permission.lock !== 'READ_ONLY' && (
                    <span className="mt-0.5 flex items-start gap-1 text-xs text-status-warning">
                      <Lock aria-hidden className="mt-0.5 size-3 shrink-0" />
                      {lockReasonText(permission.lock, permissionOf(permission.code))}
                    </span>
                  )}
                </label>
                <Switch id={switchId} checked={permission.enabled} disabled={permission.lock !== null || vm.pending} onCheckedChange={(next) => vm.toggle(permission.code, next)} />
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )
}

type GroupStatus = Pick<ReturnType<typeof useRoleEditorData>, 'groupsVisible' | 'groupsLoading' | 'groupsError' | 'retryGroups'>

function Editor({ vm, clubId, groupsStatus }: { vm: RoleEditorViewModel; clubId: string; groupsStatus: GroupStatus }) {
  const [expanded, setExpanded] = useState<Set<string>>(() => new Set(vm.modules.filter((module) => module.enabledCount > 0).slice(0, 1).map((module) => module.key)))
  const toggleExpanded = (key: string) =>
    setExpanded((current) => {
      const next = new Set(current)
      if (next.has(key)) next.delete(key)
      else next.add(key)
      return next
    })
  const title = vm.editing ? `${vm.readOnly ? 'Xem' : 'Sửa'} role ${vm.role?.name ?? ''}` : 'Tạo role'

  return (
    <div className="pb-4">
      <Link to={`/clubs/${clubId}/roles?tab=roles`} className="mb-3 inline-flex items-center gap-1.5 text-sm font-semibold text-muted-foreground hover:text-foreground">
        <ArrowLeft aria-hidden className="size-4" />
        Phân quyền
      </Link>
      <PageHeader title={title} />
      <div className="space-y-4">
        <ConflictBanner show={vm.conflict} onReload={() => void vm.reload()} message="Role vừa được người khác sửa. Tải lại để xem bản mới nhất rồi sửa lại." />
        {vm.readOnly && <WarningNote>Cấp của role không thấp hơn thẩm quyền của bạn nên bạn chỉ xem được role này (BR-ACL-04).</WarningNote>}
        {!vm.readOnly && vm.ownRole && <WarningNote>Đây là role bạn đang giữ: chỉ được thêm quyền, không tắt quyền đang có và không đổi cấp (BR-ACL-07).</WarningNote>}

        <section aria-label="Thông tin role" className="grid grid-cols-1 gap-4 rounded-2xl border bg-card p-4 sm:grid-cols-2 sm:p-5">
          <FormField label="Tên role" required error={vm.nameError ?? undefined}>
            <Input value={vm.name} maxLength={NAME_MAX} disabled={vm.readOnly} onChange={(event) => vm.setName(event.target.value)} />
          </FormField>
          <FormField label="Cấp" required hint={vm.authority !== null ? `Cấp 1 cao nhất; chọn được từ cấp ${vm.authority + 1}.` : undefined}>
            <NativeSelect value={String(vm.level)} disabled={vm.levelLocked} onChange={(event) => vm.setLevel(Number(event.target.value))}>
              {vm.levels.map((level) => (
                <option key={level} value={level}>
                  Cấp {level}
                </option>
              ))}
            </NativeSelect>
          </FormField>
          <FormField label="Phạm vi" required hint={vm.scopeLocked ? 'Role mẫu hoặc role còn chức vụ hiện tại/sắp hiệu lực không đổi được phạm vi.' : 'Đối tượng cụ thể được chọn khi gán chức vụ. Đổi phạm vi không tự bỏ quyền đang chọn.'}>
            <NativeSelect value={vm.scopeType} disabled={vm.scopeLocked} onChange={(event) => vm.setScopeType(event.target.value as RoleScopeType)}>
              {(vm.scopeType === 'RECRUITMENT' ? [...SCOPE_TYPES, 'RECRUITMENT' as const] : SCOPE_TYPES).map((scope) => (
                <option key={scope} value={scope}>
                  {scopeTypeLabel[scope]}
                </option>
              ))}
            </NativeSelect>
          </FormField>
          {!vm.editing && (
            <FormField label="Bắt đầu từ" hint="Đổi điểm xuất phát sẽ thay danh sách quyền đang chọn.">
              <NativeSelect value={vm.from} onChange={(event) => vm.chooseStart(event.target.value)}>
                {vm.startOptions.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </NativeSelect>
            </FormField>
          )}
          <FormField label="Hiệu lực từ ngày" hint={vm.periodLocked && !vm.readOnly ? 'Bạn đang hoặc sắp giữ role này nên không đổi được thời hạn.' : 'Để trống nếu không giới hạn ngày bắt đầu.'}>
            <Input type="date" value={vm.validFrom} disabled={vm.periodLocked || vm.pending} onChange={(event) => vm.setValidFrom(event.target.value)} />
          </FormField>
          <FormField label="Hiệu lực đến hết ngày" error={vm.periodError ?? undefined} hint="Giới hạn quyền ngay; không thay ngày trên chức vụ đã gán.">
            <Input type="date" value={vm.validUntil} disabled={vm.periodLocked || vm.pending} onChange={(event) => vm.setValidUntil(event.target.value)} />
          </FormField>
          <fieldset className="sm:col-span-2">
            <legend className="mb-2 text-sm font-semibold">Màu</legend>
            <div className="flex flex-wrap items-center gap-2" role="radiogroup" aria-label="Màu role">
              {ROLE_COLORS.map((color) => (
                <button
                  key={color}
                  type="button"
                  role="radio"
                  aria-checked={vm.color === color}
                  aria-label={roleColorLabel[color]}
                  title={roleColorLabel[color]}
                  disabled={vm.readOnly}
                  onClick={() => vm.setColor(color)}
                  className="inline-flex size-9 items-center justify-center rounded-full disabled:cursor-not-allowed"
                >
                  <span
                    className={cn(
                      'size-6 rounded-full ring-offset-2 ring-offset-card transition-shadow',
                      roleDotClass[color],
                      vm.color === color && 'ring-2 ring-foreground',
                    )}
                  />
                </button>
              ))}
              <RoleBadge color={vm.color} className="ml-1">
                {vm.name.trim() || 'Xem trước'}
              </RoleBadge>
            </div>
          </fieldset>
        </section>

        {groupsStatus.groupsVisible && (
          <section aria-label="Nhóm quyền" className="space-y-3">
            <h2 className="text-base font-bold">Nhóm quyền</h2>
            {groupsStatus.groupsLoading && <p role="status" className="text-sm text-muted-foreground">Đang tải nhóm quyền…</p>}
            {(groupsStatus.groupsError || groupsStatus.groupsLoading) && (
              <div role={groupsStatus.groupsError ? 'alert' : undefined} className="flex flex-wrap items-center gap-2 text-sm text-destructive">
                {groupsStatus.groupsError && <span>Chưa tải được nhóm quyền. {getErrorMessage(groupsStatus.groupsError)}</span>}
                <Button size="sm" variant="outline" onClick={groupsStatus.retryGroups} disabled={groupsStatus.groupsLoading}>Thử lại</Button>
              </div>
            )}
            {!groupsStatus.groupsLoading && !groupsStatus.groupsError && vm.permissionGroups.length === 0 && (
              <p className="text-sm text-muted-foreground">CLB chưa có nhóm quyền.</p>
            )}
            <p className="text-sm text-muted-foreground">Nhóm là gói chọn nhanh. Tắt nhóm sẽ tắt cả quyền dùng chung với nhóm khác và các quyền phụ thuộc sau khi bạn xác nhận.</p>
            <ul className="divide-y rounded-2xl border bg-card">
              {vm.permissionGroups.map((group) => (
                <li key={group.id} className="flex items-start gap-3 p-4">
                  <ModuleToggle state={group.state} disabled={vm.readOnly || vm.pending || group.total === 0 || group.blocked.length > 0} label={`Nhóm quyền ${group.name}`} onChange={(next) => vm.toggleGroup(group.id, next)} />
                  <div className="min-w-0 text-sm">
                    <span className="block break-words font-semibold">{group.name}</span>
                    <span className="text-xs text-muted-foreground">{moduleStateLabel[group.state]} - {group.enabledCount}/{group.total} quyền</span>
                    {group.blocked.map(({ code, reason }) => (
                      <span key={code} className="mt-1 block break-words text-xs text-status-warning">{code} {permissionOf(code)?.label}: {lockReasonText(reason, permissionOf(code))}</span>
                    ))}
                  </div>
                </li>
              ))}
            </ul>
          </section>
        )}

        <section aria-label="Quyền của role" className="space-y-3">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <h2 className="text-base font-bold">Quyền nhỏ</h2>
            <span className="text-sm text-muted-foreground tabular-nums">Đang bật {vm.enabledCount}</span>
          </div>
          <p className="text-sm text-muted-foreground">
            Bật một quyền thì các quyền nó cần cũng bật theo; tắt một quyền thì các quyền dựa trên nó cũng tắt theo (BR-ACL-08).
          </p>
          {vm.permissionsError && <FormAlert message={vm.permissionsError} />}
          {vm.modules.map((module) => (
            <ModuleSection key={module.key} vm={vm} module={module} expanded={expanded.has(module.key)} onExpand={() => toggleExpanded(module.key)} />
          ))}
        </section>
        <FormAlert message={vm.errorMessage} />
      </div>

      {!vm.readOnly && (
        <div className="sticky bottom-0 z-10 -mx-4 mt-4 flex flex-wrap items-center justify-between gap-3 border-t bg-background/95 px-4 py-3 backdrop-blur sm:-mx-6 sm:px-6">
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {vm.editing
              ? vm.summary.added.length + vm.summary.removed.length > 0
                ? `Thêm ${vm.summary.added.length}, bỏ ${vm.summary.removed.length} quyền`
                : 'Chưa đổi quyền'
              : `${vm.enabledCount} quyền được chọn`}
          </p>
          <div className="flex gap-2">
            <Button variant="ghost" onClick={vm.cancel} disabled={vm.pending}>
              Hủy bỏ
            </Button>
            <Button onClick={vm.save} loading={vm.pending} disabled={!vm.canSave}>
              {vm.editing ? 'Lưu role' : 'Tạo role'}
            </Button>
          </div>
        </div>
      )}

      <ConfirmDialog
        open={vm.confirmPeriod}
        onOpenChange={(open) => { if (!open) vm.cancelPeriod() }}
        title="Thay đổi thời hạn role?"
        description="Thời hạn mới áp dụng ngay cho mọi người giữ role. Ngày trên chức vụ và lịch sử vẫn được giữ nguyên; nới thời hạn có thể khôi phục quyền của chức vụ chưa hết hiệu lực."
        confirmLabel="Lưu thời hạn"
        pending={vm.pending}
        onConfirm={vm.confirmPeriodSave}
      />
      <ConfirmDialog
        open={vm.pendingDisable !== null}
        onOpenChange={(open) => !open && vm.cancelDisable()}
        title={vm.pendingDisable?.groupId ? 'Tắt nhóm quyền?' : 'Tắt cả các quyền phụ thuộc?'}
        description={vm.pendingDisable?.groupId ? 'Toàn bộ quyền sau sẽ bị tắt, kể cả quyền dùng chung với nhóm khác và quyền phụ thuộc:' : 'Các quyền sau dựa trên quyền bạn vừa tắt nên cũng sẽ tắt:'}
        confirmLabel="Tắt các quyền này"
        onConfirm={vm.confirmDisable}
      >
        <ul className="list-disc space-y-1 pl-5 text-sm">
          {vm.pendingDisable?.labels.map((label) => (
            <li key={label}>{label}</li>
          ))}
        </ul>
      </ConfirmDialog>
    </div>
  )
}

export function RoleEditorPage() {
  const data = useRoleEditorData()
  if (data.error) return <ErrorState error={data.error} onRetry={data.retry} />
  if (data.notFound) {
    return (
      <EmptyState
        icon={SearchX}
        title="Không tìm thấy role, hoặc bạn không được xem role này."
        action={
          <Button asChild variant="outline">
            <Link to={`/clubs/${data.clubId}/roles`}>Về trang Phân quyền</Link>
          </Button>
        }
      />
    )
  }
  if (data.cannotCreate) {
    return (
      <EmptyState
        icon={SearchX}
        title="Bạn không có quyền tạo role ở CLB này."
        action={
          <Button asChild variant="outline">
            <Link to={`/clubs/${data.clubId}/roles`}>Về trang Phân quyền</Link>
          </Button>
        }
      />
    )
  }
  if (!data.ready || !data.list || !data.catalog) return <Skeleton className="h-96 rounded-2xl" />
  return <EditorBody data={data} />
}

function EditorBody({ data }: { data: ReturnType<typeof useRoleEditorData> }) {
  if (!data.list || !data.catalog) return null
  const key = `${data.clubId}-${data.role ? `${data.role.id}-${data.role.version}` : 'new'}`
  return <EditorWithModel key={key} clubId={data.clubId} list={data.list} catalog={data.catalog} groups={data.groups} role={data.role} groupsStatus={data} />
}

function EditorWithModel(props: Parameters<typeof useRoleEditorViewModel>[0] & { groupsStatus: GroupStatus }) {
  const vm = useRoleEditorViewModel(props)
  return <Editor vm={vm} clubId={props.clubId} groupsStatus={props.groupsStatus} />
}
