import { useId } from 'react'
import { Button } from '@/shared/ui/Button'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input } from '@/shared/ui/Input'
import { SearchInput } from '@/shared/ui/ListControls'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import { Switch } from '@/shared/ui/Switch'
import type { PermissionCatalog, PermissionGroupView } from '../model/roleTypes'
import { usePermissionGroupFormViewModel } from '../viewModel/usePermissionGroupFormViewModel'

interface GroupFormProps {
  clubId: string
  group: PermissionGroupView | null
  grantable: string[]
  catalog: PermissionCatalog
  onClose: () => void
}

function GroupForm({ clubId, group, grantable, catalog, onClose }: GroupFormProps) {
  const formId = useId()
  const vm = usePermissionGroupFormViewModel(clubId, group, grantable, catalog, onClose)
  return (
    <SheetContent
      title={vm.editing ? 'Sửa nhóm quyền' : 'Tạo nhóm quyền'}
      description="Nhóm quyền chỉ để chọn nhanh khi tạo, sửa role; bạn chỉ gom được quyền mình đang có (BR-ACL-02)."
      footer={
        <>
          <Button variant="ghost" onClick={onClose} disabled={vm.pending}>
            Hủy bỏ
          </Button>
          <Button type="submit" form={formId} loading={vm.pending} disabled={!vm.canSave}>
            {vm.editing ? 'Lưu nhóm quyền' : 'Tạo nhóm quyền'}
          </Button>
        </>
      }
    >
      <form
        id={formId}
        noValidate
        className="space-y-4 p-5"
        onSubmit={(event) => {
          event.preventDefault()
          if (vm.canSave) vm.save()
        }}
      >
        <ConflictBanner show={vm.conflict} onReload={() => void vm.reload()} />
        <FormField label="Tên nhóm quyền" required error={vm.nameError ?? undefined}>
          <Input value={vm.name} maxLength={50} onChange={(event) => vm.setName(event.target.value)} />
        </FormField>
        <div className="space-y-2">
          <div className="flex items-center justify-between gap-2">
            <p className="text-sm font-semibold">Quyền trong nhóm</p>
            <span className="text-sm text-muted-foreground tabular-nums">Đã chọn {vm.count}</span>
          </div>
          <SearchInput value={vm.query} onValueChange={vm.setQuery} label="Tìm quyền" placeholder="Tìm theo mã hoặc tên quyền" />
          {vm.permissionsError && <p className="text-sm text-status-danger">{vm.permissionsError}</p>}
          <div className="space-y-3">
            {vm.modules.map((module) => (
              <fieldset key={module.key} className="rounded-xl border">
                <legend className="ml-3 px-1 text-xs font-bold text-muted-foreground">{module.label}</legend>
                <ul className="divide-y">
                  {module.permissions.map((permission) => {
                    const switchId = `${formId}-${permission.code}`
                    return (
                      <li key={permission.code} className="flex items-center justify-between gap-3 px-3 py-2">
                        <label htmlFor={switchId} className="min-w-0 text-sm">
                          <span className="mr-1.5 font-mono text-xs text-muted-foreground">{permission.code}</span>
                          {permission.label}
                          {permission.locked && <span className="block text-xs text-muted-foreground">Bạn không có quyền này.</span>}
                        </label>
                        <Switch id={switchId} checked={permission.selected} disabled={permission.locked || vm.pending} onCheckedChange={(next) => vm.toggle(permission.code, next)} />
                      </li>
                    )
                  })}
                </ul>
              </fieldset>
            ))}
          </div>
        </div>
        <FormAlert message={vm.errorMessage} />
      </form>
    </SheetContent>
  )
}

interface PermissionGroupSheetProps {
  clubId: string
  editing: PermissionGroupView | 'new' | null
  grantable: string[]
  catalog: PermissionCatalog | null
  onClose: () => void
}

export function PermissionGroupSheet({ clubId, editing, grantable, catalog, onClose }: PermissionGroupSheetProps) {
  return (
    <Sheet open={editing !== null && catalog !== null} onOpenChange={(open) => !open && onClose()}>
      {editing !== null && catalog && (
        <GroupForm
          key={editing === 'new' ? 'new' : `${editing.id}-${editing.version}`}
          clubId={clubId}
          group={editing === 'new' ? null : editing}
          grantable={grantable}
          catalog={catalog}
          onClose={onClose}
        />
      )}
    </Sheet>
  )
}
