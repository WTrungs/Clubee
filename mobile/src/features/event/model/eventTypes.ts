import type { Registration } from '@/features/schedule/model/scheduleTypes'
export interface EventDetail {
  id: string; clubId: string; name: string; description: string; startAt: string; endAt: string
  status: 'DRAFT' | 'PENDING_APPROVAL' | 'APPROVED' | 'REGISTRATION_OPEN' | 'ONGOING' | 'ENDED' | 'SETTLED' | 'CLOSED' | 'CANCELLED'
  format: 'OFFLINE' | 'ONLINE'; location: string | null; onlineUrl: string | null
  cancellationReason?: string | null
  capacity: number | null; confirmedCount: number; waitlistCount: number; registrationDeadline: string | null
  myRegistration: Registration | null; allowedActions: string[]; version: number
  lastScheduleChange: { fromStartAt: string; toStartAt: string; reason: string } | null
}
