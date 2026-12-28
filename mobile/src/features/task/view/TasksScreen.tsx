import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useRouter } from 'expo-router'
import { CheckSquare } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { ScrollView, Text, View } from 'react-native'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { formatDateTime } from '@/shared/format/formatDate'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ClubBannerHeader } from '@/shared/ui/ClubBannerHeader'
import { FilterChip, LoadMoreFooter, SearchInput } from '@/shared/ui/ListControls'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { EmptyState, ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { taskRepository } from '../model/taskRepository'
import type { TaskPriority, TaskQuery, TaskStatus } from '../model/taskTypes'
import { taskPriorities, taskStatuses } from '../viewModel/taskDisplay'

export function TasksScreen() {
  const { user } = useSession()
  return <TasksContent key={user?.id} />
}
function TasksContent() {
  const { user } = useSession(), { colors } = useAppTheme(), router = useRouter()
  const [keyword, setKeyword] = useState('')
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
  const toggleStatus = (value: TaskStatus) => setFilter({ status: query.status?.includes(value) ? query.status.filter((s) => s !== value) : [...(query.status ?? []), value] })
  const togglePriority = (value: TaskPriority) => setFilter({ priority: query.priority?.includes(value) ? query.priority.filter((p) => p !== value) : [...(query.priority ?? []), value] })
  return <ScreenContainer header={<ClubBannerHeader title="Công việc của tôi" />} refreshing={list.isRefetching} onRefresh={() => { void list.refetch(); void facets.refetch() }}>
    <View className="gap-3 pb-4">
      <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>Việc bạn làm chính hoặc phối hợp, tổng hợp từ mọi CLB và sự kiện.</Text>
      <SearchInput value={keyword} onChangeText={setKeyword} placeholder="Tìm tên, mô tả công việc…" />
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>{(Object.keys(taskStatuses) as TaskStatus[]).map((s) => <FilterChip key={s} label={taskStatuses[s].label} selected={Boolean(query.status?.includes(s))} onPress={() => toggleStatus(s)} />)}</ScrollView>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>{(Object.keys(taskPriorities) as TaskPriority[]).map((p) => <FilterChip key={p} label={taskPriorities[p].label} selected={Boolean(query.priority?.includes(p))} onPress={() => togglePriority(p)} />)}</ScrollView>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>{([{ value: undefined, label: 'Mọi hạn' }, { value: 'OVERDUE', label: 'Quá hạn' }, { value: 'THIS_WEEK', label: 'Trong 7 ngày' }, { value: 'LATER', label: 'Sau 7 ngày' }] as const).map((f) => <FilterChip key={f.label} label={f.label} selected={query.due === f.value} onPress={() => setFilter({ due: f.value })} />)}</ScrollView>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>
        <FilterChip label="Mọi CLB" selected={!query.clubId} onPress={() => setFilter({ clubId: undefined, eventId: undefined })} />
        {(facets.data?.clubs ?? []).map((c) => <FilterChip key={c.id} label={c.name} selected={query.clubId === c.id} onPress={() => setFilter({ clubId: c.id, eventId: undefined })} />)}
      </ScrollView>
      {(facets.data?.events.length ?? 0) > 0 && <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 8 }}>
        <FilterChip label="Mọi sự kiện" selected={!query.eventId} onPress={() => setFilter({ eventId: undefined })} />
        {facets.data!.events.map((e) => <FilterChip key={e.id} label={e.name} selected={query.eventId === e.id} onPress={() => setFilter({ eventId: e.id, clubId: undefined })} />)}
      </ScrollView>}
      <Button variant="ghost" size="sm" onPress={() => { setKeyword(''); setQuery({ page: 0, size: 10 }) }}>Xóa bộ lọc</Button>
      {facets.error && <ErrorState error={facets.error} onRetry={() => { void facets.refetch() }} />}
      {list.isPending ? <LoadingBlock /> : list.error ? <ErrorState error={list.error} onRetry={() => { void list.refetch() }} /> : <>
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
  </ScreenContainer>
}
