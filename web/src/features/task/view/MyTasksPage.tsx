import { Navigate, useLocation } from 'react-router'
import { PageHeader } from '@/shared/ui/PageHeader'
import { legacyTaskRedirect } from '../viewModel/taskPaths'
import { useTaskWorkspaceViewModel } from '../viewModel/useTaskWorkspaceViewModel'
import { TaskWorkspace } from './TaskWorkspace'

function MyTasksWorkspace() {
  const vm = useTaskWorkspaceViewModel({ kind: 'mine' })
  return (
    <div>
      <PageHeader title="Công việc của tôi" />
      <TaskWorkspace vm={vm} showClub />
    </div>
  )
}

/** FR-TASK-02: việc bạn là người chính hoặc người phối hợp, gom từ mọi ban, tiểu ban và CLB. */
export function MyTasksPage() {
  const { pathname, search } = useLocation()
  const legacy = legacyTaskRedirect(pathname, search)
  if (legacy) return <Navigate to={legacy.to} replace state={{ returnTo: legacy.returnTo }} />
  return <MyTasksWorkspace />
}
