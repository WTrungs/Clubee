import { useState } from 'react'
import { motion } from 'motion/react'
import { ArrowLeft, CalendarX2, ReceiptText, Users } from 'lucide-react'
import { Link } from 'react-router'
import { EventCard } from '@/features/event/view/EventCard'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { formatMoney } from '@/shared/format/formatMoney'
import { listVariants } from '@/shared/motion/presets'
import { Badge } from '@/shared/ui/Badge'
import { Pagination } from '@/shared/ui/ListControls'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import type { TermFundSummary, TermOverview, TermPositionHolder } from '../model/termTypes'
import { termPeriod, termStatusDisplay } from '../viewModel/termDisplay'
import { termHolderPage, holderPeriodText, useTermDetailViewModel, type TermDetailViewModel } from '../viewModel/useTermDetailViewModel'

function HolderList({ holders, label }: { holders: TermPositionHolder[]; label: string }) {
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const { rows, totalPages } = termHolderPage(holders, search, page)
  if (holders.length === 0) return <p className="text-sm text-muted-foreground">Không có ai giữ chức trong nhiệm kỳ.</p>
  return (
    <div>
      {holders.length > 50 && <input aria-label={`Tìm ${label}`} value={search} onChange={(event) => { setSearch(event.target.value); setPage(0) }} className="mb-3 w-full rounded-xl border bg-background p-3 text-sm" />}
    <ul aria-label={label} className="divide-y">
      {rows.map((holder) => (
        <li key={holder.id} className="py-2 first:pt-0 last:pb-0">
          <p className="text-sm font-semibold">{holder.person.fullName}</p>
          <p className="text-xs text-muted-foreground">{holderPeriodText(holder)}</p>
        </li>
      ))}
    </ul>
    {holders.length > 50 && <Pagination page={page} totalPages={totalPages} onPageChange={setPage} />}
    </div>
  )
}

function FundStat({ label, value, tone }: { label: string; value: number; tone?: 'success' | 'danger' }) {
  return (
    <div className="rounded-xl bg-muted/60 p-3">
      <p className="text-xs font-semibold text-muted-foreground">{label}</p>
      <p className={tone === 'success' ? 'font-bold text-status-success tabular-nums' : tone === 'danger' ? 'font-bold text-status-danger tabular-nums' : 'font-bold tabular-nums'}>
        {formatMoney(value)}
      </p>
    </div>
  )
}

function FundSummary({ fund }: { fund: TermFundSummary }) {
  return (
    <section aria-labelledby="term-fund-title" className="space-y-3 rounded-2xl border bg-card p-5 shadow-sm">
      <h2 id="term-fund-title" className="text-base font-bold">
        Quỹ chung trong nhiệm kỳ
      </h2>
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <FundStat label="Số dư đầu kỳ" value={fund.openingBalance} />
        <FundStat label="Tổng thu" value={fund.income} tone="success" />
        <FundStat label="Tổng chi" value={fund.expense} tone="danger" />
        <FundStat label="Số dư cuối kỳ" value={fund.closingBalance} />
      </div>
    </section>
  )
}

function StructureTab({ overview }: { overview: TermOverview }) {
  return (
    <div className="grid grid-cols-1 gap-5">
      <section aria-labelledby="term-board-title" className="space-y-3 rounded-2xl border bg-card p-5 shadow-sm">
        <h2 id="term-board-title" className="text-base font-bold">
          Ban chủ nhiệm
        </h2>
        <HolderList holders={overview.board} label="Ban chủ nhiệm trong nhiệm kỳ" />
      </section>
      <section aria-labelledby="term-departments-title" className="space-y-3">
        <h2 id="term-departments-title" className="text-base font-bold">
          Các ban
        </h2>
        {overview.departments.length === 0 ? (
          <EmptyState icon={Users} title="Nhiệm kỳ không có ban nào" />
        ) : (
          <ul aria-label="Các ban trong nhiệm kỳ" className="grid grid-cols-1 gap-3 md:grid-cols-2">
            {overview.departments.map((department) => (
              <li key={department.id} className="space-y-2 rounded-2xl border bg-card p-4 shadow-sm">
                <p className="font-semibold">Ban {department.name}</p>
                <HolderList holders={department.holders} label={`Trưởng, phó ban ${department.name}`} />
              </li>
            ))}
          </ul>
        )}
      </section>
      {overview.generalFund && <FundSummary fund={overview.generalFund} />}
    </div>
  )
}

function EventsTab({ vm }: { vm: TermDetailViewModel }) {
  const events = vm.events
  if (events.loading) return <Skeleton role="status" aria-label="Đang tải sự kiện" className="h-48 rounded-2xl" />
  if (events.error) return <ErrorState error={events.error} onRetry={events.refetch} />
  if (events.rows.length === 0) return <EmptyState icon={CalendarX2} title="Không có sự kiện nào trong nhiệm kỳ" />
  return (
    <>
      <motion.ul key={events.page} variants={listVariants} initial="initial" animate="animate" aria-label="Sự kiện trong nhiệm kỳ" className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {events.rows.map((event) => (
          <EventCard key={event.id} event={event} />
        ))}
      </motion.ul>
      <Pagination page={events.page} totalPages={events.totalPages} onPageChange={events.setPage} />
    </>
  )
}

function LedgerTab({ vm }: { vm: TermDetailViewModel }) {
  const ledger = vm.ledger
  if (!ledger.fundId) return <EmptyState icon={ReceiptText} title="CLB chưa có Quỹ chung" />
  if (ledger.loading) return <Skeleton role="status" aria-label="Đang tải sổ quỹ" className="h-48 rounded-2xl" />
  if (ledger.error) return <ErrorState error={ledger.error} onRetry={ledger.refetch} />
  return (
    <div className="space-y-3">
      {ledger.rows.length === 0 ? (
        <EmptyState icon={ReceiptText} title="Không có giao dịch nào trong nhiệm kỳ" />
      ) : (
        <ul aria-label="Sổ Quỹ chung trong nhiệm kỳ" className="divide-y rounded-2xl border bg-card p-1 shadow-sm">
          {ledger.rows.map((entry) => (
            <li key={entry.id}>
              <div className="flex items-start justify-between gap-3 p-3">
                <div className="min-w-0"><p className="text-sm font-semibold break-words">{entry.description}</p><p className="text-xs text-muted-foreground">{formatDate(entry.occurredOn ?? entry.createdAt)} · {entry.proposer.fullName}</p></div>
                <p className="shrink-0 text-sm font-bold tabular-nums">{entry.flow === 'IN' ? '+' : '−'}{formatMoney(entry.amount)}</p>
              </div>
            </li>
          ))}
        </ul>
      )}
      <Pagination page={ledger.page} totalPages={ledger.totalPages} onPageChange={ledger.setPage} />
    </div>
  )
}

/** FR-TERM-08: tra cứu nhiệm kỳ đã qua: cơ cấu, chức vụ, sự kiện và sổ quỹ; mọi thành viên xem được. */
export function TermDetailPage() {
  const vm = useTermDetailViewModel()
  const term = vm.term
  return (
    <div>
      <Link to={`/clubs/${encodeURIComponent(vm.clubId)}/terms`} className="mb-3 inline-flex items-center gap-1.5 text-sm font-semibold text-muted-foreground hover:text-foreground">
        <ArrowLeft aria-hidden className="size-4" />
        Nhiệm kỳ
      </Link>
      <PageHeader
        eyebrow={vm.clubName}
        title={term?.name ?? 'Nhiệm kỳ'}
        actions={
          term && (
            <>
              <Badge tone="neutral">{termPeriod(term)}</Badge>
              <Badge tone={termStatusDisplay[term.status].tone}>
                {termStatusDisplay[term.status].label}
              </Badge>
            </>
          )
        }
      />
      {vm.loading && <Skeleton role="status" aria-label="Đang tải nhiệm kỳ" className="h-64 rounded-2xl" />}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {vm.overview?.capturedAt && <p className="mb-4 text-sm text-muted-foreground">Lịch sử ghi nhận ngày {formatDateTime(vm.overview.capturedAt)}. Giao dịch ghi sổ sau thời điểm này không làm thay đổi snapshot.</p>}
      {vm.overview && (
        <Tabs value={vm.tab} onValueChange={vm.setTab}>
          <TabsBar aria-label="Tra cứu nhiệm kỳ" active={vm.tab} items={vm.tabs} />
          <TabsContent value="structure" className="pt-5">
            <StructureTab overview={vm.overview} />
          </TabsContent>
          <TabsContent value="positions" className="pt-5">
            <HolderList holders={[...vm.overview.board, ...vm.overview.departments.flatMap((department) => department.holders)]} label="Chức vụ trong nhiệm kỳ" />
          </TabsContent>
          <TabsContent value="events" className="pt-5">
            <EventsTab vm={vm} />
          </TabsContent>
          <TabsContent value="ledger" className="pt-5">
            <LedgerTab vm={vm} />
          </TabsContent>
        </Tabs>
      )}
    </div>
  )
}
