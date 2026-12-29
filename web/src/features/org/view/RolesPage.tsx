import { KeyRound, Layers, Pencil, Plus, RotateCcw, Search, Trash2, UsersRound } from 'lucide-react'
import { Link } from 'react-router'
import { PERMISSION_ACTION_LABELS } from '@/shared/lib/permissionCatalog'
import { cn } from '@/shared/lib/cn'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { FormAlert } from '@/shared/ui/FormAlert'
import { SearchInput } from '@/shared/ui/ListControls'
import { PageHeader } from '@/shared/ui/PageHeader'
import { RoleBadge } from '@/shared/ui/RoleBadge'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import { scopeTypeLabel } from '../viewModel/roleEditorRules'
import { editBoundaryIndex, groupRolesByLevel } from '../viewModel/roleTiers'
import { rolesTabLabel, useRolesViewModel, type RolesViewModel } from '../viewModel/useRolesViewModel'
import { EffectivePermissionsPanel } from './EffectivePermissionsPanel'
import { PermissionGroupSheet } from './PermissionGroupSheet'

const SCOPE_NAMES = { CLUB: 'CLB', DEPARTMENT: 'ban', EVENT: 'sự kiện', SUBCOMMITTEE: 'tiểu ban', RECRUITMENT: 'đợt tuyển' } as const

function RolesTab({ vm }: { vm: RolesViewModel }) {
  const list = vm.list
  if (!list) return null
  return (
    <div className="space-y-4">
      {vm.missingTemplates.length > 0 && (
        <div className="flex flex-col gap-3 rounded-2xl border border-dashed bg-card p-4 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-sm">
            CLB đang thiếu role mẫu: <span className="font-semibold">{vm.missingTemplates.join(', ')}</span>.
          </p>
          <Button size="sm" variant="outline" loading={vm.restoring} onClick={vm.restoreTemplates}>
            <RotateCcw aria-hidden />
            Khôi phục role mẫu
          </Button>
        </div>
      )}
      {vm.roles.length === 0 ? (
        <EmptyState icon={KeyRound} title="Chưa có role nào." />
      ) : (
        <RoleTiers vm={vm} authority={list.authority.edit} />
      )}
    </div>
  )
}

function RoleCard({ vm, role }: { vm: RolesViewModel; role: RolesViewModel['roles'][number] }) {
  const editable = role.allowedActions.includes('EDIT')
  return (
    <li className="flex flex-col gap-3 rounded-2xl border bg-card p-4 shadow-sm">
      <div className="flex flex-wrap items-center gap-2">
        <RoleBadge color={role.color}>{role.name}</RoleBadge>
        {role.templateKey && <Badge>Role mẫu</Badge>}
        {role.heldByMe && <Badge tone="info">Bạn đang giữ</Badge>}
      </div>
      <p className="text-sm text-muted-foreground">
        Phạm vi {scopeTypeLabel[role.scopeType]}, <span className="tabular-nums">{role.holderCount}</span> người giữ, <span className="tabular-nums">{role.permissions.length}</span> quyền nhỏ
      </p>
      <div className="mt-auto flex flex-wrap gap-2">
        <Button asChild size="sm" variant="outline">
          <Link to={`/clubs/${vm.clubId}/structure?tab=positions&roleId=${encodeURIComponent(role.id)}`} aria-label={`Xem người giữ role ${role.name}`}>
            <UsersRound aria-hidden />
            Xem người giữ
          </Link>
        </Button>
        <Button asChild size="sm" variant={editable ? 'primary' : 'outline'}>
          <Link to={`/clubs/${vm.clubId}/roles/${role.id}`} aria-label={`${editable ? 'Sửa' : 'Xem'} role ${role.name}`}>
            {editable ? <Pencil aria-hidden /> : <Search aria-hidden />}
            {editable ? 'Sửa' : 'Xem'}
          </Link>
        </Button>
        {role.allowedActions.includes('DELETE') && (
          <Button size="sm" variant="ghost" onClick={() => vm.requestArchiveRole(role)} aria-label={`Xóa role ${role.name}`}>
            <Trash2 aria-hidden />
            Xóa
          </Button>
        )}
      </div>
    </li>
  )
}

function RoleTiers({ vm, authority }: { vm: RolesViewModel; authority: number | null }) {
  const tiers = groupRolesByLevel(vm.roles)
  const boundary = editBoundaryIndex(tiers, authority)
  return (
    <div className="space-y-3">
      <p className="text-sm text-muted-foreground">Cấp 1 cao nhất; role cùng hàng là cùng cấp.</p>
      <div className="relative">
        <span aria-hidden className="absolute top-4 bottom-4 left-8 hidden w-px bg-border sm:block" />
        <ol aria-label="Role theo cấp" className="space-y-5">
          {tiers.map((tier, index) => (
            <li key={tier.level} aria-labelledby={`role-tier-${tier.level}`} className="relative space-y-5">
              {boundary === index && authority !== null && (
                <p className="flex items-center gap-3 bg-background text-xs font-semibold text-muted-foreground">
                  <span aria-hidden className="h-px flex-1 border-t border-dashed border-primary/50" />
                  Bạn sửa được role từ cấp {authority + 1} trở xuống
                  <span aria-hidden className="h-px flex-1 border-t border-dashed border-primary/50" />
                </p>
              )}
              <div className="flex flex-col gap-2 sm:grid sm:grid-cols-[4rem_minmax(0,1fr)] sm:gap-4">
                <h3 id={`role-tier-${tier.level}`} className="relative inline-flex h-8 w-fit items-center rounded-full border bg-background px-3 text-sm font-bold whitespace-nowrap tabular-nums sm:mt-3 sm:justify-self-center">
                  Cấp {tier.level}
                </h3>
                <ul className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
                  {tier.roles.map((role) => (
                    <RoleCard key={role.id} vm={vm} role={role} />
                  ))}
                </ul>
              </div>
            </li>
          ))}
        </ol>
      </div>
    </div>
  )
}

function GroupsTab({ vm }: { vm: RolesViewModel }) {
  if (vm.groupsLoading) return <Skeleton className="h-40 rounded-2xl" />
  if (vm.groupsError) return <ErrorState error={vm.groupsError} onRetry={vm.retryGroups} />
  return (
    <div className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <p className="text-sm text-muted-foreground">Nhóm quyền gom sẵn các quyền hay dùng cùng nhau để chọn nhanh khi tạo, sửa role.</p>
        {vm.canCreateGroup && (
          <Button size="sm" onClick={() => vm.openGroup('new')}>
            <Plus aria-hidden />
            Tạo nhóm quyền
          </Button>
        )}
      </div>
      {vm.groups.length === 0 ? (
        <EmptyState icon={Layers} title="CLB chưa có nhóm quyền nào." />
      ) : (
        <ul className="grid grid-cols-1 gap-3 md:grid-cols-2">
          {vm.groups.map((group) => (
            <li key={group.id} className="flex flex-col gap-3 rounded-2xl border bg-card p-4 shadow-sm">
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <h3 className="font-bold">{group.name}</h3>
                <span className="text-sm text-muted-foreground tabular-nums">{group.permissions.length} quyền</span>
              </div>
              <ul className="flex flex-wrap gap-1.5" aria-label={`Quyền trong nhóm ${group.name}`}>
                {group.permissions.slice(0, 6).map((code) => (
                  <li key={code}>
                    <Badge title={vm.permissionLabel(code)}>{code}</Badge>
                  </li>
                ))}
                {group.permissions.length > 6 && (
                  <li>
                    <Badge>+{group.permissions.length - 6}</Badge>
                  </li>
                )}
              </ul>
              {group.usableCodes.length < group.permissions.length && (
                <p className="text-xs text-muted-foreground">Bạn dùng được {group.usableCodes.length} trong số này khi tạo role.</p>
              )}
              <div className="mt-auto flex flex-wrap gap-2">
                {vm.canCreateRole && group.usableCodes.length > 0 && (
                  <Button asChild size="sm" variant="outline">
                    <Link to={`/clubs/${vm.clubId}/roles/new?from=group:${group.id}`}>
                      <Plus aria-hidden />
                      Tạo role từ nhóm
                    </Link>
                  </Button>
                )}
                {group.allowedActions.includes('EDIT') && (
                  <Button size="sm" variant="ghost" onClick={() => vm.openGroup(group)} aria-label={`Sửa nhóm quyền ${group.name}`}>
                    <Pencil aria-hidden />
                    Sửa
                  </Button>
                )}
                {group.allowedActions.includes('DELETE') && (
                  <Button size="sm" variant="ghost" onClick={() => vm.requestArchiveGroup(group)} aria-label={`Xóa nhóm quyền ${group.name}`}>
                    <Trash2 aria-hidden />
                    Xóa
                  </Button>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function CatalogTab({ vm }: { vm: RolesViewModel }) {
  if (vm.catalogLoading) return <Skeleton className="h-48 rounded-2xl" />
  if (vm.catalogError) return <ErrorState error={vm.catalogError} onRetry={vm.retryCatalog} />
  return (
    <div className="space-y-4">
      <div className="flex flex-col sm:flex-row sm:justify-end">
        <SearchInput value={vm.catalogQuery} onValueChange={vm.setCatalogQuery} label="Tìm quyền" placeholder="Tìm theo mã hoặc tên" className="sm:w-72" />
      </div>
      {vm.catalogModules.length === 0 ? (
        <EmptyState icon={Search} title="Không có quyền nào khớp từ khóa." />
      ) : (
        vm.catalogModules.map((module) => (
          <section key={module.key} aria-label={module.label} className="rounded-2xl border bg-card">
            <h3 className="border-b px-4 py-2.5 text-sm font-bold">
              {module.label} <span className="font-normal text-muted-foreground">({module.permissions.length})</span>
            </h3>
            <ul className="divide-y">
              {module.permissions.map((permission) => (
                <li key={permission.code} className="grid gap-1 px-4 py-2.5 text-sm sm:grid-cols-[5rem_minmax(0,1fr)_auto] sm:items-center sm:gap-3">
                  <span className="font-mono text-xs text-muted-foreground">{permission.code}</span>
                  <span className="min-w-0">
                    {permission.label}
                    {permission.dependsOn.length > 0 && <span className="block text-xs text-muted-foreground">Cần có: {permission.dependsOn.join(', ')}</span>}
                  </span>
                  <span className="flex flex-wrap gap-1">
                    <Badge>{PERMISSION_ACTION_LABELS[permission.action]}</Badge>
                    <Badge tone="info">Gán ở {permission.scopes.map((scope) => SCOPE_NAMES[scope]).join(', ')}</Badge>
                  </span>
                </li>
              ))}
            </ul>
          </section>
        ))
      )}
    </div>
  )
}

function MembersTab({ vm }: { vm: RolesViewModel }) {
  return (
    <div className="grid grid-cols-1 gap-4 lg:grid-cols-[18rem_minmax(0,1fr)]">
      <div className="space-y-3">
        <SearchInput value={vm.memberSearch} onValueChange={vm.setMemberSearch} label="Tìm thành viên" placeholder="Tìm thành viên" />
        {vm.membersLoading ? (
          <Skeleton className="h-40 rounded-2xl" />
        ) : vm.membersError ? (
          <ErrorState error={vm.membersError} onRetry={vm.retryMembers} />
        ) : (
          <ul className="max-h-[28rem] space-y-1 overflow-y-auto rounded-2xl border bg-card p-1.5" aria-label="Chọn thành viên">
            {vm.members.map((member) => (
              <li key={member.membershipId}>
                <button
                  type="button"
                  aria-pressed={vm.memberId === member.person.id}
                  onClick={() => vm.selectMember(member.person.id)}
                  className={cn(
                    'flex w-full flex-col items-start rounded-xl px-3 py-2 text-left text-sm transition-colors hover:bg-muted',
                    vm.memberId === member.person.id && 'bg-primary-soft text-primary',
                  )}
                >
                  <span className="font-semibold">{member.person.fullName}</span>
                  <span className="text-xs text-muted-foreground">{member.positionTitles.join(', ') || (member.department ? `Ban ${member.department.name}` : 'Chưa có ban')}</span>
                </button>
              </li>
            ))}
            {vm.members.length === 0 && <li className="px-3 py-6 text-center text-sm text-muted-foreground">Không tìm thấy thành viên.</li>}
          </ul>
        )}
      </div>
      <div>
        {vm.memberId === null ? (
          <EmptyState icon={UsersRound} title="Chọn một thành viên để xem quyền hiệu lực." />
        ) : (
          <EffectivePermissionsPanel
            data={vm.effective}
            loading={vm.effectiveLoading}
            error={vm.effectiveError}
            onRetry={vm.retryEffective}
            modules={vm.catalog?.modules ?? []}
            permissions={vm.catalog?.permissions ?? []}
            catalogLoading={vm.catalogLoading}
            catalogError={vm.catalogError}
            onRetryCatalog={vm.retryCatalog}
            self={false}
          />
        )}
      </div>
    </div>
  )
}

export function RolesPage() {
  const vm = useRolesViewModel()
  return (
    <div>
      <PageHeader
        eyebrow={vm.clubName}
        title="Phân quyền"
        actions={
          vm.canCreateRole && (
            <Button asChild>
              <Link to={`/clubs/${vm.clubId}/roles/new`}>
                <Plus aria-hidden />
                Tạo role
              </Link>
            </Button>
          )
        }
      />
      {vm.loading ? (
        <Skeleton className="h-64 rounded-2xl" />
      ) : vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.retry} />
      ) : (
        <Tabs value={vm.tab} onValueChange={vm.setTab}>
          <TabsBar items={vm.tabs.map((value) => ({ value, label: rolesTabLabel[value] }))} active={vm.tab} className="mb-5" />
          <TabsContent value="roles">
            <RolesTab vm={vm} />
          </TabsContent>
          <TabsContent value="groups">
            <GroupsTab vm={vm} />
          </TabsContent>
          <TabsContent value="catalog">
            <CatalogTab vm={vm} />
          </TabsContent>
          <TabsContent value="members">
            <MembersTab vm={vm} />
          </TabsContent>
          <TabsContent value="mine">
            <EffectivePermissionsPanel
              data={vm.effective}
              loading={vm.effectiveLoading}
              error={vm.effectiveError}
              onRetry={vm.retryEffective}
              modules={vm.catalog?.modules ?? []}
              permissions={vm.catalog?.permissions ?? []}
              catalogLoading={vm.catalogLoading}
              catalogError={vm.catalogError}
              onRetryCatalog={vm.retryCatalog}
              self
            />
          </TabsContent>
        </Tabs>
      )}

      <ConfirmDialog
        open={vm.archivingRole !== null}
        onOpenChange={(open) => !open && vm.cancelArchiveRole()}
        title={`Xóa role ${vm.archivingRole?.name ?? ''}?`}
        description="Role bị xóa không gán được nữa; chức vụ cũ vẫn giữ tên role lúc gán để tra cứu."
        confirmLabel="Xóa role"
        confirmVariant="destructive"
        pending={vm.archivingRolePending}
        onConfirm={vm.confirmArchiveRole}
      >
        <FormAlert message={vm.archiveRoleError} />
      </ConfirmDialog>
      <ConfirmDialog
        open={vm.archivingGroup !== null}
        onOpenChange={(open) => !open && vm.cancelArchiveGroup()}
        title={`Xóa nhóm quyền ${vm.archivingGroup?.name ?? ''}?`}
        description="Role đã tạo từ nhóm này không đổi."
        confirmLabel="Xóa nhóm quyền"
        confirmVariant="destructive"
        pending={vm.archivingGroupPending}
        onConfirm={vm.confirmArchiveGroup}
      >
        <FormAlert message={vm.archiveGroupError} />
      </ConfirmDialog>
      <PermissionGroupSheet clubId={vm.clubId} editing={vm.editingGroup} grantable={vm.list?.grantable ?? []} catalog={vm.catalog} onClose={vm.closeGroup} />
    </div>
  )
}
