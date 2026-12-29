import { httpClient } from '@/api/httpClient'
import type { CalendarData, SessionDetail } from './scheduleTypes'
const session = (clubId: string, id: string) => `/clubs/${encodeURIComponent(clubId)}/sessions/${encodeURIComponent(id)}`
export const scheduleRepository = {
  /** Bỏ trống `clubId` thì lấy lịch của mọi CLB và sự kiện người dùng có tham gia. */
  calendar: (from: string, to: string, clubId?: string) => httpClient.get<CalendarData>('/me/calendar', { query: { from, to, clubId } }),
  session: (clubId: string, id: string) => httpClient.get<SessionDetail>(session(clubId, id)),
  register: (clubId: string, id: string) => httpClient.post<SessionDetail>(`${session(clubId, id)}/registrations`, {}),
  cancel: (clubId: string, id: string, registrationId: string) => httpClient.post<SessionDetail>(`${session(clubId, id)}/registrations/${encodeURIComponent(registrationId)}/cancellation`, {}),
  absence: (clubId: string, id: string, reason: string) => httpClient.post<SessionDetail>(`${session(clubId, id)}/absence-requests`, { reason }),
  withdraw: (clubId: string, id: string, requestId: string, version: number) => httpClient.post<SessionDetail>(`${session(clubId, id)}/absence-requests/${encodeURIComponent(requestId)}/withdrawal`, { version }),
}
