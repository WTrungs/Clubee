export interface CalendarItem {
  type: 'SESSION' | 'EVENT'; id: string; clubId: string; clubName: string; title: string
  startAt: string; endAt: string; location: string; cancelled: boolean
  relations: Array<'AUDIENCE' | 'CREATOR' | 'REGISTERED' | 'WAITLISTED' | 'STAFF' | 'OPEN'>
}
export interface CalendarData { from: string; to: string; items: CalendarItem[]; clubs: Array<{ id: string; name: string }> }
export interface Registration {
  id: string; status: 'CONFIRMED' | 'WAITLISTED' | 'RECONFIRM_PENDING' | 'CANCELLED'
  waitlistPosition: number | null; registeredAt: string; promotedAt: string | null
  cancelDeadline: string; reconfirmDeadline?: string | null; allowedActions: Array<'CANCEL' | 'RECONFIRM'>
}
export interface AbsenceRequest {
  id: string; status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN'; reason: string; createdAt: string
  decision: { by: { id: string; fullName: string }; at: string; note: string | null } | null
  version: number; allowedActions: Array<'WITHDRAW'>
}
export interface SessionDetail {
  id: string; clubId: string; title: string; description: string; startAt: string; endAt: string; location: string
  capacity: number | null; registrationDeadline: string | null; cancelled: boolean; attendanceClosed: boolean
  cancellation?: { by: { id: string; fullName: string }; at: string; reason: string } | null
  seats: { capacity: number; taken: number; waitlist: number } | null
  myRegistration: Registration | null; myAbsenceRequest: AbsenceRequest | null
  allowedActions: string[]; version: number
}
