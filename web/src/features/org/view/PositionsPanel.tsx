import { motion } from 'motion/react'
import { BadgeCheck, History } from 'lucide-react'
import { getErrorMessage } from '@/api/apiError'
import { formatDate } from '@/shared/format/formatDate'
import { formatNumber } from '@/shared/format/formatMoney'
import { useMediaQuery } from '@/shared/hooks/useMediaQuery'
import { cn } from '@/shared/lib/cn'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Avatar } from '@/shared/ui/Avatar'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { FilterBar, FilterSection, FilterSelect } from '@/shared/ui/FilterMenu'
import { FilterChip, Pagination, SearchInput } from '@/shared/ui/ListControls'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { Position } from '../model/orgTypes'
import { positionEndNote, positionPeriod, positionStatusDisplay } from '../viewModel/orgDisplay'
import { usePositionsLookupViewModel, type PositionsLookupViewModel } from '../viewModel/usePositionsLookupViewModel'

function StatusBadge({ position }: { position: Position }) {
  const display = positionStatusDisplay[position.status]
  return <Badge tone={display.tone}>{display.label}</Badge>
}

function PositionTable({ positions, onRevoke }: { positions: Position[]; onRevoke?: (position: Position) => void }) {
  return (
    <div className="overflow-hidden rounded-2xl border bg-card shadow-sm">
      <table className="w-full text-left text-sm">
        <thead className="border-b bg-muted/50 text-xs font-semibold text-muted-foreground">
          <tr>
            <th scope="col" className="px-4 py-3">
              Người giữ
            </th>
            <th scope="col" className="px-4 py-3">
              Chức vụ
            </th>
            <th scope="col" className="px-4 py-3">
              Phạm vi
            </th>
            <th scope="col" className="px-4 py-3">
              Thời hạn
            </th>
            <th scope="col" className="px-4 py-3">
              Trạng thái
            </th>
          </tr>
        </thead>
        <tbody className="divide-y">
          {positions.map((position) => {
            const note = positionEndNote(position)
            return (
              <tr key={position.id} className="align-top">
                <td className="px-4 py-3">
                  <span className="flex items-center gap-2.5">
                    <Avatar name={position.holder.fullName} size="sm" />
                    <span className="font-semibold">{position.holder.fullName}</span>
                  </span>
                </td>
                <td className="px-4 py-3">{position.roleRef.name}</td>
                <td className="px-4 py-3">{position.scope.name}</td>
                <td className="px-4 py-3">
                  <span className="block tabular-nums">{positionPeriod(position)}</span>
                  {note && <span className="mt-0.5 block text-xs text-muted-foreground">{note}</span>}
                </td>
                <td className="px-4 py-3">
                  <StatusBadge position={position} />
                  {onRevoke && position.allowedActions.includes('REVOKE') && (
                    <Button variant="ghost" size="sm" aria-label={`Thu hồi chức vụ ${position.roleRef.name} của ${position.holder.fullName}`} onClick={() => onRevoke(position)}>Thu hồi</Button>
                  )}
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}

function PositionCards({ positions, onRevoke }: { positions: Position[]; onRevoke?: (position: Position) => void }) {
  return (
    <motion.ul variants={listVariants} initial="initial" animate="animate" className="space-y-3">
      {positions.map((position) => {
        const note = positionEndNote(position)
        return (
          <motion.li key={position.id} variants={itemVariants} className="space-y-2 rounded-2xl border bg-card p-4 shadow-sm">
            <div className="flex items-start gap-3">
              <Avatar name={position.holder.fullName} size="sm" />
              <div className="min-w-0 flex-1">
                <p className="font-semibold">{position.holder.fullName}</p>
                <p className="text-sm">
                  {position.roleRef.name} - {position.scope.name}
                </p>
              </div>
              <StatusBadge position={position} />
            </div>
            <p className="text-xs text-muted-foreground tabular-nums">{positionPeriod(position)}</p>
            {note && <p className="text-xs text-muted-foreground">{note}</p>}
            {onRevoke && position.allowedActions.includes('REVOKE') && (
              <Button variant="ghost" size="sm" aria-label={`Thu hồi chức vụ ${position.roleRef.name} của ${position.holder.fullName}`} onClick={() => onRevoke(position)}>Thu hồi</Button>
            )}
          </motion.li>
        )
      })}
    </motion.ul>
  )
}

function Controls({ vm }: { vm: PositionsLookupViewModel }) {
  const scope = vm.scopeFilters.find((filter) => filter.value === vm.scopeType)
  const term = vm.termOptions.find((option) => option.value === vm.termId)
  const holding = vm.holdingFilters.find((filter) => filter.value === vm.holding)
  return (
    <div className="space-y-3">
      <FilterBar
        search={<SearchInput label="Tìm theo tên người, ban hoặc sự kiện" placeholder="Tìm theo tên người, ban, sự kiện…" value={vm.keyword} onValueChange={vm.setKeyword} />}
        active={[
          ...(vm.roleId ? [{ key: 'role', label: `Role: ${vm.roleLabel}`, onRemove: () => vm.setRoleId('') }] : []),
          ...(!vm.termFixed && vm.termId ? [{ key: 'term', label: term?.label ?? '', onRemove: () => vm.setTermId('') }] : []),
          ...(vm.holding !== 'CURRENT' ? [{ key: 'holding', label: holding?.label ?? '', onRemove: () => vm.setHolding('CURRENT') }] : []),
          ...(vm.scopeType ? [{ key: 'scope', label: scope?.label ?? '', onRemove: () => vm.setScopeType('') }] : []),
        ]}
        onClear={vm.clearFilters}
      >
        {!vm.termFixed && (
          <FilterSelect label="Nhiệm kỳ" value={vm.termId} onValueChange={vm.setTermId}>
            {vm.termOptions.map((option) => (
              <option key={option.value || 'current'} value={option.value}>
                {option.label}
              </option>
            ))}
          </FilterSelect>
        )}
        {vm.holdingAvailable && (
          <FilterSection title="Trạng thái">
            {vm.holdingFilters.map((filter) => (
              <FilterChip key={filter.value} label={filter.label} selected={vm.holding === filter.value} onToggle={() => vm.setHolding(filter.value)} />
            ))}
          </FilterSection>
        )}
        <FilterSection title="Phạm vi">
          {vm.scopeFilters.map((filter) => (
            <FilterChip key={filter.value || 'all'} label={filter.label} selected={vm.scopeType === filter.value} onToggle={() => vm.setScopeType(filter.value)} />
          ))}
        </FilterSection>
      </FilterBar>
      {vm.termsError !== null && !vm.termFixed && (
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

/** FR-ORG-06: ai đang giữ chức gì; chọn nhiệm kỳ đã đóng để xem chức vụ thường trực của nhiệm kỳ đó. */
export function PositionsPanel({ active, termId, onRevoke }: { active: boolean; termId?: string; onRevoke?: (position: Position) => void }) {
  const vm = usePositionsLookupViewModel(active, termId)
  const wide = useMediaQuery('(min-width: 768px)')
  return (
    <div className="space-y-4">
      <Controls vm={vm} />
      {vm.roleId && vm.ownRoleOnly && <p className="text-sm text-muted-foreground">Bạn chỉ được xem các chức vụ của mình trong role này.</p>}
      {vm.closedTerm && (
        <p role="status" className="flex items-start gap-2 rounded-xl bg-muted/60 p-3 text-sm">
          <History aria-hidden className="mt-0.5 size-4 shrink-0 text-muted-foreground" />
          {vm.closedTerm.name} ({formatDate(vm.closedTerm.startOn)} – {formatDate(vm.closedTerm.endOn)}) đã đóng.
        </p>
      )}
      {vm.loading && (
        <div className="space-y-2.5" role="status" aria-label="Đang tải chức vụ">
          {[0, 1, 2].map((item) => (
            <Skeleton key={item} className="h-16 rounded-2xl" />
          ))}
        </div>
      )}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {!vm.loading && !vm.error && vm.positions.length === 0 && (
        <EmptyState
          icon={BadgeCheck}
          title="Không có chức vụ phù hợp"
        />
      )}
      {!vm.loading && !vm.error && vm.positions.length > 0 && (
        <div aria-busy={vm.refreshing || undefined} className={cn('space-y-4 transition-opacity duration-200', vm.refreshing && 'opacity-60')}>
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {formatNumber(vm.totalElements)} chức vụ
          </p>
          {wide ? <PositionTable positions={vm.positions} onRevoke={vm.refreshing ? undefined : onRevoke} /> : <PositionCards positions={vm.positions} onRevoke={vm.refreshing ? undefined : onRevoke} />}
        </div>
      )}
      {!vm.error && <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} />}
    </div>
  )
}
