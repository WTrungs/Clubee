import type { PersonRef } from '@/api/commonTypes'

export type NotificationKind = 'SYSTEM' | 'MANUAL'

/** 10 loại thông báo (đồng bộ với PR #11 gồm ASSET). */
export type NotificationCategory =
  | 'MEMBERSHIP'
  | 'POSITION'
  | 'TASK'
  | 'EVENT'
  | 'SESSION'
  | 'FINANCE'
  | 'TERM'
  | 'ANNOUNCEMENT'
  | 'RECRUITMENT'
  | 'ASSET'

export type NotificationTargetType =
  | 'CLUB'
  | 'STRUCTURE'
  | 'MEMBERS'
  | 'TASK'
  | 'EVENT'
  | 'EVENT_SHARED'
  | 'SESSION'
  | 'FINANCE'
  | 'ADVANCE'
  | 'DUES'
  | 'TERM'
  | 'HANDOVER'
  | 'DIRECTORY'
  | 'INVITATION'
  | 'APPLICATION'
  | 'RECRUITMENT'
  | 'ASSET_LOAN'
  | 'CONTRIBUTION'
  | 'ROLES'

export interface NotificationTarget {
  type: NotificationTargetType
  clubId: string | null
  id: string | null
}

export interface NotificationSummary {
  id: string
  kind: NotificationKind
  category: NotificationCategory
  title: string
  clubId: string | null
  clubName: string | null
  createdAt: string
  readAt: string | null
  target: NotificationTarget | null
  pinned: boolean
}

export interface NotificationDetail extends NotificationSummary {
  body: string
  sender: PersonRef | null
}

export interface NotificationChannelPreference {
  category: NotificationCategory
  email: boolean
  push: boolean
}

export interface NotificationPreferences {
  categories: NotificationChannelPreference[]
  updatedAt: string | null
  version: number
}

export interface UpdateNotificationPreferencesRequest {
  categories: NotificationChannelPreference[]
  version: number
}

export interface UnreadCount {
  count: number
}

export interface NotificationQuery {
  category?: NotificationCategory
  unread?: boolean
  q?: string
  page?: number
  size?: number
}

/** FR-NOT-04: đăng ký token FCM thiết bị Android. */
export interface DeviceTokenRequest {
  token: string
  platform: 'ANDROID'
}
