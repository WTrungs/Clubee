import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { TaskSummary } from '../model/taskTypes'
import { TaskCard } from './TaskCard'

const task = (changes: Partial<TaskSummary>): TaskSummary => ({
  id: 't-1',
  clubId: 'c-guitar',
  clubName: 'CLB Guitar Sinh viên',
  title: 'Viết bài giới thiệu',
  scope: { type: 'DEPARTMENT', id: 'd-media', name: 'Ban Truyền thông', eventId: null, eventName: null },
  assigner: { id: 'u-linh', fullName: 'Đặng Khánh Linh' },
  owner: { id: 'u-ha', fullName: 'Lê Thu Hà' },
  collaborators: [],
  startAt: '2026-11-15T08:00:00+07:00',
  dueAt: '2026-11-18T21:00:00+07:00',
  priority: 'MEDIUM',
  status: 'ASSIGNED',
  openPrerequisiteCount: 0,
  overdue: false,
  dueSoon: false,
  allowedActions: [],
  actionRequired: false,
  version: 1,
  ...changes,
})

describe('TaskCard due flags (FR-TASK-06)', () => {
  it('shows the due-soon badge only when the server says so', () => {
    const { rerender } = render(<TaskCard task={task({ dueSoon: true })} showClub={false} onOpen={() => {}} onAction={() => {}} />)
    expect(screen.getByText('Sắp đến hạn')).toBeInTheDocument()
    rerender(<TaskCard task={task({ dueSoon: false })} showClub={false} onOpen={() => {}} onAction={() => {}} />)
    expect(screen.queryByText('Sắp đến hạn')).not.toBeInTheDocument()
  })

  it('tells screen readers a task is overdue', () => {
    render(<TaskCard task={task({ overdue: true, dueAt: '2026-11-10T21:00:00+07:00' })} showClub={false} onOpen={() => {}} onAction={() => {}} />)
    expect(screen.getByText('(quá hạn)')).toBeInTheDocument()
  })

  it('shows only the date, not overdue, when the due date passed but the server does not flag it (closed event)', () => {
    const pastDue = '2026-01-10T21:00:00+07:00'
    render(<TaskCard task={task({ overdue: false, dueAt: pastDue, status: 'IN_PROGRESS' })} showClub={false} onOpen={() => {}} onAction={() => {}} />)
    expect(screen.getByText('21:00 10/01/2026')).toBeInTheDocument()
    expect(screen.queryByText(/Quá hạn/)).not.toBeInTheDocument()
    expect(screen.queryByText('(quá hạn)')).not.toBeInTheDocument()
  })

  it('keeps the attention dot outside the clamped title so a long title cannot hide it', () => {
    const title = 'Chuẩn bị '.repeat(20).trim()
    render(<TaskCard task={task({ title, actionRequired: true })} showClub={false} onOpen={() => {}} onAction={() => {}} />)
    const button = screen.getByRole('button', { name: new RegExp(`^${title}.*Cần bạn xử lý$`) })
    const clamped = screen.getByText(title)
    expect(clamped).toHaveClass('line-clamp-2')
    expect(clamped).not.toContainElement(screen.getByText('Cần bạn xử lý'))
    expect(button).toContainElement(screen.getByText('Cần bạn xử lý'))
  })

  it('has no attention dot when the server does not flag the task', () => {
    render(<TaskCard task={task({ actionRequired: false })} showClub={false} onOpen={() => {}} onAction={() => {}} />)
    expect(screen.queryByText('Cần bạn xử lý')).not.toBeInTheDocument()
  })
})
