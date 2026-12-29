import { getErrorMessage } from '@/api/apiError'
import { formatDateTime } from '@/shared/format/formatDate'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { NativeSelect } from '@/shared/ui/Input'
import { SearchInput, Pagination } from '@/shared/ui/ListControls'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Sheet, SheetContent } from '@/shared/ui/Sheet'
import { ErrorState } from '@/shared/ui/StateViews'
import { usePresidencyTransfersViewModel } from '../viewModel/usePresidencyTransfersViewModel'

export function PresidencyTransfersPage() {
  const vm = usePresidencyTransfersViewModel()
  return (
    <div>
      <PageHeader eyebrow="Quản trị hệ thống" title="Chuyển quyền chủ nhiệm" />
      <SearchInput label="Tìm yêu cầu" placeholder="Tìm theo mã CLB, người gửi hoặc lý do…" value={vm.keyword} onValueChange={vm.setKeyword} />
      {vm.loading && <p role="status" className="my-4">Đang tải yêu cầu…</p>}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {!vm.loading && !vm.error && vm.rows.length === 0 && <p className="my-4 text-muted-foreground">Không có yêu cầu chờ xử lý phù hợp.</p>}
      <ul aria-label="Yêu cầu chuyển quyền" className="my-4 space-y-3">
        {vm.rows.map((item) => <li key={item.id} className="space-y-2 rounded-2xl border bg-card p-4 [overflow-wrap:anywhere]">
          <h2 className="font-semibold">CLB: {item.clubId}</h2>
          <p className="text-sm text-muted-foreground">Người gửi: {item.requestedBy} · {formatDateTime(item.createdAt)}</p>
          <p className="whitespace-pre-wrap">{item.reason}</p>
          <Button variant="outline" onClick={() => vm.open(item)}>Xử lý yêu cầu</Button>
        </li>)}
      </ul>
      <Pagination page={vm.page} totalPages={vm.totalPages} onPageChange={vm.setPage} />
      <Sheet open={vm.request !== null} onOpenChange={(open) => { if (!open) vm.close() }}>
        <SheetContent title="Xử lý yêu cầu chuyển quyền" description={vm.request ? `CLB: ${vm.request.clubId}` : undefined}>
          <div className="space-y-4 p-5 [overflow-wrap:anywhere]">
            <p className="whitespace-pre-wrap">{vm.request?.reason}</p>
            <ConflictBanner show={vm.conflict} onReload={vm.reload} />
            {vm.processingError && !vm.conflict && <p role="alert" className="text-sm text-destructive">{getErrorMessage(vm.processingError)}</p>}
            {vm.candidatesLoading && <p role="status">Đang tải ứng viên…</p>}
            {vm.candidatesError && <ErrorState error={vm.candidatesError} onRetry={vm.retryCandidates} />}
            {!vm.candidatesLoading && !vm.candidatesError && vm.candidates.length === 0 && <p>Không có thành viên Chính thức để chọn.</p>}
            <label className="block space-y-2"><span className="text-sm font-medium">Chủ nhiệm mới</span>
              <NativeSelect value={vm.candidateId} onChange={(event) => vm.setCandidateId(event.target.value)} disabled={vm.pending || vm.candidatesLoading || !!vm.candidatesError || vm.conflict}>
                <option value="">Chọn thành viên Chính thức</option>
                {vm.candidates.map((item) => <option key={item.accountId} value={item.accountId}>{item.fullName} ({item.accountId})</option>)}
              </NativeSelect>
            </label>
            <Button disabled={!vm.candidate || vm.pending || vm.conflict || !!vm.candidatesError} onClick={() => vm.setConfirming(true)}>Chuyển quyền chủ nhiệm</Button>
          </div>
        </SheetContent>
      </Sheet>
      <ConfirmDialog open={vm.confirming} onOpenChange={vm.setConfirming} title="Xác nhận chuyển quyền chủ nhiệm" description={`Chọn ${vm.candidate?.fullName ?? ''} làm chủ nhiệm mới. Hệ thống sẽ kiểm tra lại điều kiện và thông báo tới toàn CLB.`} confirmLabel="Xác nhận chuyển quyền" pending={vm.pending} onConfirm={vm.submit} />
    </div>
  )
}
