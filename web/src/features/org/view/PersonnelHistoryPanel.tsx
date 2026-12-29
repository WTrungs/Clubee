import { History } from 'lucide-react'
import { getErrorMessage } from '@/api/apiError'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { formatNumber } from '@/shared/format/formatMoney'
import { cn } from '@/shared/lib/cn'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { FilterBar, FilterSelect } from '@/shared/ui/FilterMenu'
import { FormField } from '@/shared/ui/FormField'
import { Input } from '@/shared/ui/Input'
import { Pagination } from '@/shared/ui/ListControls'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { PersonnelChange } from '../model/orgTypes'
import { personnelChangeKindDisplay } from '../viewModel/orgDisplay'
import { usePersonnelHistoryViewModel, type PersonnelHistoryViewModel } from '../viewModel/usePersonnelHistoryViewModel'

const dayText = (day: string) => formatDate(`${day}T12:00:00+07:00`)

function Filters({ vm }: { vm: PersonnelHistoryViewModel }) {
  const term = vm.termOptions.find((option) => option.value === vm.termId)
  return (
    <div className="space-y-3">
      <FilterBar
        active={[
          ...(vm.termId ? [{ key: 'term', label: term?.label ?? 'Nhiệm kỳ', onRemove: () => vm.setTermId('') }] : []),
          ...(vm.kind ? [{ key: 'kind', label: personnelChangeKindDisplay[vm.kind].label, onRemove: () => vm.setKind('') }] : []),
          ...(vm.userId ? [{ key: 'person', label: vm.personName || 'Người', onRemove: () => vm.setUserId('') }] : []),
          ...(vm.rangeLabel ? [{ key: 'range', label: vm.rangeLabel, onRemove: vm.clearRange }] : []),
        ]}
        onClear={vm.clearFilters}
      >
        <FilterSelect label="Nhiệm kỳ" value={vm.termId} onValueChange={vm.setTermId}>
          {vm.termOptions.map((option) => (
            <option key={option.value || 'current'} value={option.value}>
              {option.label}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect label="Loại thay đổi" value={vm.kind} onValueChange={(value) => vm.setKind(vm.kinds.find((kind) => kind.value === value)?.value ?? '')}>
          <option value="">Tất cả</option>
          {vm.kinds.map((kind) => (
            <option key={kind.value} value={kind.value}>
              {kind.label}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect label="Người" value={vm.userId} onValueChange={vm.setUserId}>
          <option value="">Tất cả</option>
          {vm.people.map((person) => (
            <option key={person.id} value={person.id}>
              {person.fullName}
            </option>
          ))}
        </FilterSelect>
        <div className="space-y-3">
          <div className="grid grid-cols-2 gap-3">
            <FormField label="Từ ngày" error={vm.rangeError?.field === 'from' ? vm.rangeError.message : undefined}>
              <Input inputMode="numeric" placeholder="dd/mm/yyyy" value={vm.fromText} onChange={(event) => vm.setFromText(event.target.value)} />
            </FormField>
            <FormField label="Đến ngày" error={vm.rangeError?.field === 'to' ? vm.rangeError.message : undefined}>
              <Input inputMode="numeric" placeholder="dd/mm/yyyy" value={vm.toText} onChange={(event) => vm.setToText(event.target.value)} />
            </FormField>
          </div>
          <Button variant="outline" onClick={vm.applyRange} className="w-full">
            Lọc theo ngày
          </Button>
        </div>
      </FilterBar>
      {vm.termsError !== null && (
        <div role="alert" className="flex flex-wrap items-center gap-2 text-sm text-destructive">
          <span>Chưa tải được danh sách nhiệm kỳ đã đóng. {getErrorMessage(vm.termsError)}</span>
          <Button size="sm" variant="outline" onClick={vm.retryTerms}>
            Thử lại
          </Button>
        </div>
      )}
    </div>
  )
}

function ChangeValue({ change }: { change: PersonnelChange }) {
  if (change.before && change.after) {
    return (
      <p className="text-sm [overflow-wrap:anywhere]">
        <span className="text-muted-foreground">{change.before}</span>
        <span aria-hidden> → </span>
        <span className="sr-only"> đổi thành </span>
        <span className="font-semibold">{change.after}</span>
      </p>
    )
  }
  const value = change.after ?? change.before
  return value ? <p className={cn('text-sm font-semibold [overflow-wrap:anywhere]', !change.after && 'text-muted-foreground line-through')}>{value}</p> : null
}

function ChangeRow({ change }: { change: PersonnelChange }) {
  const display = personnelChangeKindDisplay[change.kind]
  const effectiveDiffers = change.effectiveOn !== change.at.slice(0, 10)
  return (
    <li className="space-y-1.5 p-4">
      <div className="flex flex-wrap items-center gap-2">
        <span className="font-semibold">{change.person.fullName}</span>
        <Badge tone={display.tone}>{display.label}</Badge>
      </div>
      <ChangeValue change={change} />
      {change.reason && (
        <p className="text-sm [overflow-wrap:anywhere]">
          <span className="text-muted-foreground">Lý do: </span>
          {change.reason}
        </p>
      )}
      <p className="text-xs text-muted-foreground">
        {change.actor?.fullName ?? 'Hệ thống'} - {formatDateTime(change.at)}
        {effectiveDiffers && (change.kind === 'REVOKE_ROLE' || change.kind === 'ROLE_EXPIRED' ? ` - giữ đến ${dayText(change.effectiveOn)}` : ` - hiệu lực từ ${dayText(change.effectiveOn)}`)}
      </p>
    </li>
  )
}

export function PersonnelHistoryPanel({ active }: { active: boolean }) {
  const vm = usePersonnelHistoryViewModel(active)
  return (
    <div className="space-y-4">
      <Filters vm={vm} />
      {vm.term && (
        <p className="text-sm text-muted-foreground">
          {vm.term.name} ({dayText(vm.term.startOn)} – {dayText(vm.term.endOn)}){vm.term.closed ? ', đã đóng' : ''}.
        </p>
      )}
      {vm.loading && (
        <div className="space-y-2.5" role="status" aria-label="Đang tải lịch sử thay đổi">
          {[0, 1, 2].map((item) => (
            <Skeleton key={item} className="h-20 rounded-2xl" />
          ))}
        </div>
      )}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {!vm.loading && !vm.error && vm.rows.length === 0 && <EmptyState icon={History} title="Chưa có thay đổi nhân sự phù hợp" />}
      {!vm.loading && !vm.error && vm.rows.length > 0 && (
        <div aria-busy={vm.refreshing || undefined} className={cn('space-y-4 transition-opacity duration-200', vm.refreshing && 'opacity-60')}>
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {formatNumber(vm.totalElements)} thay đổi, mới nhất trước.
          </p>
          <ul aria-label="Lịch sử thay đổi nhân sự" className="divide-y overflow-hidden rounded-2xl border bg-card shadow-sm">
            {vm.rows.map((change) => (
              <ChangeRow key={change.id} change={change} />
            ))}
          </ul>
        </div>
      )}
      {!vm.error && <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} />}
    </div>
  )
}
