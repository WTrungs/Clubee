import { Button } from '@/shared/ui/Button'
import { ReasonDialog } from '@/shared/ui/ReasonDialog'
import { useRequestPresidencyTransferViewModel } from '../viewModel/useRequestPresidencyTransferViewModel'

export function RequestPresidencyTransfer() {
  const vm = useRequestPresidencyTransferViewModel()
  if (!vm.allowed) return null
  return (
    <section className="my-5 rounded-2xl border bg-card p-5" aria-label="Chuyển quyền chủ nhiệm">
      <h2 className="font-semibold">Yêu cầu chuyển quyền chủ nhiệm</h2>
      <p className="my-3 text-sm text-muted-foreground">Dành cho trường hợp mọi người giữ role có cả quyền Sửa role và Gán chức vụ không đăng nhập quá 30 ngày. Admin sẽ kiểm tra và chọn chủ nhiệm mới.</p>
      <Button variant="outline" onClick={() => vm.setOpen(true)}>Gửi yêu cầu chuyển quyền</Button>
      <ReasonDialog open={vm.open} onOpenChange={vm.setOpen} title="Yêu cầu chuyển quyền chủ nhiệm" description={vm.clubName} confirmLabel="Gửi yêu cầu" pending={vm.pending} minLength={5} maxLength={500} onConfirm={vm.submit}>
        {vm.error && <p role="alert" className="text-sm text-destructive">{vm.error}</p>}
      </ReasonDialog>
    </section>
  )
}
