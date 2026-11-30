import { History, PencilLine } from 'lucide-react'
import { formatDateTime } from '@/shared/format/formatDate'
import { formatPoints } from '@/shared/lib/contributionRules'
import { Button } from '@/shared/ui/Button'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input } from '@/shared/ui/Input'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import { RULE_FIELDS, ruleValue } from '../viewModel/contributionDisplay'
import { useContributionRulesViewModel } from '../viewModel/useContributionRulesViewModel'

/** FR-KPI-01: quy tắc điểm hiện hành và lịch sử; ban chủ nhiệm sửa, quy tắc mới không tính lại điểm cũ. */
export function ContributionRulesPanel() {
  const vm = useContributionRulesViewModel()
  if (vm.error) return <ErrorState error={vm.error} onRetry={vm.retry} />
  if (vm.loading || !vm.view || !vm.values) {
    return (
      <div role="status" aria-label="Đang tải quy tắc điểm">
        <Skeleton className="h-64 w-full rounded-2xl" />
      </div>
    )
  }
  const view = vm.view
  const values = vm.values
  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <p className="text-sm text-muted-foreground">
          {view.current ? `Áp dụng từ ${formatDateTime(view.current.effectiveFrom)}, do ${view.current.createdBy.fullName} lưu.` : 'CLB chưa đặt quy tắc: mọi mức là 0, chưa tính điểm.'}
        </p>
        {vm.canEdit && !vm.editing && (
          <Button variant="outline" onClick={vm.startEdit} className="shrink-0">
            <PencilLine aria-hidden />
            Sửa quy tắc
          </Button>
        )}
      </div>
      <ConflictBanner show={vm.conflict} onReload={vm.reload} message="Quy tắc điểm vừa được người khác lưu. Tải lại để xem bản mới nhất." />
      <form
        noValidate
        aria-label="Quy tắc điểm"
        onSubmit={(event) => {
          event.preventDefault()
          vm.submit()
        }}
        className="space-y-5"
      >
        {RULE_FIELDS.map((group, index) => (
          <div key={group.group} role="group" aria-labelledby={`rule-group-${index}`} className="space-y-3 rounded-2xl border bg-card p-4 shadow-sm">
            <h3 id={`rule-group-${index}`} className="text-sm font-bold">
              {group.group}
            </h3>
            <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
              {group.fields.map((field) =>
                vm.editing ? (
                  <FormField key={field.path} label={field.label} error={vm.errors[field.path]}>
                    <Input inputMode="text" autoComplete="off" className="tabular-nums" value={values[field.path]} onChange={(event) => vm.setValue(field.path, event.target.value)} />
                  </FormField>
                ) : (
                  <div key={field.path} className="rounded-xl bg-muted/60 p-3">
                    <p className="text-xs font-semibold text-muted-foreground">{field.label}</p>
                    <p className="text-lg font-bold tabular-nums">{formatPoints(ruleValue(view.rules, field.path))}</p>
                  </div>
                ),
              )}
            </div>
          </div>
        ))}
        {vm.editing && (
          <div className="space-y-3">
            <FormAlert message={vm.errorMessage} />
            <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
              <Button type="button" variant="ghost" onClick={vm.cancel} disabled={vm.pending}>
                Hủy bỏ
              </Button>
              <Button type="submit" loading={vm.pending} disabled={!vm.changed || vm.conflict}>
                Lưu quy tắc
              </Button>
            </div>
          </div>
        )}
      </form>
      {view.history.length > 0 && (
        <section aria-labelledby="rule-history" className="space-y-2">
          <h3 id="rule-history" className="flex items-center gap-2 text-sm font-bold">
            <History aria-hidden className="size-4 text-muted-foreground" />
            Các bộ quy tắc trước ({view.history.length})
          </h3>
          <ul className="space-y-2" aria-label="Các bộ quy tắc trước">
            {view.history.map((set) => (
              <li key={set.id} className="space-y-2 rounded-xl bg-muted/60 p-3 text-sm">
                <p>
                  <span className="font-semibold">Áp dụng từ {formatDateTime(set.effectiveFrom)}</span>
                  <span className="text-muted-foreground"> - {set.createdBy.fullName} lưu</span>
                </p>
                <ul className="flex flex-wrap gap-1.5" aria-label="Mức điểm">
                  {RULE_FIELDS.flatMap((group) => group.fields).map((field) => (
                    <li key={field.path} className="rounded-full bg-card px-2.5 py-0.5 text-xs">
                      {field.label} <span className="font-semibold tabular-nums">{formatPoints(ruleValue(set.rules, field.path))}</span>
                    </li>
                  ))}
                </ul>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
