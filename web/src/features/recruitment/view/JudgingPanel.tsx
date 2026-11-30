import { ClipboardCheck, ClipboardPen } from 'lucide-react'
import { useId } from 'react'
import { RELATION_NOTE_MAX, SCORECARD_COMMENT_MAX } from '@/shared/lib/recruitmentRules'
import { cn } from '@/shared/lib/cn'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { FormAlert } from '@/shared/ui/FormAlert'
import { FormField } from '@/shared/ui/FormField'
import { Input, Textarea } from '@/shared/ui/Input'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import { Skeleton } from '@/shared/ui/Skeleton'
import { EmptyState, ErrorState } from '@/shared/ui/StateViews'
import type { JudgeConclusion, JudgingRow, RecruitmentDetail, ScoreCriterion } from '../model/recruitmentTypes'
import { choicesText } from '../viewModel/recruitmentDisplay'
import { CONCLUSION_DISPLAY, judgingStatus, useJudgingViewModel, useScorecardFormViewModel } from '../viewModel/useScorecardViewModels'

function ChoiceButtons<T extends string | boolean>({ label, options, value, onChange, error }: { label: string; options: Array<{ value: T; label: string }>; value: T | null; onChange: (value: T) => void; error?: string }) {
  return (
    <div className="space-y-1.5">
      <div role="radiogroup" aria-label={label} className={cn('grid gap-2', options.length === 3 ? 'grid-cols-3' : 'grid-cols-2')}>
        {options.map((option) => (
          <button
            key={String(option.value)}
            type="button"
            role="radio"
            aria-checked={value === option.value}
            onClick={() => onChange(option.value)}
            className={cn('min-h-11 rounded-lg border px-3 text-sm font-semibold transition-colors duration-150', value === option.value ? 'border-primary bg-primary/10 text-primary' : 'bg-card text-muted-foreground hover:bg-muted/60')}
          >
            {option.label}
          </button>
        ))}
      </div>
      {error && <p className="text-sm text-destructive">{error}</p>}
    </div>
  )
}

function ScorecardForm({ clubId, recruitmentId, row, criteria, onClose }: { clubId: string; recruitmentId: string; row: JudgingRow; criteria: ScoreCriterion[]; onClose: () => void }) {
  const vm = useScorecardFormViewModel(clubId, recruitmentId, row, criteria, onClose)
  const formId = useId()
  const declaring = vm.step === 'declare'
  return (
    <SheetContent
      title={`Phiếu chấm: ${row.application.applicant.fullName}`}
      description={`Vòng ${row.roundName} · nguyện vọng ${choicesText(row.application.choices)}.`}
      footer={
        <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          <Button variant="ghost" onClick={onClose} disabled={vm.pending}>
            Hủy bỏ
          </Button>
          <Button type="submit" form={formId} loading={vm.pending}>
            {declaring ? 'Gửi khai báo' : vm.editing ? 'Lưu phiếu' : 'Nộp phiếu'}
          </Button>
        </div>
      }
    >
      <div className="space-y-5 p-5">
        <section aria-label="Câu trả lời của ứng viên" className="space-y-2 rounded-xl bg-muted/60 p-3">
          {row.application.answers.length === 0 ? (
            <p className="text-sm text-muted-foreground">Đơn chỉ gồm nguyện vọng ban.</p>
          ) : (
            row.application.answers.map((answer) => (
              <div key={answer.questionId} className="text-sm">
                <p className="font-semibold">{answer.question}</p>
                <p className="whitespace-pre-line text-muted-foreground [overflow-wrap:anywhere]">{answer.text || 'Không trả lời.'}</p>
              </div>
            ))
          )}
        </section>
        <form
          id={formId}
          noValidate
          className="space-y-4"
          onSubmit={(event) => {
            event.preventDefault()
            if (declaring) vm.submitDeclaration()
            else vm.submitScorecard()
          }}
        >
          {declaring ? (
            <>
              <p className="text-sm">Trước khi chấm, khai bạn có quan hệ cá nhân (bạn thân, người nhà, cùng phòng…) với ứng viên không. Khai có quan hệ thì không chấm đơn này và không đổi lại được.</p>
              <ChoiceButtons
                label="Quan hệ với ứng viên"
                options={[
                  { value: false, label: 'Không có quan hệ' },
                  { value: true, label: 'Có quan hệ' },
                ]}
                value={vm.related}
                onChange={vm.setRelated}
                error={vm.declarationErrors.related}
              />
              {vm.related && (
                <FormField label="Quan hệ thế nào" required error={vm.declarationErrors.note}>
                  <Textarea rows={2} maxLength={RELATION_NOTE_MAX} value={vm.note} onChange={(event) => vm.setNote(event.target.value)} />
                </FormField>
              )}
            </>
          ) : (
            <>
              <fieldset className="space-y-3">
                <legend className="text-sm font-semibold">Điểm theo tiêu chí</legend>
                {criteria.map((criterion, index) => (
                  <FormField key={criterion.id} label={`${criterion.name} (tối đa ${criterion.maxScore})`} required error={vm.scoreErrors[index]}>
                    <Input inputMode="numeric" maxLength={3} className="tabular-nums" value={vm.scores[index] ?? ''} onChange={(event) => vm.setScore(index, event.target.value)} />
                  </FormField>
                ))}
                <p className="rounded-lg bg-primary/5 p-2.5 text-sm">
                  Tổng quy ra thang 100: <span className="font-bold tabular-nums">{vm.percent ?? '—'}</span>
                </p>
              </fieldset>
              <FormField label="Nhận xét" error={vm.commentError}>
                <Textarea rows={3} maxLength={SCORECARD_COMMENT_MAX} value={vm.comment} onChange={(event) => vm.setComment(event.target.value)} />
              </FormField>
              <ChoiceButtons<JudgeConclusion>
                label="Kết luận"
                options={(['PASS', 'CONSIDER', 'FAIL'] as const).map((value) => ({ value, label: CONCLUSION_DISPLAY[value].label }))}
                value={vm.conclusion}
                onChange={vm.setConclusion}
                error={vm.conclusionError}
              />
            </>
          )}
          <FormAlert message={vm.error} />
        </form>
      </div>
    </SheetContent>
  )
}

/** FR-REC-06: giám khảo khai quan hệ rồi chấm từng đơn đang ở vòng hiện tại; không thấy liên hệ, MSSV. */
export function JudgingPanel({ clubId, recruitment, active }: { clubId: string; recruitment: RecruitmentDetail; active: boolean }) {
  const vm = useJudgingViewModel(clubId, recruitment, active)
  return (
    <div className="space-y-4">
      {vm.criteria.length > 0 && (
        <p className="text-sm text-muted-foreground">
          Tiêu chí: {vm.criteria.map((criterion) => `${criterion.name} (${criterion.maxScore})`).join(', ')}. Tổng quy ra thang 100; sửa phiếu được tới khi ban chủ nhiệm ghi kết quả vòng.
        </p>
      )}
      {vm.loading ? (
        <Skeleton role="status" aria-label="Đang tải đơn cần chấm" className="h-40 rounded-2xl" />
      ) : vm.error ? (
        <ErrorState error={vm.error} onRetry={vm.refetch} />
      ) : vm.rows.length === 0 ? (
        <EmptyState icon={ClipboardCheck} title="Chưa có đơn nào cần chấm" />
      ) : (
        <ul aria-label="Đơn cần chấm" className="divide-y rounded-2xl border bg-card shadow-sm">
          {vm.rows.map((row) => {
            const status = judgingStatus(row)
            const name = row.application.applicant.fullName
            return (
              <li key={row.application.id} className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
                <div className="min-w-0 space-y-1">
                  <p className="font-semibold">{name}</p>
                  <p className="text-xs text-muted-foreground">
                    Vòng {row.roundName} · {choicesText(row.application.choices)}
                  </p>
                  <div className="flex flex-wrap items-center gap-1.5">
                    <Badge tone={status.tone}>{status.label}</Badge>
                    {row.myScorecard?.conclusion && <Badge tone={CONCLUSION_DISPLAY[row.myScorecard.conclusion].tone}>{CONCLUSION_DISPLAY[row.myScorecard.conclusion].label}</Badge>}
                  </div>
                </div>
                {row.allowedActions.length > 0 && (
                  <Button size="sm" variant={row.myScorecard?.submittedAt ? 'outline' : 'primary'} onClick={() => vm.open(row)} aria-label={`${row.allowedActions.includes('DECLARE') ? 'Khai quan hệ' : row.myScorecard?.submittedAt ? 'Sửa phiếu' : 'Chấm phiếu'}: ${name}`}>
                    <ClipboardPen aria-hidden />
                    {row.allowedActions.includes('DECLARE') ? 'Khai quan hệ' : row.myScorecard?.submittedAt ? 'Sửa phiếu' : 'Chấm phiếu'}
                  </Button>
                )}
              </li>
            )
          })}
        </ul>
      )}
      <Sheet open={vm.target !== null} onOpenChange={(open) => !open && vm.close()}>
        {vm.target && <ScorecardForm key={`${vm.target.application.id}-${String(vm.target.related)}`} clubId={clubId} recruitmentId={recruitment.id} row={vm.target} criteria={vm.criteria} onClose={vm.close} />}
      </Sheet>
    </div>
  )
}
