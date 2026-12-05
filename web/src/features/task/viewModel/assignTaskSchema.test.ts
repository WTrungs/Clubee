import { describe, expect, it } from 'vitest'
import { formatDate } from '@/shared/format/formatDate'
import { assignTaskSchema } from './assignTaskSchema'

const tomorrow = formatDate(new Date(Date.now() + 24 * 60 * 60 * 1000))
const base = {
  title: 'Thiết kế poster',
  description: '',
  scopeKey: 'DEPARTMENT:d-media',
  ownerId: 'u-ha',
  collaboratorIds: ['u-vy'],
  startDate: formatDate(new Date()),
  startTime: '00:00',
  prerequisiteIds: [] as string[],
  dueDate: tomorrow,
  dueTime: '21:00',
  priority: 'HIGH' as const,
}

const firstIssue = (values: typeof base) => {
  const result = assignTaskSchema.safeParse(values)
  return result.success ? null : result.error.issues[0]
}

describe('assignTaskSchema', () => {
  it('accepts a valid assignment', () => {
    expect(assignTaskSchema.safeParse(base).success).toBe(true)
  })

  it('requires a due date in the future, in dd/mm/yyyy', () => {
    expect(firstIssue({ ...base, dueDate: '2026-11-02' })?.message).toBe('Nhập ngày dạng dd/mm/yyyy.')
    expect(firstIssue({ ...base, dueDate: '31/02/2030' })?.message).toBe('Ngày không tồn tại.')
    expect(firstIssue({ ...base, dueDate: '01/01/2020' })?.message).toBe('Hạn phải sau thời điểm hiện tại.')
  })

  it('keeps the start no later than the due date (BR-TASK-04)', () => {
    const issue = firstIssue({ ...base, startDate: formatDate(new Date(Date.now() + 3 * 24 * 60 * 60 * 1000)) })
    expect(issue).toMatchObject({ path: ['startDate'], message: 'Thời điểm bắt đầu không được sau hạn.' })
  })

  it('caps prerequisites at 10', () => {
    const ids = Array.from({ length: 11 }, (_, index) => `t-${index}`)
    expect(firstIssue({ ...base, prerequisiteIds: ids })?.message).toBe('Chọn tối đa 10 việc tiền đề.')
  })

  it('rejects the owner also listed as collaborator', () => {
    const issue = firstIssue({ ...base, collaboratorIds: ['u-ha'] })
    expect(issue?.path).toEqual(['collaboratorIds'])
  })

  it('requires an owner and a scope', () => {
    expect(firstIssue({ ...base, ownerId: '' })?.message).toBe('Chọn người chính.')
    expect(firstIssue({ ...base, scopeKey: '' })?.message).toBe('Chọn ban hoặc tiểu ban.')
  })
})
