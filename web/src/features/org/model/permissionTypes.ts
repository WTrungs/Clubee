/** Khóa quyền cũ mà mock còn dùng ở các chỗ kiểm quyền; mỗi khóa ứng với một nhóm quyền nhỏ trong danh mục. */
export const PERMISSION_KEYS = [
  'CONFIGURE_CLUB',
  'MANAGE_TERMS',
  'MANAGE_DEPARTMENTS',
  'ASSIGN_POSITIONS',
  'EDIT_PERMISSIONS',
  'MANAGE_MEMBERS',
  'CREATE_EVENT',
  'APPROVE_EVENT',
  'RUN_EVENT',
  'MANAGE_EVENT_STAFF',
  'ASSIGN_TASK',
  'MANAGE_SESSIONS',
  'SEND_ANNOUNCEMENT',
  'MANAGE_DOCUMENTS',
  'MANAGE_ASSETS',
  'PROPOSE_EXPENSE',
  'APPROVE_EXPENSE',
  'RECORD_LEDGER',
] as const

export type PermissionKey = (typeof PERMISSION_KEYS)[number]
