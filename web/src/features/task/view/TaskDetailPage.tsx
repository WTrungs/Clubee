import { motion } from 'motion/react'
import { AlarmClock, Ban, CalendarClock, CheckCircle2, Ellipsis, GitBranch, History, Info, Link2, Lock, MessageSquareText, Send, UserRoundPen } from 'lucide-react'
import type { ReactNode } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { useChainedReturnState, useGoBack } from '@/shared/hooks/useReturnNavigation'
import { formatDateTime } from '@/shared/format/formatDate'
import { cn } from '@/shared/lib/cn'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Avatar } from '@/shared/ui/Avatar'
import { BackButton } from '@/shared/ui/BackButton'
import { Button } from '@/shared/ui/Button'
import { ConflictBanner } from '@/shared/ui/ConflictBanner'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/shared/ui/DropdownMenu'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import { actionLabel, overdueSummary, taskTimeline, type TaskMenuAction } from '../viewModel/taskDisplay'
import { useTaskDetailViewModel, type ViewerRole } from '../viewModel/useTaskDetailViewModel'
import { useTaskEditViewModel } from '../viewModel/useTaskEditViewModel'
import { useTaskTransition } from '../viewModel/useTaskTransition'
import { taskPath } from '../viewModel/taskPaths'
import type { TaskLink } from '../model/taskTypes'
import { TaskActionDialogs } from './TaskActionDialogs'
import { TaskComments, TaskFileList } from './TaskComments'
import { TaskEditDialogs } from './TaskEditDialogs'
import { DueLabel, DueSoonBadge, TaskPriorityBadge, TaskStatusBadge } from './TaskMeta'

const menuItem: Record<TaskMenuAction, { label: string; icon: ReactNode }> = {
  REASSIGN: { label: 'Đổi người làm', icon: <UserRoundPen aria-hidden /> },
  CHANGE_DUE: { label: 'Đổi thời gian', icon: <CalendarClock aria-hidden /> },
  CHANGE_PREREQUISITES: { label: 'Đổi việc tiền đề', icon: <Link2 aria-hidden /> },
  CANCEL: { label: 'Hủy việc', icon: <Ban aria-hidden /> },
}

const roleHint: Record<ViewerRole, string | null> = {
  owner: 'Bạn là người chính: cập nhật tiến độ và nộp kết quả.',
  assigner: 'Bạn là người giao việc: nghiệm thu khi việc được nộp.',
  collaborator: 'Bạn là người phối hợp: theo dõi việc; chỉ người chính được nộp kết quả.',
  viewer: null,
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="space-y-1">
      <dt className="text-xs font-semibold text-muted-foreground">{label}</dt>
      <dd className="text-sm">{children}</dd>
    </div>
  )
}

function Person({ name }: { name: string }) {
  return (
    <span className="inline-flex items-center gap-2">
      <Avatar name={name} size="xs" />
      {name}
    </span>
  )
}

function LinkedTasks({ title, icon, tasks, empty, onOpenTask }: { title: string; icon: ReactNode; tasks: TaskLink[]; empty: string; onOpenTask?: (task: TaskLink) => void }) {
  return (
    <section className="space-y-2">
      <h2 className="flex items-center gap-2 text-sm font-bold">
        {icon}
        {title}
      </h2>
      {tasks.length === 0 ? (
        <p className="text-sm text-muted-foreground">{empty}</p>
      ) : (
        <ul className="space-y-2" aria-label={title}>
          {tasks.map((item) => {
            const done = item.status === 'DONE' || item.status === 'CANCELLED'
            const name = <span className="block text-sm font-semibold">{item.title}</span>
            return (
              <li key={item.id} className="space-y-1 rounded-xl border bg-card p-3">
                {item.canOpen && onOpenTask ? (
                  <button type="button" onClick={() => onOpenTask(item)} className="text-left hover:text-primary focus-visible:text-primary">
                    {name}
                  </button>
                ) : (
                  name
                )}
                <span className="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-muted-foreground">
                  <TaskStatusBadge status={item.status} />
                  {item.owner && (
                    <span className="inline-flex items-center gap-1.5">
                      <Avatar name={item.owner.fullName} size="xs" />
                      {item.owner.fullName}
                    </span>
                  )}
                  {item.dueAt && <DueLabel dueAt={item.dueAt} overdue={item.overdue} done={done} />}
                  {item.scopeName && <span>{item.scopeName}</span>}
                </span>
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )
}

function Card({ label, children, className }: { label: string; children: ReactNode; className?: string }) {
  return (
    <motion.section variants={itemVariants} aria-label={label} className={cn('space-y-4 rounded-2xl border bg-card p-4 sm:p-5', className)}>
      {children}
    </motion.section>
  )
}

/** Trang chi tiết một việc; quay lại giữ bộ lọc, trang và vị trí cuộn của danh sách đã mở trang này. */
export function TaskDetailPage() {
  const { clubId, club } = useCurrentClub()
  const { taskId = '' } = useParams()
  const navigate = useNavigate()
  const vm = useTaskDetailViewModel({ clubId, taskId })
  const transition = useTaskTransition()
  const task = vm.task
  const edit = useTaskEditViewModel(task)
  const chained = useChainedReturnState()
  const goBack = useGoBack(club.viewerRole === 'EVENT_GUEST' ? '/me/tasks' : `/clubs/${encodeURIComponent(clubId)}/tasks`)
  const pending = task !== null && transition.pendingTaskId === task.id
  const openTask = (link: Pick<TaskLink, 'id' | 'clubId'>) => void navigate(taskPath(link.clubId, link.id), { state: chained })
  const runMenuAction = (action: TaskMenuAction) => {
    if (!task) return
    if (action === 'CANCEL') transition.requestAction(task, 'CANCEL')
    else edit.open(action === 'REASSIGN' ? 'reassign' : action === 'CHANGE_DUE' ? 'due' : 'prerequisites')
  }

  return (
    <div>
      <BackButton onClick={goBack} disabled={transition.pending || edit.pending} className="mb-3" />
      {vm.loading && (
        <div className="space-y-4" role="status" aria-label="Đang tải công việc">
          <Skeleton className="h-9 w-2/3" />
          <Skeleton className="h-24 w-full rounded-2xl" />
          <Skeleton className="h-64 w-full rounded-2xl" />
        </div>
      )}
      {vm.error && <ErrorState error={vm.error} onRetry={vm.refetch} />}
      {task && (
        <>
          <PageHeader
            eyebrow={`${task.clubName} - ${task.scope.eventName ? `${task.scope.eventName} - ` : ''}${task.scope.name}`}
            title={task.title}
            className="mb-4"
            actions={
              (vm.actions.length > 0 || vm.menuActions.length > 0) && (
                <div className="flex w-full flex-col gap-2 sm:w-auto sm:flex-row">
                  {vm.actions.map((action) => (
                    <Button
                      key={action}
                      variant={action === 'REQUEST_CHANGES' ? 'outline' : 'primary'}
                      loading={pending && transition.dialog === null}
                      disabled={transition.pending}
                      onClick={() => transition.requestAction(task, action)}
                    >
                      {action === 'SUBMIT' ? <Send aria-hidden /> : action === 'APPROVE' ? <CheckCircle2 aria-hidden /> : null}
                      {actionLabel[action]}
                    </Button>
                  ))}
                  {vm.menuActions.length > 0 && (
                    <DropdownMenu>
                      <DropdownMenuTrigger asChild>
                        <Button variant="outline" disabled={transition.pending || edit.pending}>
                          <Ellipsis aria-hidden />
                          Thao tác khác
                        </Button>
                      </DropdownMenuTrigger>
                      <DropdownMenuContent align="end">
                        {vm.menuActions.map((action) => (
                          <DropdownMenuItem key={action} destructive={action === 'CANCEL'} onSelect={() => runMenuAction(action)}>
                            {menuItem[action].icon}
                            {menuItem[action].label}
                          </DropdownMenuItem>
                        ))}
                      </DropdownMenuContent>
                    </DropdownMenu>
                  )}
                </div>
              )
            }
          />
          <div className="mb-5 flex flex-wrap items-center gap-2">
            <TaskStatusBadge status={task.status} />
            <TaskPriorityBadge priority={task.priority} />
            <DueLabel dueAt={task.dueAt} overdue={task.overdue} dueSoon={task.dueSoon} done={task.status === 'DONE' || task.status === 'CANCELLED'} />
            {task.dueSoon && <DueSoonBadge />}
          </div>
          <ConflictBanner show={transition.conflict} onReload={transition.reloadAfterConflict} />

          <motion.div
            variants={listVariants}
            initial="initial"
            animate="animate"
            className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_20rem] lg:grid-rows-[auto_1fr] lg:items-start"
          >
            <Card label="Thông tin công việc" className="lg:col-start-2 lg:row-start-1">
              <h2 className="text-sm font-bold">Thông tin</h2>
              <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-1">
                <Field label="Bắt đầu">{formatDateTime(task.startAt)}</Field>
                <Field label="Hạn">{formatDateTime(task.dueAt)}</Field>
                <Field label="Người giao (nghiệm thu)">
                  <Person name={task.assigner.fullName} />
                </Field>
                <Field label="Người chính">
                  <Person name={task.owner.fullName} />
                </Field>
                <Field label="Người phối hợp">
                  {task.collaborators.length === 0 ? (
                    <span className="text-muted-foreground">Không có</span>
                  ) : (
                    <span className="flex flex-col gap-1.5">
                      {task.collaborators.map((person) => (
                        <Person key={person.id} name={person.fullName} />
                      ))}
                    </span>
                  )}
                </Field>
              </dl>
            </Card>

            <div className="min-w-0 space-y-5 lg:col-start-1 lg:row-span-2 lg:row-start-1">
              {task.readOnlyReason ? (
                <motion.p variants={itemVariants} className="flex items-start gap-2 rounded-xl bg-muted p-3 text-sm font-medium text-muted-foreground">
                  <Lock aria-hidden className="mt-0.5 size-4 shrink-0" />
                  {task.readOnlyReason}
                </motion.p>
              ) : (
                roleHint[vm.viewerRole] && (
                  <motion.p variants={itemVariants} className="flex items-start gap-2 rounded-xl bg-primary-soft p-3 text-sm font-medium text-on-primary-soft">
                    <Info aria-hidden className="mt-0.5 size-4 shrink-0" />
                    {roleHint[vm.viewerRole]}
                  </motion.p>
                )
              )}

              {task.cancelReason && (
                <motion.section variants={itemVariants} className="space-y-1 rounded-2xl bg-muted p-4">
                  <h2 className="flex items-center gap-2 text-sm font-bold">
                    <Ban aria-hidden className="size-4 text-muted-foreground" />
                    Lý do hủy
                  </h2>
                  <p className="text-sm whitespace-pre-line text-muted-foreground">{task.cancelReason}</p>
                </motion.section>
              )}

              <Card label="Mô tả">
                <h2 className="text-sm font-bold">Mô tả</h2>
                {task.description ? (
                  <p className="text-sm leading-relaxed whitespace-pre-line text-muted-foreground">{task.description}</p>
                ) : (
                  <p className="text-sm text-muted-foreground">Không có mô tả.</p>
                )}
              </Card>

              {task.submission && (
                <motion.section variants={itemVariants} className="space-y-2 rounded-2xl border bg-muted/40 p-4">
                  <h2 className="flex items-center gap-2 text-sm font-bold">
                    <Send aria-hidden className="size-4 text-primary" />
                    Kết quả đã nộp - {formatDateTime(task.submission.submittedAt)}
                  </h2>
                  {task.submission.note && <p className="text-sm whitespace-pre-line">{task.submission.note}</p>}
                  {task.submission.attachments.length > 0 && <TaskFileList files={task.submission.attachments} clubId={task.clubId} taskId={task.id} />}
                </motion.section>
              )}

              {task.reviewComment && (
                <motion.section variants={itemVariants} className="space-y-1.5 rounded-2xl bg-status-warning-soft p-4 text-status-warning">
                  <h2 className="flex items-center gap-2 text-sm font-bold">
                    <MessageSquareText aria-hidden className="size-4" />
                    Nhận xét nghiệm thu
                  </h2>
                  <p className="text-sm whitespace-pre-line">{task.reviewComment}</p>
                </motion.section>
              )}

              <motion.div variants={itemVariants} className="rounded-2xl border bg-card p-4 sm:p-5">
                <TaskComments task={task} />
              </motion.div>
            </div>

            <div className="min-w-0 space-y-5 lg:col-start-2 lg:row-start-2">
              <Card label="Việc liên quan">
                <LinkedTasks
                  title="Việc tiền đề"
                  icon={<Link2 aria-hidden className="size-4 text-muted-foreground" />}
                  tasks={task.prerequisites}
                  empty="Không có việc tiền đề."
                  onOpenTask={openTask}
                />
                {task.dependents.length > 0 && (
                  <LinkedTasks
                    title="Việc đang chờ việc này"
                    icon={<GitBranch aria-hidden className="size-4 text-muted-foreground" />}
                    tasks={task.dependents}
                    empty=""
                    onOpenTask={openTask}
                  />
                )}
              </Card>

              <Card label="Lịch sử">
                <h2 className="flex items-center gap-2 text-sm font-bold">
                  <History aria-hidden className="size-4 text-muted-foreground" />
                  Lịch sử
                </h2>
                {overdueSummary(task.overdueHistory.length) && (
                  <p className="flex items-start gap-2 rounded-xl bg-status-danger-soft px-3 py-2 text-sm font-medium text-status-danger">
                    <AlarmClock aria-hidden className="mt-0.5 size-4 shrink-0" />
                    {overdueSummary(task.overdueHistory.length)}
                  </p>
                )}
                <ol className="relative space-y-4 border-l pl-5">
                  {taskTimeline(task).map((entry) => (
                    <li key={entry.id} className="relative">
                      <span aria-hidden className={cn('absolute top-1 -left-6.5 size-2.5 rounded-full ring-4 ring-card', entry.actor ? 'bg-primary' : 'bg-status-danger')} />
                      <p className="text-sm">
                        <span className="font-semibold">{entry.actor?.fullName ?? 'Hệ thống'}</span> {entry.text}
                      </p>
                      <p className="text-xs text-muted-foreground">{formatDateTime(entry.at)}</p>
                      {entry.note && <p className="mt-1 rounded-lg bg-muted px-2.5 py-1.5 text-sm">{entry.note}</p>}
                    </li>
                  ))}
                </ol>
              </Card>
            </div>
          </motion.div>
        </>
      )}
      <TaskActionDialogs transition={transition} />
      <TaskEditDialogs task={task} vm={edit} />
    </div>
  )
}
