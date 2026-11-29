import { httpClient } from '@/api/httpClient'
import type { AttendanceActivityRef, AttendanceCheckIn, AttendanceCheckInRequest } from './attendanceTypes'

function base(activity: AttendanceActivityRef): string {
  const club = `/clubs/${encodeURIComponent(activity.clubId)}`
  const id = encodeURIComponent(activity.id)
  return activity.type === 'SESSION' ? `${club}/sessions/${id}/attendance` : `${club}/events/${id}/attendance`
}

export const attendanceRepository = {
  /** FR-ATT-06 */
  checkIn: (activity: AttendanceActivityRef, request: AttendanceCheckInRequest) =>
    httpClient.post<AttendanceCheckIn>(`${base(activity)}/check-ins`, request),
}
