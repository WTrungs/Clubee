import type { FileRef, PersonRef } from '@/api/commonTypes'

export type TaskStatus = 'ASSIGNED' | 'IN_PROGRESS' | 'PENDING_REVIEW' | 'DONE' | 'CANCELLED'
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'
export type TaskAction = 'START' | 'SUBMIT' | 'APPROVE' | 'REQUEST_CHANGES' | 'CANCEL' | 'REASSIGN' | 'CHANGE_DUE'
export interface TaskSummary {
  id: string; clubId: string; clubName: string; title: string
  scope: { type: 'CLUB' | 'EVENT' | 'SUBCOMMITTEE'; id: string | null; name: string; eventId: string | null; eventName: string | null }
  assigner: PersonRef; owner: PersonRef; collaborators: PersonRef[]
  dueAt: string; priority: TaskPriority; status: TaskStatus; overdue: boolean; dueSoon: boolean
  allowedActions: TaskAction[]; version: number
}
export interface TaskDetail extends TaskSummary {
  description: string; submission: { note: string | null; attachments: FileRef[]; submittedAt: string } | null
  reviewComment: string | null; readOnlyReason: string | null; cancelReason: string | null
  history: Array<{ id: string; at: string; actor: PersonRef; fromStatus: TaskStatus | null; toStatus: TaskStatus; note: string | null }>
  overdueHistory: Array<{ dueAt: string; flaggedAt: string }>
}
export interface TaskQuery {
  q?: string; status?: TaskStatus[]; priority?: TaskPriority[]; due?: 'OVERDUE' | 'THIS_WEEK' | 'LATER'
  clubId?: string; eventId?: string; page?: number; size?: number
}
export interface TaskComment {
  id: string; author: PersonRef; body: string | null; attachments: FileRef[]; createdAt: string
  hidden: { by: PersonRef; at: string } | null; allowedActions: Array<'HIDE'>
}
export interface TaskCommentList { comments: TaskComment[]; canComment: boolean }
