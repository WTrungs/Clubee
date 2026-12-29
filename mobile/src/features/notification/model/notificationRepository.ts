import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type {
  DeviceTokenRequest,
  NotificationDetail,
  NotificationPreferences,
  NotificationQuery,
  NotificationSummary,
  UnreadCount,
  UpdateNotificationPreferencesRequest,
} from './notificationTypes'

const one = (id: string) => `/me/notifications/${encodeURIComponent(id)}`

export const notificationRepository = {
  list: (query: NotificationQuery) =>
    httpClient.get<Page<NotificationSummary>>('/me/notifications', {
      query: { category: query.category, unread: query.unread ? 'true' : undefined, q: query.q, page: query.page, size: query.size },
    }),
  unreadCount: () => httpClient.get<UnreadCount>('/me/notifications/unread-count'),
  get: (id: string) => httpClient.get<NotificationDetail>(one(id)),
  markRead: (id: string) => httpClient.post<NotificationSummary>(`${one(id)}/read`),
  markAllRead: () => httpClient.post<void>('/me/notifications/read-all'),
  preferences: () => httpClient.get<NotificationPreferences>('/me/notification-preferences'),
  updatePreferences: (request: UpdateNotificationPreferencesRequest) =>
    httpClient.put<NotificationPreferences>('/me/notification-preferences', request),
  registerDeviceToken: (request: DeviceTokenRequest) => httpClient.post<{ registered: boolean }>('/me/device-tokens', request),
}
