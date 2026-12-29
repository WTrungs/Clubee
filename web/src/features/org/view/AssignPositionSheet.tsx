import { useEffect, useId, useState } from 'react'
import { formatDate } from '@/shared/format/formatDate'
import { Button } from '@/shared/ui/Button'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, NativeSelect } from '@/shared/ui/Input'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import type { AssignableRoleOption } from '../model/orgTypes'
import { useAssignableRolesViewModel, useAssignPositionViewModel } from '../viewModel/useAssignPositionViewModel'
import type { AssignPreset } from '../viewModel/useOrgStructureViewModel'

interface AssignFormProps {
  preset: AssignPreset
  clubName: string
  onClose: () => void
  onPendingChange: (pending: boolean) => void
}

const roleOptionLabel = (option: AssignableRoleOption) => `${option.name} - cấp ${option.level}${option.scopeType === 'DEPARTMENT' ? ', theo ban' : ''}`

function AssignForm(props: AssignFormProps) {
  const roles = useAssignableRolesViewModel()
  if (roles.options) return <AssignFormBody {...props} roleOptions={roles.options} />
  return (
    <SheetContent
      title="Gán chức vụ"
      description={`CLB hiện hành: ${props.clubName}.`}
      footer={
        <Button variant="ghost" onClick={props.onClose}>
          Hủy bỏ
        </Button>
      }
    >
      <div className="space-y-3 p-5">
        {roles.errorMessage ? (
          <>
            <FormAlert message={roles.errorMessage} />
            <Button type="button" variant="outline" size="sm" onClick={roles.retry}>
              Tải lại danh sách role
            </Button>
          </>
        ) : (
          <p className="text-sm text-muted-foreground">Đang tải danh sách role…</p>
        )}
      </div>
    </SheetContent>
  )
}

function AssignFormBody({ preset, clubName, onClose, onPendingChange, roleOptions }: AssignFormProps & { roleOptions: AssignableRoleOption[] }) {
  const formId = useId()
  const vm = useAssignPositionViewModel(preset, roleOptions, onClose)
  const { register, formState } = vm.form
  const errors = formState.errors
  useEffect(() => onPendingChange(vm.pending), [vm.pending, onPendingChange])
  const personHint = vm.presetIneligible
    ? `${vm.lockedPerson?.fullName ?? 'Người này'} không đủ điều kiện giữ chức vụ ở phạm vi đã chọn${vm.eventScoped ? ': cần là thành viên Thử việc hoặc Chính thức và nhân sự đúng sự kiện/tiểu ban.' : ' (cần là thành viên Chính thức, đúng ban).'}`
    : undefined

  return (
    <SheetContent
      title="Gán chức vụ"
      description={`CLB hiện hành: ${clubName}. ${vm.eventScoped ? 'Chức vụ hết hiệu lực khi hết hạn hoặc sự kiện đóng/hủy.' : 'Chức vụ thường trực hết hiệu lực cùng nhiệm kỳ.'}`}
      footer={
        <>
          <Button variant="ghost" onClick={onClose} disabled={vm.pending}>
            Hủy bỏ
          </Button>
          <Button type="submit" form={formId} loading={vm.pending} disabled={vm.termMissing || vm.presetIneligible}>
            Gán chức vụ
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={vm.submit} className="space-y-5 p-5">
        {vm.termMissing && <FormAlert message="CLB chưa có nhiệm kỳ đang chạy nên chưa gán được chức vụ." />}
        <FormField
          label="Role"
          required
          error={errors.roleId?.message}
          hint={vm.roleOptions.length === 0 ? 'Không có role nào có cấp thấp hơn cấp của bạn để gán.' : 'Chỉ hiện role có cấp thấp hơn cấp của bạn (BR-ACL-04).'}
        >
          <NativeSelect value={vm.roleId} onChange={(event) => vm.setRoleId(event.target.value)}>
            <option value="">Chọn role…</option>
            {vm.roleOptions.map((option) => (
              <option key={option.roleId} value={option.roleId}>
                {roleOptionLabel(option)}
              </option>
            ))}
          </NativeSelect>
        </FormField>
        {vm.eventScoped && (
          <FormField label="Sự kiện / tiểu ban" required error={errors.departmentId?.message}>
            <NativeSelect value={vm.departmentId} onChange={(event) => vm.setDepartmentId(event.target.value)}>
              <option value="">Chọn phạm vi…</option>
              {vm.eventScopes.map((scope) => <option key={scope.scopeId} value={scope.scopeId}>{scope.name}</option>)}
            </NativeSelect>
          </FormField>
        )}
        {vm.needsDepartment && (
          <FormField label="Ban" required error={errors.departmentId?.message}>
            <NativeSelect value={vm.departmentId} onChange={(event) => vm.setDepartmentId(event.target.value)}>
              <option value="">Chọn ban…</option>
              {vm.departments.map((department) => (
                <option key={department.id} value={department.id}>
                  {department.name}
                </option>
              ))}
            </NativeSelect>
          </FormField>
        )}
        {vm.lockedPerson ? (
          <FormField label="Người giữ chức vụ" error={errors.userId?.message ?? vm.candidatesError ?? undefined} hint={personHint}>
            <Input value={vm.lockedPerson.fullName} readOnly />
          </FormField>
        ) : (
          <FormField
            label="Người giữ chức vụ"
            required
            error={errors.userId?.message ?? vm.candidatesError ?? undefined}
            hint={vm.roleId ? vm.eventScoped ? 'Chỉ hiện thành viên Thử việc hoặc Chính thức đủ điều kiện ở phạm vi đã chọn.' : 'Chỉ hiện thành viên Chính thức đủ điều kiện.' : 'Chọn role trước.'}
          >
            <NativeSelect disabled={!vm.roleId || vm.candidatesLoading} value={vm.userId} onChange={(event) => vm.setUserId(event.target.value)}>
              <option value="">{vm.candidatesLoading ? 'Đang tải…' : 'Chọn người…'}</option>
              {vm.candidates.map((candidate) => (
                <option key={candidate.id} value={candidate.id}>
                  {candidate.fullName}
                  {candidate.departmentName ? ` - Ban ${candidate.departmentName}` : ''}
                </option>
              ))}
            </NativeSelect>
          </FormField>
        )}
        {vm.candidatesError && (
          <Button type="button" variant="outline" size="sm" onClick={vm.retryCandidates}>
            Tải lại danh sách người đủ điều kiện
          </Button>
        )}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <FormField label="Bắt đầu" required error={errors.startDate?.message}>
            <Input inputMode="numeric" placeholder="dd/mm/yyyy" maxLength={10} {...register('startDate')} />
          </FormField>
          <FormField label="Kết thúc" required error={errors.endDate?.message} hint={vm.termEnd ? `Muộn nhất ${formatDate(vm.termEnd)} (hết nhiệm kỳ).` : undefined}>
            <Input inputMode="numeric" placeholder="dd/mm/yyyy" maxLength={10} {...register('endDate')} />
          </FormField>
        </div>
        <FormAlert message={vm.errorMessage} />
      </form>
    </SheetContent>
  )
}

interface AssignPositionSheetProps {
  preset: AssignPreset | null
  clubName: string
  onClose: () => void
}

/** FR-ORG-02: gán chức vụ; mở từ màn Cơ cấu hoặc hồ sơ thành viên. */
export function AssignPositionSheet({ preset, clubName, onClose }: AssignPositionSheetProps) {
  // Không đóng khi đang chờ máy chủ trả lời (NFR-REL-01).
  const [pending, setPending] = useState(false)
  return (
    <Sheet open={preset !== null} onOpenChange={(open) => !open && !pending && onClose()}>
      {preset && (
        <AssignForm
          key={`${preset.role ?? ''}-${preset.departmentId ?? ''}-${preset.userId ?? ''}`}
          preset={preset}
          clubName={clubName}
          onClose={onClose}
          onPendingChange={setPending}
        />
      )}
    </Sheet>
  )
}
