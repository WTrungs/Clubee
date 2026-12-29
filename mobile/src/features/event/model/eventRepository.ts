import { httpClient } from '@/api/httpClient'
import type { Registration } from '@/features/schedule/model/scheduleTypes'
import type { EventDetail } from './eventTypes'
const event = (clubId: string, id: string) => `/clubs/${encodeURIComponent(clubId)}/events/${encodeURIComponent(id)}`
export const eventRepository = {
  get: (clubId: string, id: string) => httpClient.get<EventDetail>(event(clubId, id)),
  register: (clubId: string, id: string) => httpClient.post<Registration>(`${event(clubId, id)}/registrations`),
  cancel: (clubId: string, id: string, regId: string) => httpClient.post<Registration>(`${event(clubId, id)}/registrations/${encodeURIComponent(regId)}/cancellation`),
  reconfirm: (clubId: string, id: string, regId: string) => httpClient.post<Registration>(`${event(clubId, id)}/registrations/${encodeURIComponent(regId)}/reconfirmation`),
}
