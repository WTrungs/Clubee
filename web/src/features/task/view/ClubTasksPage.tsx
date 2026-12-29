import { Plus } from 'lucide-react'
import { useState } from 'react'
import { Navigate, useLocation } from 'react-router'
import { useQueryParams } from '@/shared/hooks/useQueryParams'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { Button } from '@/shared/ui/Button'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import { legacyTaskRedirect } from '../viewModel/taskPaths'
import { useTaskWorkspaceViewModel } from '../viewModel/useTaskWorkspaceViewModel'
import { AssignTaskSheet } from './AssignTaskSheet'
import { TaskTimelinePanel } from './TaskTimelinePanel'
import { TaskWorkspace } from './TaskWorkspace'
import { WorkloadPanel } from './WorkloadPanel'

function ClubTasksContent() {
  const { clubId, club } = useCurrentClub()
  const vm = useTaskWorkspaceViewModel({ kind: 'club', clubId })
  const [assignOpen, setAssignOpen] = useState(false)
  const [searchParams, setSearchParams] = useQueryParams()
  const canAssign = club.allowedActions.includes('ASSIGN_TASK')
  const views = [
    { value: 'tasks', label: 'Danh sách việc' },
    ...(club.allowedActions.includes('VIEW_WORKLOAD') ? [{ value: 'workload', label: 'Khối lượng theo người' }] : []),
    ...(club.allowedActions.includes('VIEW_TIMELINE') ? [{ value: 'timeline', label: 'Timeline' }] : []),
  ]
  const requested = searchParams.get('view')
  const view = views.some((item) => item.value === requested) ? (requested as string) : 'tasks'

  return (
    <div>
      <PageHeader
        eyebrow={club.name}
        title="Công việc"
        actions={
          canAssign && (
            <Button onClick={() => setAssignOpen(true)}>
              <Plus aria-hidden />
              Giao việc
            </Button>
          )
        }
      />
      {views.length > 1 ? (
        <Tabs
          value={view}
          onValueChange={(value) => {
            const next = new URLSearchParams(searchParams)
            if (value === 'tasks') next.delete('view')
            else next.set('view', value)
            setSearchParams(next, { replace: true })
          }}
        >
          <TabsBar
            aria-label="Công việc"
            active={view}
            className="mb-5"
            items={views}
          />
          <TabsContent value="tasks">
            <TaskWorkspace vm={vm} showClub={false} />
          </TabsContent>
          <TabsContent value="workload">
            <WorkloadPanel clubId={clubId} active={view === 'workload'} />
          </TabsContent>
          <TabsContent value="timeline">
            <TaskTimelinePanel clubId={clubId} active={view === 'timeline'} />
          </TabsContent>
        </Tabs>
      ) : (
        <TaskWorkspace vm={vm} showClub={false} />
      )}
      {canAssign && <AssignTaskSheet clubId={clubId} clubName={club.name} open={assignOpen} onOpenChange={setAssignOpen} />}
    </div>
  )
}

export function ClubTasksPage() {
  const { clubId } = useCurrentClub()
  const { pathname, search } = useLocation()
  const legacy = legacyTaskRedirect(pathname, search, clubId)
  if (legacy) return <Navigate to={legacy.to} replace state={{ returnTo: legacy.returnTo }} />
  return <ClubTasksContent />
}
