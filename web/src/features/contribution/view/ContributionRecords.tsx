import { Award } from 'lucide-react'
import { Link } from 'react-router'
import { Stat } from '@/features/report/view/ReportBlocks'
import { formatDateTime } from '@/shared/format/formatDate'
import { formatPoints } from '@/shared/lib/contributionRules'
import { cn } from '@/shared/lib/cn'
import { Badge } from '@/shared/ui/Badge'
import { EmptyState } from '@/shared/ui/StateViews'
import type { ContributionSummary } from '../model/contributionTypes'
import { recordLink, SOURCE_LABELS } from '../viewModel/contributionDisplay'

/** Tổng điểm, điểm theo nguồn và từng bản ghi kèm nguồn (FR-KPI-04). */
export function ContributionSummaryView({ summary, clubId }: { summary: ContributionSummary; clubId: string }) {
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-[repeat(auto-fit,minmax(9rem,1fr))] gap-3">
        <Stat label="Tổng trong kỳ" value={formatPoints(summary.total)} tone={summary.total < 0 ? 'danger' : summary.total > 0 ? 'success' : undefined} />
        {summary.bySource.map((row) => (
          <Stat key={row.source} label={SOURCE_LABELS[row.source]} value={formatPoints(row.points)} hint={`${row.count} lần`} />
        ))}
      </div>
      {summary.records.length === 0 ? (
        <EmptyState icon={Award} title="Chưa có điểm trong kỳ" />
      ) : (
        <ul className="space-y-2" aria-label="Bản ghi điểm">
          {summary.records.map((record) => {
            const link = recordLink(record, clubId)
            return (
              <li key={record.id} className="flex items-start justify-between gap-3 rounded-2xl border bg-card p-4 text-sm shadow-sm">
                <span className="min-w-0 flex-1 space-y-1">
                  <span className="flex flex-wrap items-center gap-1.5">
                    <Badge tone="neutral">{SOURCE_LABELS[record.source]}</Badge>
                    {record.refLabel === SOURCE_LABELS[record.source] ? null : link ? (
                      <Link to={link} className="font-semibold [overflow-wrap:anywhere] hover:text-primary">
                        {record.refLabel}
                      </Link>
                    ) : (
                      <span className="font-semibold [overflow-wrap:anywhere]">{record.refLabel}</span>
                    )}
                  </span>
                  <span className="block text-muted-foreground [overflow-wrap:anywhere]">
                    {record.detail}
                    {record.reason ? `: ${record.reason}` : ''}
                  </span>
                  <span className="block text-xs text-muted-foreground">
                    {formatDateTime(record.at)}
                    {record.adjustedBy ? ` - ${record.adjustedBy.fullName} điều chỉnh` : ''}
                  </span>
                </span>
                <span className={cn('shrink-0 text-lg leading-tight font-bold tabular-nums', record.points < 0 ? 'text-status-danger' : 'text-status-success')}>{formatPoints(record.points)}</span>
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}
