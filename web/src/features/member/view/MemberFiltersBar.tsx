import { Button } from '@/shared/ui/Button'
import { FilterBar, FilterSection, FilterSelect, type ActiveFilter } from '@/shared/ui/FilterMenu'
import { FilterChip, SearchInput } from '@/shared/ui/ListControls'
import type { MemberRoleFilter } from '../model/memberTypes'
import { LISTABLE_STATUSES, memberStatusDisplay, roleFilterOptions } from '../viewModel/memberDisplay'
import type { MemberListViewModel } from '../viewModel/useMemberListViewModel'

/** Lọc theo trạng thái, ban, chức vụ, năm gia nhập (FR-MEM-04). */
export function MemberFiltersBar({ vm }: { vm: MemberListViewModel }) {
  const department = vm.departments.find((item) => item.id === vm.departmentId)
  const active: ActiveFilter[] = [
    ...vm.statuses.map((status) => ({ key: `status-${status}`, label: memberStatusDisplay[status].label, onRemove: () => vm.toggleStatus(status) })),
    ...(vm.departmentId ? [{ key: 'department', label: `Ban ${department?.name ?? ''}`, onRemove: () => vm.setDepartmentId('') }] : []),
    ...(vm.role ? [{ key: 'role', label: roleFilterOptions.find((option) => option.value === vm.role)?.label ?? vm.role, onRemove: () => vm.setRole('') }] : []),
    ...(vm.joinYear ? [{ key: 'year', label: `Gia nhập năm ${vm.joinYear}`, onRemove: () => vm.setJoinYear('') }] : []),
  ]
  return (
    <div className="mb-5 space-y-3">
      <FilterBar
        search={
          <SearchInput label="Tìm thành viên" placeholder={vm.canManage ? 'Tìm theo tên, email, MSSV…' : 'Tìm theo tên…'} value={vm.keyword} onValueChange={vm.setKeyword} />
        }
        active={active}
        onClear={vm.clearFilters}
      >
        <FilterSection title="Trạng thái">
          {LISTABLE_STATUSES.map((status) => (
            <FilterChip key={status} label={memberStatusDisplay[status].label} selected={vm.statuses.includes(status)} onToggle={() => vm.toggleStatus(status)} />
          ))}
        </FilterSection>
        <FilterSelect label="Ban" value={vm.departmentId} onValueChange={vm.setDepartmentId}>
          <option value="">Mọi ban</option>
          {vm.departments.map((item) => (
            <option key={item.id} value={item.id}>
              {item.closed ? `${item.name} (đã đóng)` : item.name}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect label="Chức vụ" value={vm.role} onValueChange={(value) => vm.setRole(value as MemberRoleFilter | '')}>
          <option value="">Mọi chức vụ</option>
          {roleFilterOptions.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect label="Năm gia nhập" value={vm.joinYear} onValueChange={vm.setJoinYear}>
          <option value="">Mọi năm</option>
          {vm.joinYears.map((year) => (
            <option key={year} value={String(year)}>
              Năm {year}
            </option>
          ))}
        </FilterSelect>
      </FilterBar>
      {vm.facetsError && (
        <p role="alert" className="flex flex-wrap items-center gap-2 text-sm text-status-danger">
          Không tải được danh sách ban, năm gia nhập để lọc: {vm.facetsError}
          <Button variant="link" size="sm" onClick={vm.retryFacets}>
            Thử lại
          </Button>
        </p>
      )}
    </div>
  )
}
