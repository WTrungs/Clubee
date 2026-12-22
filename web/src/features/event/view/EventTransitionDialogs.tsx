import { useId, useState } from 'react'
import { formatMoney } from '@/shared/format/formatMoney'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { Dialog, DialogContent } from '@/shared/ui/Dialog'
import { FormField } from '@/shared/ui/FormField'
import { NativeSelect } from '@/shared/ui/Input'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { Skeleton } from '@/shared/ui/Skeleton'
import { selectableLead } from '../viewModel/eventDisplay'
import type { EventDetailViewModel } from '../viewModel/useEventDetailViewModel'

function ApproveForm({ vm }: { vm: EventDetailViewModel }) {
  const formId = useId()
  const proposer = vm.event?.proposer
  const [leadUserId, setLeadUserId] = useState(proposer?.id ?? '')
  const selected = selectableLead(vm.leadCandidates, leadUserId)
  const proposerEligible = vm.leadCandidates.some((candidate) => candidate.id === proposer?.id)
  const hint = vm.leadCandidatesLoading || vm.leadCandidatesError || proposerEligible ? undefined : 'Người đề xuất không còn đủ điều kiện, hãy chọn người khác.'

  return (
    <DialogContent
      title="Duyệt đề xuất"
      description="Sự kiện chuyển sang Đã duyệt. Người đề xuất mặc định làm Trưởng BTC; nếu không đủ điều kiện, chọn người khác."
      footer={
        <>
          <Button variant="ghost" onClick={vm.closeDialog} disabled={vm.transitionPending}>
            Hủy bỏ
          </Button>
          <Button type="submit" form={formId} loading={vm.transitionPending} disabled={vm.leadCandidatesLoading || selected === ''}>
            Duyệt sự kiện
          </Button>
        </>
      }
    >
      <form
        id={formId}
        onSubmit={(event) => {
          event.preventDefault()
          if (selected) vm.confirmTransition({ leadUserId: selected })
        }}
      >
        <FormField label="Trưởng BTC" required hint={hint} error={vm.leadCandidatesError ?? undefined}>
          <NativeSelect value={selected} onChange={(event) => setLeadUserId(event.target.value)} disabled={vm.leadCandidatesLoading || vm.transitionPending}>
            <option value="">{vm.leadCandidatesLoading ? 'Đang tải…' : 'Chọn Trưởng BTC…'}</option>
            {vm.leadCandidates.map((candidate) => (
              <option key={candidate.id} value={candidate.id}>
                {candidate.fullName}
                {candidate.id === proposer?.id ? ' (người đề xuất)' : candidate.departmentName ? ` - Ban ${candidate.departmentName}` : ''}
              </option>
            ))}
          </NativeSelect>
        </FormField>
      </form>
    </DialogContent>
  )
}

function CancelFundSummary({ vm }: { vm: EventDetailViewModel }) {
  if (vm.cancelFundLoading) return <Skeleton className="h-28 w-full rounded-xl" />
  if (vm.cancelFundError) {
    return (
      <div role="alert" className="flex flex-col gap-2 rounded-xl border border-destructive/30 bg-status-danger-soft p-3 text-sm sm:flex-row sm:items-center">
        <p className="flex-1 text-status-danger">Không tải được tóm tắt quỹ: {vm.cancelFundError}</p>
        <Button variant="outline" size="sm" onClick={vm.retryCancelFund} className="self-start sm:self-auto">
          Thử lại
        </Button>
      </div>
    )
  }
  const fund = vm.cancelFund
  if (!fund) return null
  const pendingText = fund.pendingAmount ? `${fund.pendingCount} khoản, ${formatMoney(fund.pendingAmount)}` : `${fund.pendingCount} khoản`
  const rows: Array<[string, string]> = [
    ['Đã thu', formatMoney(fund.income)],
    ['Đã chi', formatMoney(fund.expense)],
    ['Số dư', formatMoney(fund.balance)],
    ...(fund.pendingCount !== null ? ([['Khoản chi chờ duyệt, chờ ghi sổ', pendingText]] as Array<[string, string]>) : []),
    ['Tạm ứng đang mở', `${fund.openAdvanceCount}`],
  ]
  return (
    <section aria-label="Quỹ sự kiện" className="space-y-3 rounded-xl border bg-muted/40 p-3 text-sm">
      <dl className="grid grid-cols-1 gap-x-4 gap-y-2 sm:grid-cols-2">
        {rows.map(([label, value]) => (
          <div key={label} className="min-w-0">
            <dt className="text-xs text-muted-foreground">{label}</dt>
            <dd className="font-medium tabular-nums">{value}</dd>
          </div>
        ))}
      </dl>
      <p className="text-muted-foreground">
        Sau khi hủy, quỹ không nhận khoản chi hay tạm ứng mới, trừ khoản Hoàn trả. Khoản đã duyệt vẫn ghi sổ hoặc hủy được, tạm ứng vẫn quyết toán được. Xử lý xong
        thì quyết toán để chuyển số dư về Quỹ chung.
      </p>
    </section>
  )
}

/** Hộp thoại chuyển trạng thái: duyệt (FR-EVT-03), từ chối và hủy bắt buộc lý do (FR-EVT-03, 15), đóng sự kiện (FR-EVT-16). */
export function EventTransitionDialogs({ vm }: { vm: EventDetailViewModel }) {
  return (
    <>
      <Dialog open={vm.dialog === 'APPROVE'} onOpenChange={(open) => !open && vm.closeDialog()}>
        {vm.dialog === 'APPROVE' && <ApproveForm vm={vm} />}
      </Dialog>
      <ReasonDialog
        open={vm.dialog === 'REJECT'}
        onOpenChange={(open) => !open && vm.closeDialog()}
        title="Từ chối đề xuất"
        description="Đề xuất quay về Dự thảo. Người đề xuất sẽ thấy lý do để chỉnh sửa và gửi lại."
        confirmLabel="Từ chối"
        confirmVariant="destructive"
        pending={vm.transitionPending}
        onConfirm={(reason) => vm.confirmTransition({ reason })}
      />
      <ReasonDialog
        open={vm.dialog === 'CANCEL'}
        onOpenChange={(open) => !open && vm.closeDialog()}
        title="Hủy sự kiện"
        description="Đã hủy là điểm cuối, không khôi phục được. Người đăng ký và BTC sẽ được thông báo; danh sách vẫn được giữ."
        label="Lý do hủy"
        confirmLabel="Hủy sự kiện"
        dismissLabel="Giữ sự kiện"
        confirmVariant="destructive"
        pending={vm.transitionPending}
        onConfirm={(reason) => vm.confirmTransition({ reason })}
      >
        <CancelFundSummary vm={vm} />
      </ReasonDialog>
      <ConfirmDialog
        open={vm.dialog === 'CLOSE'}
        onOpenChange={(open) => !open && vm.closeDialog()}
        title="Đóng sự kiện"
        description="Mọi chức vụ trong sự kiện hết hiệu lực và hồ sơ sự kiện chuyển sang chỉ đọc. Đã đóng thì không mở lại được."
        confirmLabel="Đóng sự kiện"
        pending={vm.transitionPending}
        onConfirm={() => vm.confirmTransition({})}
      />
    </>
  )
}
