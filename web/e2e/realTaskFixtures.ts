import type { Page } from '@playwright/test'
import { apiWrite, type Club, type Member } from './realFixtures.ts'

export async function createTaskEvent(page: Page, club: Club, lead: Member, name: string): Promise<string> {
  const start = Date.now() + 7 * 86_400_000
  const event = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/events`, {
    name, description: 'Sự kiện dành cho kiểm thử công việc.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: null,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: lead.id,
  })
  return event.id
}

export async function addTaskCollaborator(page: Page, club: Club, eventId: string, lead: Member, ...members: Member[]): Promise<void> {
  const sub = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/events/${eventId}/subcommittees`, {
    name: 'Hậu cần', description: 'Tiểu ban kiểm thử.', quota: 3, leadUserId: lead.id,
  })
  for (const member of members) {
    await apiWrite(page, `/clubs/${club.id}/events/${eventId}/subcommittees/${sub.id}/members`, { userId: member.id })
  }
}
