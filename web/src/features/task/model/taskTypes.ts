import type { FileRef, PersonRef } from '@/api/commonTypes'

export type { FileRef, PersonRef }

/** ST-TASK: Mới giao → Đang làm → Chờ nghiệm thu → Hoàn thành; Chờ nghiệm thu → Đang làm; → Đã hủy. */
export type TaskStatus = 'ASSIGNED' | 'IN_PROGRESS' | 'PENDING_REVIEW' | 'DONE' | 'CANCELLED'

export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'

/** Chuyển trạng thái của FR-TASK-03, 04 và hủy việc của FR-TASK-05. */
export type TaskTransitionAction = 'START' | 'SUBMIT' | 'APPROVE' | 'REQUEST_CHANGES' | 'CANCEL'

/** Sửa việc mà trạng thái giữ nguyên (FR-TASK-05): đổi người chính, người phối hợp, đổi thời gian, đổi việc tiền đề. */
export type TaskEditAction = 'REASSIGN' | 'CHANGE_DUE' | 'CHANGE_PREREQUISITES'

export type TaskAction = TaskTransitionAction | TaskEditAction

/** Trường được đổi; người nghiệm thu chỉ đổi khi xử lý tồn đọng của người đã rời CLB (FR-MEM-09). */
export type TaskChangeField = 'OWNER' | 'COLLABORATORS' | 'ASSIGNER' | 'DUE_AT' | 'START_AT' | 'PREREQUISITES'

interface TaskChangeBase {
  id: string
  at: string
  actor: PersonRef
  reason: string
}

/** Một lần đổi người, đổi thời gian hoặc đổi việc tiền đề; họ tên và tên việc chụp lúc đổi (BR-DATA-02). */
export type TaskChange = TaskChangeBase &
  (
    | { field: 'DUE_AT'; fromDueAt: string; toDueAt: string }
    | { field: 'START_AT'; fromStartAt: string; toStartAt: string }
    | { field: 'PREREQUISITES'; fromTasks: string[]; toTasks: string[] }
    | { field: 'OWNER' | 'COLLABORATORS' | 'ASSIGNER'; fromPeople: string[]; toPeople: string[] }
  )

export type TaskScopeType = 'CLUB' | 'EVENT' | 'DEPARTMENT' | 'SUBCOMMITTEE'

export type DueFilter = 'OVERDUE' | 'THIS_WEEK' | 'LATER'

export interface TaskScope {
  type: TaskScopeType
  id: string
  name: string
  eventId: string | null
  eventName: string | null
}

export interface TaskSubmission {
  note: string
  attachments: FileRef[]
  submittedAt: string
}

export interface TaskHistoryEntry {
  id: string
  at: string
  actor: PersonRef
  fromStatus: TaskStatus | null
  toStatus: TaskStatus
  note: string | null
}

export interface TaskSummary {
  id: string
  clubId: string
  clubName: string
  title: string
  scope: TaskScope
  assigner: PersonRef
  owner: PersonRef
  collaborators: PersonRef[]
  startAt: string
  dueAt: string
  priority: TaskPriority
  status: TaskStatus
  openPrerequisiteCount: number
  /** BR-TASK-03: cờ quá hạn do máy chủ tính, không phải trạng thái. */
  overdue: boolean
  /** Còn trong khoảng nhắc trước hạn mà CLB cấu hình (FR-TASK-06). */
  dueSoon: boolean
  allowedActions: TaskAction[]
  version: number
  actionRequired: boolean
}

export interface TaskDetail extends TaskSummary {
  description: string
  submission: TaskSubmission | null
  reviewComment: string | null
  /** Câu máy chủ giải thích vì sao việc chỉ xem được (sự kiện Đã đóng, Đã hủy); null khi không bị khóa. */
  readOnlyReason: string | null
  /** Lý do hủy khi việc Đã hủy. */
  cancelReason: string | null
  history: TaskHistoryEntry[]
  /** Các lần đổi người, đổi hạn, mới nhất trước (FR-TASK-05). */
  changes: TaskChange[]
  /** Các lần hệ thống ghi nhận quá hạn, mỗi hạn một lần, mới nhất trước; đổi hạn không xóa (BR-TASK-03). */
  overdueHistory: OverdueMark[]
  prerequisites: TaskLink[]
  dependents: TaskLink[]
  createdAt: string
}

export const MAX_PREREQUISITES = 10

export interface TaskLink {
  id: string
  clubId: string
  title: string
  status: TaskStatus
  canOpen: boolean
  scopeName: string | null
  owner: PersonRef | null
  dueAt: string | null
  overdue: boolean
}

export interface OverdueMark {
  dueAt: string
  flaggedAt: string
}

/** Gửi trường nào thì đổi trường đó; lý do luôn bắt buộc (FR-TASK-05). */
export interface UpdateTaskRequest {
  ownerId?: string
  collaboratorIds?: string[]
  startAt?: string
  dueAt?: string
  prerequisiteIds?: string[]
  reason: string
  version: number
}

export interface TaskTransitionRequest {
  action: TaskTransitionAction
  version: number
  /** Ghi chú khi nộp kết quả. */
  note?: string
  /** Nhận xét bắt buộc khi yêu cầu làm lại (FR-TASK-04), lý do bắt buộc khi hủy (FR-TASK-05). */
  reason?: string
  attachmentIds?: string[]
}

export interface CreateTaskRequest {
  title: string
  description: string
  scopeType: TaskScopeType
  scopeId: string
  ownerId: string
  collaboratorIds: string[]
  startAt: string
  dueAt: string
  prerequisiteIds: string[]
  priority: TaskPriority
}

export interface AssignableMember extends PersonRef {
  departmentName: string | null
  /** FR-TASK-09: số việc đang làm chính của người này trong CLB. */
  openTaskCount: number
}

/** Phạm vi người dùng được giao việc (BR-TASK-01) kèm người nhận hợp lệ. */
export interface AssignableScope {
  type: TaskScopeType
  id: string
  name: string
  eventName: string | null
  members: AssignableMember[]
  /** Tham số CLB: giao thêm mà vượt số việc đang làm này thì cảnh báo, không chặn (FR-TASK-09). */
  overloadThreshold: number
}

export interface TaskQuery {
  status?: TaskStatus[]
  priority?: TaskPriority[]
  due?: DueFilter
  clubId?: string
  eventId?: string
  departmentId?: string
  assigneeId?: string
  q?: string
  page?: number
  size?: number
  sort?: string
}

export interface TaskFacets {
  clubs: Array<{ id: string; name: string }>
  events: Array<{ id: string; name: string; clubName: string }>
}

/** FR-TASK-02: giá trị lọc Công việc của CLB, lấy từ các việc người gọi được xem. */
export interface ClubTaskFacets {
  departments: Array<{ id: string; name: string }>
  people: PersonRef[]
  events: Array<{ id: string; name: string }>
}

/** FR-TASK-08: phạm vi xem khối lượng việc: toàn CLB (ban chủ nhiệm), một ban, một sự kiện. */
export type WorkloadScopeType = 'CLUB' | 'DEPARTMENT' | 'EVENT'

export interface WorkloadScope {
  type: WorkloadScopeType
  /** Bằng `null` khi là toàn CLB. */
  id: string | null
  name: string
}

/** Một người trong phạm vi: việc làm chính còn mở (Mới giao, Đang làm, Chờ nghiệm thu), trong đó quá hạn, và việc phối hợp còn mở. */
export interface WorkloadRow {
  person: PersonRef
  /** Ban chính, vai trong BTC, hoặc ghi chú người ngoài phạm vi còn giữ việc. */
  detail: string | null
  onLeave: boolean
  open: number
  overdue: number
  collaborating: number
}

export interface Workload {
  scope: WorkloadScope
  rows: WorkloadRow[]
}

export interface TimelineTask {
  id: string
  clubId: string
  title: string
  scopeName: string
  status: TaskStatus
  owner: PersonRef
  startAt: string
  dueAt: string
  overdue: boolean
  prerequisiteIds: string[]
  version: number
  allowedActions: TaskAction[]
}

export interface TaskTimeline {
  scopes: WorkloadScope[]
  scope: WorkloadScope
  from: string
  to: string
  tasks: TimelineTask[]
}

export interface TimelineQuery {
  scopeType?: WorkloadScopeType
  scopeId?: string | null
  from: string
  to: string
}

export interface TimelineExportQuery extends TimelineQuery {
  status: 'OPEN' | 'ALL' | TaskStatus
  ownerId?: string
  overdue?: boolean
}

/** FR-TASK-07: người viết hoặc người giao ẩn được bình luận, không xóa. */
export type TaskCommentAction = 'HIDE'

export interface TaskComment {
  id: string
  author: PersonRef
  /** null khi bình luận đã bị ẩn: nội dung và tệp không trả về nữa. */
  body: string | null
  attachments: FileRef[]
  createdAt: string
  hidden: { by: PersonRef; at: string } | null
  allowedActions: TaskCommentAction[]
}

export interface TaskCommentList {
  comments: TaskComment[]
  /** Người giao, người chính, người phối hợp viết được khi việc chưa hủy và sự kiện chưa khóa. */
  canComment: boolean
}

export interface CreateTaskCommentRequest {
  body: string
  attachmentIds: string[]
}
