import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocalSearchParams } from 'expo-router'
import { useState } from 'react'
import { Text, View } from 'react-native'
import { getErrorMessage, isConflict } from '@/api/apiError'
import type { FileRef, PickedFile } from '@/api/commonTypes'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { formatDateTime } from '@/shared/format/formatDate'
import { formatFileSize, validateUploadFile } from '@/shared/lib/validateUploadFile'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { BottomSheet } from '@/shared/ui/BottomSheet'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { ConfirmDialog } from '@/shared/ui/Dialogs'
import { FilePickerButton } from '@/shared/ui/FilePickerButton'
import { FormAlert, FormField, Input } from '@/shared/ui/Input'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'
import { taskRepository } from '../model/taskRepository'
import type { TaskComment } from '../model/taskTypes'
import { taskPriorities, taskStatuses } from '../viewModel/taskDisplay'

function FileNames({ files }: { files: FileRef[] }) {
  const { colors } = useAppTheme()
  return <View className="gap-1">{files.map((file) => <Text key={file.id} selectable className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{file.name} · {formatFileSize(file.size)}</Text>)}</View>
}
export function TaskDetailScreen() {
  const { id, clubId } = useLocalSearchParams<{ id: string; clubId: string }>(), { user } = useSession()
  return <TaskContent key={`${user?.id}-${clubId}-${id}`} clubId={clubId} id={id} />
}
function TaskContent({ clubId, id }: { clubId: string; id: string }) {
  const { user } = useSession(), { colors } = useAppTheme(), cache = useQueryClient(), toast = useToast()
  const key = ['member', 'tasks', 'detail', user?.id, clubId, id], commentKey = ['member', 'tasks', 'comments', user?.id, clubId, id]
  const detail = useQuery({ queryKey: key, queryFn: () => taskRepository.get(clubId, id), enabled: Boolean(user && clubId && id), refetchInterval: 30000 })
  const comments = useQuery({ queryKey: commentKey, queryFn: () => taskRepository.comments(clubId, id), enabled: Boolean(detail.data && !detail.error), refetchInterval: 30000 })
  const [submitOpen, setSubmitOpen] = useState(false), [note, setNote] = useState(''), [files, setFiles] = useState<PickedFile[]>([]), [formError, setFormError] = useState<string | null>(null)
  const [commentBody, setCommentBody] = useState(''), [commentFiles, setCommentFiles] = useState<PickedFile[]>([]), [commentError, setCommentError] = useState<string | null>(null), [hiding, setHiding] = useState<TaskComment | null>(null)
  const [conflict, setConflict] = useState(false)
  const uploadFiles = async (picked: PickedFile[]) => {
    const ids: string[] = []
    for (const file of picked) {
      const valid = validateUploadFile(file)
      if (!valid.ok) throw new Error(valid.message)
      ids.push((await taskRepository.upload(clubId, id, file)).id)
    }
    return ids
  }
  const refresh = () => Promise.all([cache.invalidateQueries({ queryKey: ['member', 'tasks'] }), cache.invalidateQueries({ queryKey: ['member', 'report'] }), cache.invalidateQueries({ queryKey: ['notifications'] })])
  const mutation = useMutation({
    mutationFn: async (action: 'START' | 'SUBMIT') => {
      if (!detail.data) throw new Error('Không tìm thấy công việc.')
      const attachmentIds = action === 'SUBMIT' ? await uploadFiles(files) : []
      return taskRepository.transition(clubId, id, { action, version: detail.data.version, note: action === 'SUBMIT' ? note.trim() : undefined, attachmentIds })
    },
    onSuccess: async (saved, action) => { cache.setQueryData(key, saved); setSubmitOpen(false); setFiles([]); setNote(''); setConflict(false); await refresh(); toast.success(action === 'START' ? 'Đã bắt đầu công việc.' : 'Đã nộp kết quả, chờ người giao nghiệm thu.') },
    onError: (error) => { setConflict(isConflict(error)); setSubmitOpen(false); toast.error(getErrorMessage(error)); void refresh() },
  })
  const addComment = useMutation({
    mutationFn: async () => taskRepository.comment(clubId, id, commentBody.trim(), await uploadFiles(commentFiles)),
    onSuccess: async () => { setCommentBody(''); setCommentFiles([]); setCommentError(null); await cache.invalidateQueries({ queryKey: commentKey }); toast.success('Đã gửi bình luận.') },
    onError: (error) => { setCommentError(getErrorMessage(error)); void refresh() },
  })
  const hideComment = useMutation({
    mutationFn: (comment: TaskComment) => taskRepository.hideComment(clubId, id, comment.id),
    onSuccess: async () => { setHiding(null); await cache.invalidateQueries({ queryKey: commentKey }); toast.success('Đã ẩn bình luận.') },
    onError: (error) => { toast.error(getErrorMessage(error)); setHiding(null); void refresh() },
  })
  const task = detail.data, pending = mutation.isPending
  return <ScreenContainer keyboard edges={['left', 'right', 'bottom']} header={<ClubBannerHeader title="Chi tiết công việc" />} refreshing={detail.isRefetching} onRefresh={() => { void refresh() }}>
    {detail.isPending ? <LoadingBlock /> : detail.error ? <ErrorState error={detail.error} onRetry={() => { void detail.refetch() }} /> : task ? <View className="gap-4 pb-4">
      {conflict && <FormAlert message="Dữ liệu vừa thay đổi. Đã tải lại bản mới nhất; kiểm tra nội dung rồi thao tác lại." />}
      <Card className="gap-3">
        <View className="flex-row flex-wrap gap-2"><Badge label={taskStatuses[task.status].label} tone={taskStatuses[task.status].tone} /><Badge label={taskPriorities[task.priority].label} tone={taskPriorities[task.priority].tone} />{task.overdue && <Badge label="Quá hạn" tone="danger" />}</View>
        <Text className="font-bold text-xl" style={{ color: colors.foreground }}>{task.title}</Text>
        <Text className="font-medium text-sm" style={{ color: colors.primary }}>{task.clubName} · {task.scope.name}</Text>
        {Boolean(task.scope.eventName) && <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{task.scope.eventName}</Text>}
        <Text className="font-sans text-sm leading-6" style={{ color: colors.foreground }}>{task.description}</Text>
        <Text className="font-sans text-sm" style={{ color: colors.foreground }}>Hạn: {formatDateTime(task.dueAt)}{'\n'}Người giao: {task.assigner.fullName}{'\n'}Người chính: {task.owner.fullName}{'\n'}Phối hợp: {task.collaborators.map((p) => p.fullName).join(', ') || 'Không có'}</Text>
        <Text className="font-medium text-sm" style={{ color: colors.mutedForeground }}>{task.readOnlyReason ?? (task.owner.id === user?.id ? 'Bạn là người chính: cập nhật tiến độ và nộp kết quả.' : 'Bạn là người phối hợp: xem, bình luận và đính kèm tệp; chỉ người chính được nộp kết quả.')}</Text>
        {task.allowedActions.includes('START') && task.owner.id === user?.id && <Button loading={pending} onPress={() => mutation.mutate('START')}>Bắt đầu làm</Button>}
        {task.allowedActions.includes('SUBMIT') && task.owner.id === user?.id && <Button disabled={pending} onPress={() => { setFormError(null); setSubmitOpen(true) }}>Nộp kết quả</Button>}
      </Card>
      {Boolean(task.reviewComment) && <Card className="gap-2"><Text className="font-bold text-sm" style={{ color: colors.status.warning.fg }}>Nhận xét nghiệm thu</Text><Text className="font-sans text-sm" style={{ color: colors.foreground }}>{task.reviewComment}</Text></Card>}
      {Boolean(task.cancelReason) && <FormAlert message={task.cancelReason} />}
      {task.submission && <Card className="gap-2"><Text className="font-bold text-base" style={{ color: colors.foreground }}>Kết quả đã nộp</Text><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{formatDateTime(task.submission.submittedAt)}</Text><Text className="font-sans text-sm" style={{ color: colors.foreground }}>{task.submission.note}</Text><FileNames files={task.submission.attachments} /></Card>}
      <Card className="gap-3">
        <Text className="font-bold text-base" style={{ color: colors.foreground }}>Bình luận</Text>
        {comments.isPending ? <LoadingBlock /> : comments.error ? <ErrorState error={comments.error} onRetry={() => { void comments.refetch() }} /> : <>
          {comments.data?.comments.length === 0 && <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Chưa có bình luận.</Text>}
          {comments.data?.comments.map((c) => <View key={c.id} className="gap-2 rounded-xl p-3" style={{ backgroundColor: colors.muted }}>
            <Text className="font-semibold text-sm" style={{ color: colors.foreground }}>{c.author.fullName}</Text><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{formatDateTime(c.createdAt)}</Text>
            <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{c.hidden ? `Đã được ${c.hidden.by.fullName} ẩn lúc ${formatDateTime(c.hidden.at)}.` : c.body}</Text>
            {!c.hidden && <FileNames files={c.attachments} />}
            {c.allowedActions.includes('HIDE') && <Button variant="ghost" size="sm" onPress={() => setHiding(c)} disabled={hideComment.isPending}>Ẩn bình luận</Button>}
          </View>)}
          {comments.data?.canComment && <View className="gap-3">
            <FormField label="Nội dung bình luận" required><Input multiline value={commentBody} maxLength={2000} onChangeText={setCommentBody} editable={!addComment.isPending} placeholder="Trao đổi tiến độ hoặc gửi tệp…" /></FormField>
            <FilePickerButton files={commentFiles} onChange={setCommentFiles} disabled={addComment.isPending} />
            <FormAlert message={commentError} /><Button loading={addComment.isPending} onPress={() => { if (!commentBody.trim()) { setCommentError('Nhập nội dung bình luận.'); return }; setCommentError(null); addComment.mutate() }}>Gửi bình luận</Button>
          </View>}
        </>}
      </Card>
      <Card className="gap-3"><Text className="font-bold text-base" style={{ color: colors.foreground }}>Lịch sử công việc</Text>
        {task.overdueHistory.length > 0 && <Text className="font-medium text-xs" style={{ color: colors.status.danger.fg }}>Từng quá hạn {task.overdueHistory.length} lần; đổi hạn không xóa lịch sử.</Text>}
        {task.history.map((h) => <View key={h.id} className="gap-1"><Text className="font-medium text-sm" style={{ color: colors.foreground }}>{h.actor.fullName} · {taskStatuses[h.toStatus].label}</Text><Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>{formatDateTime(h.at)}</Text>{Boolean(h.note) && <Text className="font-sans text-sm" style={{ color: colors.foreground }}>{h.note}</Text>}</View>)}
      </Card>
    </View> : null}
    <BottomSheet open={submitOpen} onClose={() => { if (!pending) setSubmitOpen(false) }} title="Nộp kết quả công việc" description="Nhập ghi chú hoặc đính kèm ít nhất một tệp kết quả." footer={<Button loading={pending} onPress={() => { if (!note.trim() && files.length === 0) { setFormError('Nhập ghi chú hoặc đính kèm ít nhất một tệp.'); return }; setFormError(null); mutation.mutate('SUBMIT') }}>Nộp kết quả</Button>}>
      <View className="gap-4"><FormField label="Ghi chú kết quả"><Input multiline value={note} onChangeText={setNote} maxLength={2000} editable={!pending} placeholder="Mô tả kết quả hoặc đường dẫn sản phẩm…" /></FormField><FilePickerButton files={files} onChange={setFiles} disabled={pending} /><FormAlert message={formError} /></View>
    </BottomSheet>
    <ConfirmDialog open={hiding !== null} onClose={() => { if (!hideComment.isPending) setHiding(null) }} title="Ẩn bình luận?" description="Nội dung và tệp không còn hiển thị; dữ liệu lịch sử vẫn được giữ." confirmLabel="Ẩn bình luận" pending={hideComment.isPending} onConfirm={() => { if (hiding) hideComment.mutate(hiding) }} />
  </ScreenContainer>
}
