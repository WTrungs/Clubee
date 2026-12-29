import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocalSearchParams } from 'expo-router'
import { useRef, useState } from 'react'
import { Text, TouchableOpacity, View } from 'react-native'
import { ApiError, blockingError, getErrorMessage, isConflict, isForbidden } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import type { FileRef, PickedFile } from '@/api/commonTypes'
import { firstRouteParam } from '@/shared/lib/firstRouteParam'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { formatDateTime } from '@/shared/format/formatDate'
import { formatFileSize, validateUploadFile } from '@/shared/lib/validateUploadFile'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { BottomSheet } from '@/shared/ui/BottomSheet'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ConfirmDialog } from '@/shared/ui/Dialogs'
import { FilePickerButton } from '@/shared/ui/FilePickerButton'
import { FormAlert, FormField, Input } from '@/shared/ui/Input'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ErrorState, LoadingBlock, RefreshNotice } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'
import { taskRepository } from '../model/taskRepository'
import { saveTaskAttachment } from '../viewModel/saveTaskAttachment'
import type { TaskComment } from '../model/taskTypes'
import { taskPriorities, taskStatuses } from '../viewModel/taskDisplay'

/** Giới hạn ghi chú nộp kết quả của máy chủ. */
const NOTE_MAX = 3000

/** Mất mạng thì giữ tệp đã tải để gửi lại; máy chủ từ chối thì tệp đó có thể không còn dùng được, lần sau tải mới. */
function forgetRejectedUploads(error: unknown, uploaded: Map<string, string>) {
  if (!(error instanceof ApiError) || error.status !== 0) uploaded.clear()
}

function FileNames({ files, onDownload, downloading }: {
  files: FileRef[]
  onDownload: (file: FileRef) => void
  downloading: boolean
}) {
  const { colors } = useAppTheme()
  return <View className="gap-1">{files.map((file) => (
    <TouchableOpacity
      key={file.id}
      accessibilityRole="button"
      accessibilityLabel={"Tải tệp " + file.name}
      disabled={downloading}
      onPress={() => onDownload(file)}
      style={{ minHeight: 44, justifyContent: 'center' }}
    >
      <Text className="font-medium text-sm underline" style={{ color: colors.primary }}>
        {file.name} ({file.size > 0 ? formatFileSize(file.size) : 'chưa rõ dung lượng'})
      </Text>
    </TouchableOpacity>
  ))}</View>
}
export function TaskDetailScreen() {
  const params = useLocalSearchParams<{ id?: string | string[]; clubId?: string | string[] }>()
  const { user, activeClubId } = useSession()
  const id = firstRouteParam(params.id)
  const clubId = firstRouteParam(params.clubId) || activeClubId

  if (!id || !clubId) {
    return <ScreenContainer edges={['left', 'right', 'bottom']}>
      <ErrorState error={new ApiError(400, { detail: 'Thiếu mã công việc hoặc CLB để mở chi tiết.' })} />
    </ScreenContainer>
  }
  return <TaskContent key={`${user?.id}-${clubId}-${id}`} clubId={clubId} id={id} />
}
function TaskContent({ clubId, id }: { clubId: string; id: string }) {
  const { user } = useSession(), { colors } = useAppTheme(), cache = useQueryClient(), toast = useToast()
  const key = ['member', 'tasks', 'detail', user?.id, clubId, id], commentKey = ['member', 'tasks', 'comments', user?.id, clubId, id]
  const detail = useQuery({ queryKey: key, queryFn: () => taskRepository.get(clubId, id), enabled: Boolean(user && clubId && id), refetchInterval: 30000 })
  const comments = useQuery({ queryKey: commentKey, queryFn: () => taskRepository.comments(clubId, id), enabled: Boolean(detail.data && !blockingError(detail)), refetchInterval: 30000 })
  const [submitOpen, setSubmitOpen] = useState(false), [note, setNote] = useState(''), [files, setFiles] = useState<PickedFile[]>([]), [formError, setFormError] = useState<string | null>(null)
  const [commentBody, setCommentBody] = useState(''), [commentFiles, setCommentFiles] = useState<PickedFile[]>([]), [commentError, setCommentError] = useState<string | null>(null), [hiding, setHiding] = useState<TaskComment | null>(null)
  const [conflict, setConflict] = useState(false)
  const submitUploads = useRef(new Map<string, string>())
  const commentUploads = useRef(new Map<string, string>())
  const uploadFiles = async (picked: PickedFile[], uploaded: Map<string, string>) => {
    const ids = new Set<string>()
    for (const file of picked) {
      let idForFile = uploaded.get(file.uri)
      if (!idForFile) {
        const valid = validateUploadFile({ ...file, size: file.size === 0 ? undefined : file.size })
        if (!valid.ok) throw new ApiError(422, { detail: valid.message, code: 'INVALID_FILE' })
        idForFile = (await taskRepository.upload(clubId, id, file)).id
        uploaded.set(file.uri, idForFile)
      }
      ids.add(idForFile)
    }
    return [...ids]
  }
  const refresh = () => Promise.all([cache.invalidateQueries({ queryKey: ['member', 'tasks'] }), cache.invalidateQueries({ queryKey: ['member', 'report'] }), cache.invalidateQueries({ queryKey: ['notifications'] })])
  const mutation = useMutation({
    mutationFn: async (action: 'START' | 'SUBMIT') => {
      if (!detail.data) throw new Error('Không tìm thấy công việc.')
      const attachmentIds = action === 'SUBMIT' ? await uploadFiles(files, submitUploads.current) : []
      return taskRepository.transition(clubId, id, { action, version: detail.data.version, note: action === 'SUBMIT' ? note.trim() : undefined, attachmentIds })
    },
    onSuccess: async (saved, action) => {
      cache.setQueryData(key, saved)
      if (action === 'SUBMIT') {
        submitUploads.current.clear()
        setSubmitOpen(false)
        setFiles([])
        setNote('')
        setFormError(null)
      }
      setConflict(false)
      await refresh()
      toast.success(action === 'START' ? 'Đã bắt đầu công việc.' : 'Đã nộp kết quả, chờ người giao nghiệm thu.')
    },
    onError: (error, action) => {
      forgetRejectedUploads(error, submitUploads.current)
      const stale = isConflict(error)
      const forbidden = isForbidden(error)
      setConflict(stale)
      if (action === 'SUBMIT' && !stale && !forbidden) {
        setFormError(getErrorMessage(error))
        return
      }
      if (action === 'SUBMIT') setSubmitOpen(false)
      toast.error(getErrorMessage(error))
      if (stale || forbidden) void refresh()
    },
  })
  const addComment = useMutation({
    mutationFn: async () => taskRepository.comment(clubId, id, commentBody.trim(), await uploadFiles(commentFiles, commentUploads.current)),
    onSuccess: async () => { commentUploads.current.clear(); setCommentBody(''); setCommentFiles([]); setCommentError(null); await cache.invalidateQueries({ queryKey: commentKey }); toast.success('Đã gửi bình luận.') },
    onError: (error) => { forgetRejectedUploads(error, commentUploads.current); setCommentError(getErrorMessage(error)); void refresh() },
  })
  const hideComment = useMutation({
    mutationFn: (comment: TaskComment) => taskRepository.hideComment(clubId, id, comment.id),
    onSuccess: async () => { setHiding(null); await cache.invalidateQueries({ queryKey: commentKey }); toast.success('Đã ẩn bình luận.') },
    onError: (error) => { toast.error(getErrorMessage(error)); setHiding(null); void refresh() },
  })
  const download = useMutation({
    mutationFn: (file: FileRef) => saveTaskAttachment(clubId, id, file),
    onSuccess: (saved) => { if (saved) toast.success('Đã tải tệp.') },
    onError: (error) => toast.error(getErrorMessage(error)),
  })
  const downloadFile = (file: FileRef) => {
    if (USE_MOCK) {
      toast.info('Tệp demo: tải tệp thật sẽ hoạt động khi nối backend.')
      return
    }
    if (!download.isPending) download.mutate(file)
  }
  const task = detail.data, pending = mutation.isPending
  let roleHint: string | undefined
  if (task && user) {
    if (task.owner.id === user.id) roleHint = 'Bạn là người chính: cập nhật tiến độ và nộp kết quả.'
    else if (task.assigner.id === user.id) roleHint = 'Bạn là người giao việc: theo dõi tiến độ và nghiệm thu trên web khi việc được nộp.'
    else if (task.collaborators.some((person) => person.id === user.id)) roleHint = 'Bạn là người phối hợp: xem, bình luận và đính kèm tệp; chỉ người chính được nộp kết quả.'
  }
  const roleMessage = task?.readOnlyReason ?? roleHint
  return <ScreenContainer keyboard edges={['left', 'right', 'bottom']} refreshing={detail.isRefetching} onRefresh={() => { void refresh() }}>
    {detail.isPending ? <LoadingBlock /> : blockingError(detail) ? <ErrorState error={detail.error} onRetry={() => { void detail.refetch() }} /> : task ? <View className="gap-4 pb-4">
      <RefreshNotice query={detail} />
      {conflict && <FormAlert message="Dữ liệu vừa thay đổi. Đã tải lại bản mới nhất; kiểm tra nội dung rồi thao tác lại." />}
      <Card className="gap-3">
        <View className="flex-row flex-wrap gap-2"><Badge label={taskStatuses[task.status].label} tone={taskStatuses[task.status].tone} /><Badge label={taskPriorities[task.priority].label} tone={taskPriorities[task.priority].tone} />{task.overdue && <Badge label="Quá hạn" tone="danger" />}</View>
        <Text className="font-bold text-xl" style={{ color: colors.foreground }}>{task.title}</Text>
        <Text className="font-medium text-sm" style={{ color: colors.primary }}>{task.clubName}, {task.scope.name}</Text>
        {Boolean(task.scope.eventName) && task.scope.eventName !== task.scope.name && <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{task.scope.eventName}</Text>}
        <Text className="font-sans text-sm leading-6" style={{ color: colors.foreground }}>{task.description}</Text>
        <Text className="font-sans text-sm" style={{ color: colors.foreground }}>Hạn: {formatDateTime(task.dueAt)}{'\n'}Người giao: {task.assigner.fullName}{'\n'}Người chính: {task.owner.fullName}{'\n'}Phối hợp: {task.collaborators.map((p) => p.fullName).join(', ') || 'Không có'}</Text>
        {Boolean(roleMessage) && <Text className="font-medium text-sm" style={{ color: colors.mutedForeground }}>{roleMessage}</Text>}
        {task.allowedActions.includes('START') && task.owner.id === user?.id && <Button loading={pending} onPress={() => mutation.mutate('START')}>Bắt đầu làm</Button>}
        {task.allowedActions.includes('SUBMIT') && task.owner.id === user?.id && <Button disabled={pending} onPress={() => { setFormError(null); setSubmitOpen(true) }}>Nộp kết quả</Button>}
      </Card>
      {Boolean(task.reviewComment) && <Card className="gap-2"><Text className="font-bold text-sm" style={{ color: colors.status.warning.fg }}>Nhận xét nghiệm thu</Text><Text className="font-sans text-sm" style={{ color: colors.foreground }}>{task.reviewComment}</Text></Card>}
      {Boolean(task.cancelReason) && <FormAlert message={task.cancelReason} />}
      {task.submission && <Card className="gap-2"><Text className="font-bold text-base" style={{ color: colors.foreground }}>Kết quả đã nộp</Text><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{formatDateTime(task.submission.submittedAt)}</Text>{Boolean(task.submission.note) && <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{task.submission.note}</Text>}<FileNames files={task.submission.attachments} onDownload={downloadFile} downloading={download.isPending} /></Card>}
      <Card className="gap-3">
        <Text className="font-bold text-base" style={{ color: colors.foreground }}>Bình luận</Text>
        {comments.isPending ? <LoadingBlock /> : blockingError(comments) ? <ErrorState error={comments.error} onRetry={() => { void comments.refetch() }} /> : <>
          {comments.data?.comments.length === 0 && <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Chưa có bình luận.</Text>}
          {comments.data?.comments.map((c) => <View key={c.id} className="gap-2 rounded-xl p-3" style={{ backgroundColor: colors.muted }}>
            <Text className="font-semibold text-sm" style={{ color: colors.foreground }}>{c.author.fullName}</Text><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{formatDateTime(c.createdAt)}</Text>
            <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{c.hidden ? `Đã được ${c.hidden.by.fullName} ẩn lúc ${formatDateTime(c.hidden.at)}.` : c.body}</Text>
            {!c.hidden && <FileNames files={c.attachments} onDownload={downloadFile} downloading={download.isPending} />}
            {c.allowedActions.includes('HIDE') && <Button variant="ghost" size="sm" onPress={() => setHiding(c)} disabled={hideComment.isPending}>Ẩn bình luận</Button>}
          </View>)}
          {comments.data?.canComment && <View className="gap-3">
            <FormField label="Nội dung bình luận" required><Input multiline value={commentBody} maxLength={2000} onChangeText={setCommentBody} editable={!addComment.isPending} placeholder="Nhập cập nhật tiến độ hoặc nội dung trao đổi…" /></FormField>
            <FilePickerButton files={commentFiles} onChange={setCommentFiles} disabled={addComment.isPending} />
            <FormAlert message={commentError} /><Button loading={addComment.isPending} onPress={() => { if (!commentBody.trim()) { setCommentError('Nhập nội dung bình luận.'); return }; setCommentError(null); addComment.mutate() }}>Gửi bình luận</Button>
          </View>}
        </>}
      </Card>
      <Card className="gap-3"><Text className="font-bold text-base" style={{ color: colors.foreground }}>Lịch sử công việc</Text>
        {task.overdueHistory.length > 0 && <Text className="font-medium text-xs" style={{ color: colors.status.danger.fg }}>Từng quá hạn {task.overdueHistory.length} lần; đổi hạn không xóa lịch sử.</Text>}
        {task.history.map((h) => <View key={h.id} className="gap-1"><Text className="font-medium text-sm" style={{ color: colors.foreground }}>{h.actor.fullName}: {taskStatuses[h.toStatus].label}</Text><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{formatDateTime(h.at)}</Text>{Boolean(h.note) && <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{h.note}</Text>}</View>)}
      </Card>
    </View> : null}
    <BottomSheet open={submitOpen} onClose={() => { if (!pending) setSubmitOpen(false) }} title="Nộp kết quả công việc" description="Nhập ghi chú hoặc đính kèm ít nhất một tệp kết quả." footer={<Button loading={pending} onPress={() => { if (!note.trim() && files.length === 0) { setFormError('Nhập ghi chú hoặc đính kèm ít nhất một tệp.'); return }; setFormError(null); mutation.mutate('SUBMIT') }}>Nộp kết quả</Button>}>
      <View className="gap-4"><FormField label="Ghi chú kết quả"><Input multiline value={note} onChangeText={setNote} maxLength={NOTE_MAX} editable={!pending} placeholder="Mô tả kết quả hoặc đường dẫn sản phẩm…" /></FormField><FilePickerButton files={files} onChange={setFiles} disabled={pending} /><FormAlert message={formError} /></View>
    </BottomSheet>
    <ConfirmDialog open={hiding !== null} onClose={() => { if (!hideComment.isPending) setHiding(null) }} title="Ẩn bình luận?" description="Nội dung và tệp không còn hiển thị; dữ liệu lịch sử vẫn được giữ." confirmLabel="Ẩn bình luận" pending={hideComment.isPending} onConfirm={() => { if (hiding) hideComment.mutate(hiding) }} />
  </ScreenContainer>
}
