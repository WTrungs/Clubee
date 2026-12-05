import { CircleCheck, Landmark, ListChecks, Undo2 } from 'lucide-react'
import type { ReactNode } from 'react'
import { cn } from '@/shared/lib/cn'
import { Button } from '@/shared/ui/Button'
import type { FundDetail } from '../model/financeTypes'
import type { FundPanelViewModel } from '../viewModel/useFundPanelViewModel'

interface StepSpec {
  key: string
  done: boolean | null
  title: string
  detail: string
  action?: ReactNode
}

function Step({ index, step }: { index: number; step: StepSpec }) {
  return (
    <li className="flex flex-col gap-3 py-3 first:pt-0 last:pb-0 sm:flex-row sm:items-center">
      <div className="flex min-w-0 flex-1 items-start gap-3">
        {step.done ? (
          <CircleCheck aria-label="Đã xong" className="mt-0.5 size-6 shrink-0 text-status-success" />
        ) : (
          <span
            className={cn(
              'mt-0.5 flex size-6 shrink-0 items-center justify-center rounded-full border-2 text-xs font-bold',
              step.done === false ? 'border-status-warning text-status-warning' : 'border-border text-muted-foreground',
            )}
          >
            <span aria-hidden>{index}</span>
            {step.done === false && <span className="sr-only">Chưa xong</span>}
          </span>
        )}
        <div className="min-w-0">
          <p className="font-semibold">{step.title}</p>
          <p className="text-sm text-muted-foreground">{step.detail}</p>
        </div>
      </div>
      {step.action && <div className="shrink-0 pl-9 sm:pl-0">{step.action}</div>}
    </li>
  )
}

export function SettleChecklist({ fund, vm }: { fund: FundDetail; vm: FundPanelViewModel }) {
  const pending = fund.pendingCount
  const advances = fund.openAdvanceCount
  const blocked = (pending ?? 0) > 0 || (advances ?? 0) > 0
  const steps: StepSpec[] = [
    ...(pending !== null
      ? [
          {
            key: 'pending',
            done: pending === 0,
            title: 'Xử lý các khoản chi còn mở',
            detail: pending === 0 ? 'Không còn khoản chờ duyệt hay chờ ghi sổ.' : `Còn ${pending} khoản chờ duyệt hoặc chờ ghi sổ. Ghi sổ, từ chối hoặc hủy từng khoản.`,
            action: pending > 0 && (
              <Button size="sm" variant="outline" onClick={vm.showPendingRequests}>
                Xem khoản chi
              </Button>
            ),
          },
        ]
      : []),
    ...(advances !== null
      ? [
          {
            key: 'advances',
            done: advances === 0,
            title: 'Quyết toán các tạm ứng',
            detail: advances === 0 ? 'Không còn tạm ứng đang mở.' : `Còn ${advances} tạm ứng chưa quyết toán xong.`,
            action: advances > 0 && vm.canViewAdvances && (
              <Button size="sm" variant="outline" onClick={() => vm.setTab('advances')}>
                Xem tạm ứng
              </Button>
            ),
          },
        ]
      : []),
    {
      key: 'refund',
      done: null,
      title: 'Hoàn trả tiền đã thu nếu cần',
      detail: 'Ví dụ trả lại tiền vé, tài trợ. Ghi thành khoản chi hạng mục Hoàn trả, duyệt và ghi sổ như khoản chi thường.',
      action: vm.canProposeExpense && (
        <Button size="sm" variant="outline" onClick={vm.openPropose}>
          <Undo2 aria-hidden />
          Ghi hoàn trả
        </Button>
      ),
    },
    {
      key: 'settle',
      done: null,
      title: 'Quyết toán quỹ',
      detail: vm.canSettle
        ? 'Số dư còn lại chuyển về Quỹ chung; sau đó quỹ không nhận thêm giao dịch.'
        : blocked
          ? 'Mở được khi không còn khoản chi hay tạm ứng đang mở. Thủ quỹ thực hiện.'
          : 'Thủ quỹ quyết toán; số dư còn lại chuyển về Quỹ chung.',
      action: vm.canSettle && (
        <Button size="sm" onClick={vm.openSettle}>
          <Landmark aria-hidden />
          Quyết toán quỹ
        </Button>
      ),
    },
  ]
  return (
    <section aria-label="Việc cần xong trước khi quyết toán" className="rounded-2xl border bg-card p-4 shadow-sm sm:p-5">
      <h2 className="flex items-center gap-2 font-bold">
        <ListChecks aria-hidden className="size-5 text-muted-foreground" />
        Việc cần xong trước khi quyết toán
      </h2>
      <p className="mt-1 text-sm text-muted-foreground">Sự kiện đã hủy: quỹ không nhận khoản chi hay tạm ứng mới, trừ khoản Hoàn trả.</p>
      <ol className="mt-4 divide-y">
        {steps.map((step, index) => (
          <Step key={step.key} index={index + 1} step={step} />
        ))}
      </ol>
    </section>
  )
}
