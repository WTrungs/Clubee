import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { reachesTask } from '@/api/mocks/mockTaskPrerequisites'
import type { DbTask } from '@/api/mocks/seed/taskSeed'
import { notificationRepository } from '@/features/notification/model/notificationRepository'
import { signInAs } from '@/testUtils'
import { taskRepository } from '../model/taskRepository'
import type { CreateTaskRequest, UpdateTaskRequest } from '../model/taskTypes'
import { changeText, needsDialog, prerequisiteWarning } from './taskDisplay'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const stored = (id: string) => {
  const task = db.tasks.find((candidate) => candidate.id === id)
  if (!task) throw new Error(`Thiếu việc ${id}`)
  return task
}
const update = (id: string, changes: Omit<UpdateTaskRequest, 'version'>) => taskRepository.update('c-guitar', id, { version: stored(id).version, ...changes })
const inDays = (days: number) => new Date(Date.now() + days * 24 * 60 * 60 * 1000).toISOString()
const fieldMessages = (error: ApiError | null) => error?.fieldErrors.map((item) => `${item.field}: ${item.message}`)
const reason = 'Sắp lại thứ tự công việc.'

const createRequest = (changes: Partial<CreateTaskRequest>): CreateTaskRequest => ({
  title: 'Đăng bài giới thiệu đêm nhạc',
  description: '',
  scopeType: 'DEPARTMENT',
  scopeId: 'd-media',
  ownerId: 'u-ha',
  collaboratorIds: [],
  startAt: inDays(1),
  dueAt: inDays(4),
  prerequisiteIds: [],
  priority: 'MEDIUM',
  ...changes,
})

describe('task prerequisites (FR-TASK-01, 05)', () => {
  it('shows each prerequisite and the tasks waiting on it, and counts the unfinished ones', async () => {
    signInAs('u-ha')
    const invite = await taskRepository.get('c-guitar', 't-invite')
    expect(invite.openPrerequisiteCount).toBe(1)
    expect(invite.prerequisites).toMatchObject([{ id: 't-poster', status: 'IN_PROGRESS', owner: { id: 'u-ha' }, scopeName: 'Ban Truyền thông', canOpen: true }])
    const poster = await taskRepository.get('c-guitar', 't-poster')
    expect(poster.openPrerequisiteCount).toBe(0)
    expect(poster.dependents.map((item) => item.id)).toEqual(['t-invite'])
  })

  it('shows only the title and status of a prerequisite the viewer cannot open', async () => {
    signInAs('u-nam')
    const script = await taskRepository.get('c-guitar', 't-mc-script')
    expect(script.prerequisites).toEqual([
      { id: 't-setlist', clubId: 'c-guitar', title: 'Lên danh sách tiết mục', status: 'PENDING_REVIEW', canOpen: false, scopeName: null, owner: null, dueAt: null, overdue: false },
    ])
  })

  it('lets the assigner add a prerequisite while keeping one that was cancelled after it was picked', async () => {
    Object.assign(stored('t-mc-script'), { prerequisiteIds: ['t-old-banner'] })
    signInAs('u-bao')
    const saved = await update('t-mc-script', { prerequisiteIds: ['t-old-banner', 't-setlist'], reason })
    expect(saved.prerequisites.map((item) => item.id)).toEqual(['t-old-banner', 't-setlist'])
  })

  it('reminds but never blocks starting a task whose prerequisites are unfinished', async () => {
    signInAs('u-ha')
    const started = await taskRepository.transition('c-guitar', 't-invite', { action: 'START', version: stored('t-invite').version })
    expect(started.status).toBe('IN_PROGRESS')
    expect(needsDialog({ openPrerequisiteCount: 1 }, 'START')).toBe(true)
    expect(needsDialog({ openPrerequisiteCount: 0 }, 'START')).toBe(false)
    expect(needsDialog({ openPrerequisiteCount: 0 }, 'SUBMIT')).toBe(true)
    expect(prerequisiteWarning(2, 'SUBMIT')).toBe('Còn 2 việc tiền đề chưa xong. Bạn vẫn nộp kết quả được, nhưng nên xem lại các việc đó trước.')
    expect(prerequisiteWarning(2, 'APPROVE')).toBeNull()
  })

  it('rejects itself, cycles, other clubs, cancelled tasks and more than 10', async () => {
    signInAs('u-linh')
    expect(fieldMessages(await fail(update('t-poster', { prerequisiteIds: ['t-poster'], reason })))).toEqual([
      'prerequisiteIds: Việc không thể là việc tiền đề của chính nó.',
    ])
    expect(fieldMessages(await fail(update('t-poster', { prerequisiteIds: ['t-invite'], reason })))).toEqual([
      'prerequisiteIds: Chọn việc này sẽ tạo vòng phụ thuộc: một việc tiền đề đang chờ chính việc này.',
    ])
    expect(fieldMessages(await fail(update('t-poster', { prerequisiteIds: ['t-speaking'], reason })))).toEqual([
      'prerequisiteIds: Việc tiền đề phải là việc của CLB này mà bạn xem được.',
    ])
    expect(fieldMessages(await fail(update('t-poster', { prerequisiteIds: ['t-old-banner'], reason })))).toEqual([
      'prerequisiteIds: Việc đã hủy không làm việc tiền đề được.',
    ])
    const many = db.tasks.filter((task) => task.clubId === 'c-guitar' && task.id !== 't-poster').slice(0, 11).map((task) => task.id)
    expect(fieldMessages(await fail(update('t-poster', { prerequisiteIds: many, reason })))).toEqual(['prerequisiteIds: Chọn tối đa 10 việc tiền đề.'])
    expect(stored('t-poster')).toMatchObject({ prerequisiteIds: ['t-photo-oct'], version: 1, changes: [] })
  })

  it('records a prerequisite change with task titles and tells the people working on it', async () => {
    signInAs('u-linh')
    const saved = await update('t-intro-post', { prerequisiteIds: ['t-poster', 't-teaser'], reason })
    expect(saved.prerequisites.map((item) => item.id)).toEqual(['t-poster', 't-teaser'])
    expect(saved.openPrerequisiteCount).toBe(2)
    expect(saved.changes[0]).toMatchObject({ field: 'PREREQUISITES', fromTasks: [], toTasks: ['Thiết kế poster Đêm nhạc Mùa đông', 'Quay video teaser 30 giây'], reason })
    expect(saved.changes.map(changeText)[0]).toBe('đổi việc tiền đề từ không có việc nào thành “Thiết kế poster Đêm nhạc Mùa đông”, “Quay video teaser 30 giây”')
    signInAs('u-ha')
    const titles = (await notificationRepository.list({ category: 'TASK' })).content.map((notification) => notification.title)
    expect(titles).toContain('Việc tiền đề của Viết bài giới thiệu thành viên mới đã thay đổi')
  })

  it('keeps the start no later than the due date and logs a start change (BR-TASK-04)', async () => {
    signInAs('u-linh')
    expect(fieldMessages(await fail(update('t-intro-post', { startAt: inDays(30), reason })))).toEqual(['startAt: Thời điểm bắt đầu không được sau hạn.'])
    const nextStart = inDays(1)
    const saved = await update('t-intro-post', { startAt: nextStart, reason })
    expect(Date.parse(saved.startAt)).toBe(Date.parse(nextStart))
    expect(saved.changes[0]).toMatchObject({ field: 'START_AT', toStartAt: nextStart })
    expect(saved.changes.map(changeText)[0]).toMatch(/^đổi thời điểm bắt đầu từ .+ thành .+$/)
  })

  it('checks the start and prerequisites when a task is assigned', async () => {
    signInAs('u-linh')
    expect(fieldMessages(await fail(taskRepository.create('c-guitar', createRequest({ startAt: inDays(5) }))))).toEqual([
      'startAt: Thời điểm bắt đầu không được sau hạn.',
    ])
    expect(fieldMessages(await fail(taskRepository.create('c-guitar', createRequest({ startAt: '' }))))).toEqual(['startAt: Nhập thời điểm bắt đầu.'])
    const created = await taskRepository.create('c-guitar', createRequest({ prerequisiteIds: ['t-poster'] }))
    expect(created.prerequisites.map((item) => item.id)).toEqual(['t-poster'])
    expect((await taskRepository.get('c-guitar', 't-poster')).dependents.map((item) => item.id)).toContain(created.id)
  })

  it('follows prerequisite chains to find cycles', () => {
    const task = (id: string, prerequisiteIds: string[]) => ({ id, prerequisiteIds }) as DbTask
    const tasks = [task('a', []), task('b', ['a']), task('c', ['b'])]
    expect(reachesTask(tasks, ['c'], 'a')).toBe(true)
    expect(reachesTask(tasks, ['a'], 'c')).toBe(false)
  })
})
