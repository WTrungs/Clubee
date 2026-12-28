import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useRouter } from 'expo-router'
import { CheckSquare } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { Text, View } from 'react-native'
import { blockingError } from '@/api/apiError'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { formatDateTime } from '@/shared/format/formatDate'
import { toggleValue } from '@/shared/lib/toggleValue'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Card } from '@/shared/ui/Card'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { FilterBar, FilterGroup, FilterSheet } from '@/shared/ui/FilterSheet'
import { LoadMoreFooter, SearchInput } from '@/shared/ui/ListControls'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState, ErrorState, LoadingBlock, RefreshNotice } from '@/shared/ui/StateViews'
import { taskRepository } from '../model/taskRepository'
import type { TaskPriority, TaskQuery, TaskStatus } from '../model/taskTypes'
import { taskPriorities, taskStatuses } from '../viewModel/taskDisplay'

const statusOptions = (Object.keys(taskStatuses) as TaskStatus[]).map((value) => ({ value, label: taskStatuses[value].label }))
const priorityOptions = (Object.keys(taskPriorities) as TaskPriority[]).map((value) => ({ value, label: taskPriorities[value].label }))
const dueOptions = [{ value: 'ALL', label: 'Mọi hạn' }, { value: 'OVERDUE', label: 'Quá hạn' }, { value: 'THIS_WEEK', label: 'Trong 7 ngày' }, { value: 'LATER', label: 'Sau 7 ngày' }] as const

export function TasksScreen() {
  const { user } = useSession()
  return <TasksContent key={user?.id} />
}
function TasksContent() {
  const { user } = useSession(), { colors } = useAppTheme(), router = useRouter()
  const [keyword, setKeyword] = useState(''), [filterOpen, setFilterOpen] = useState(false)
  const [query, setQuery] = useState<TaskQuery>({ page: 0, size: 10 })
  useEffect(() => {
    const timer = setTimeout(() => {
      const q = keyword.trim() || undefined
      setQuery((current) => current.q === q ? current : { ...current, q, page: 0 })
    }, 300)
    return () => clearTimeout(timer)
  }, [keyword])

  const setFilter = (patch: Partial<TaskQuery>) => setQuery((old) => ({ ...old, ...patch, page: 0 }))
  const list = useQuery({ queryKey: ['member', 'tasks', 'list', user?.id, query], queryFn: () => taskRepository.mine(query), enabled: Boolean(user), refetchInterval: 30000, placeholderData: keepPreviousData })
  const facets = useQuery({ queryKey: ['member', 'tasks', 'facets', user?.id], queryFn: taskRepository.facets, enabled: Boolean(user) })
  const statuses = query.status ?? [], priorities = query.priority ?? []
  const clubOptions = [{ value: 'ALL', label: 'Mọi CLB' }, ...(facets.data?.clubs ?? []).map((c) => ({ value: c.id, label: c.name }))]
  const eventOptions = [{ value: 'ALL', label: 'Mọi sự kiện' }, ...(facets.data?.events ?? []).map((e) => ({ value: e.id, label: e.name }))]
  const activeCount = statuses.length + priorities.length + [query.due, query.clubId, query.eventId].filter(Boolean).length
  return <ScreenContainer header={<ClubBannerHeader title="Công việc của tôi" />} refreshing={list.isRefetching} onRefresh={() => { void list.refetch(); void facets.refetch() }}>
    <View className="gap-3 pb-4">
      <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Việc bạn làm chính hoặc phối hợp, tổng hợp từ mọi CLB và sự kiện.</Text>
      <FilterBar activeCount={activeCount} onOpen={() => setFilterOpen(true)}>
        <SearchInput value={keyword} onChangeText={setKeyword} placeholder="Tìm công việc…" />
      </FilterBar>
      <RefreshNotice query={list} />
      {list.isPending ? <LoadingBlock /> : blockingError(list) || !list.data ? <ErrorState error={list.error} onRetry={() => { void list.refetch() }} /> : <>
        {list.data.content.length === 0 && <EmptyState icon={CheckSquare} title="Không có công việc phù hợp" description="Thử bỏ bớt bộ lọc hoặc tìm bằng từ khóa khác." />}
        {list.data.content.map((task) => <Card key={task.id} className="gap-2" onPress={() => router.push({ pathname: '/tasks/[id]', params: { id: task.id, clubId: task.clubId } })}>
          <View className="flex-row flex-wrap gap-2"><Badge label={taskStatuses[task.status].label} tone={taskStatuses[task.status].tone} /><Badge label={taskPriorities[task.priority].label} tone={taskPriorities[task.priority].tone} />{task.overdue && <Badge label="Quá hạn" tone="danger" />}{task.dueSoon && <Badge label="Sắp đến hạn" tone="warning" />}</View>
          <Text className="font-bold text-base" style={{ color: colors.foreground }}>{task.title}</Text>
          <Text className="font-medium text-xs" style={{ color: colors.primary }}>{task.clubName}, {task.scope.name}</Text>
          <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>Hạn {formatDateTime(task.dueAt)}</Text>
          <Badge label={task.owner.id === user?.id ? 'Bạn làm chính' : 'Bạn phối hợp'} tone="neutral" />
        </Card>)}
        <LoadMoreFooter page={list.data.page} totalPages={list.data.totalPages} totalElements={list.data.totalElements} loading={list.isFetching} onLoadMore={() => setQuery((old) => ({ ...old, page: (old.page ?? 0) + 1 }))} onPrevPage={() => setQuery((old) => ({ ...old, page: Math.max(0, (old.page ?? 0) - 1) }))} />
      </>}
    </View>
    <FilterSheet
      open={filterOpen}
      onClose={() => setFilterOpen(false)}
      activeCount={activeCount}
      onClear={() => setFilter({ status: undefined, priority: undefined, due: undefined, clubId: undefined, eventId: undefined })}
    >
      <FilterGroup title="Trạng thái" options={statusOptions} selected={statuses} onSelect={(value) => setFilter({ status: toggleValue(statuses, value) })} />
      <FilterGroup title="Mức ưu tiên" options={priorityOptions} selected={priorities} onSelect={(value) => setFilter({ priority: toggleValue(priorities, value) })} />
      <FilterGroup title="Hạn hoàn thành" options={dueOptions} selected={[query.due ?? 'ALL']} onSelect={(value) => setFilter({ due: value === 'ALL' ? undefined : value })} />
      {facets.error && <ErrorState error={facets.error} onRetry={() => { void facets.refetch() }} />}
      {facets.data && <>
        <FilterGroup title="Câu lạc bộ" options={clubOptions} selected={[query.clubId ?? 'ALL']} onSelect={(value) => setFilter({ clubId: value === 'ALL' ? undefined : value, eventId: undefined })} />
        {eventOptions.length > 1 && <FilterGroup title="Sự kiện" options={eventOptions} selected={[query.eventId ?? 'ALL']} onSelect={(value) => setFilter(value === 'ALL' ? { eventId: undefined } : { eventId: value, clubId: undefined })} />}
      </>}
    </FilterSheet>
  </ScreenContainer>
}
