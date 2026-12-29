import type { Page } from '@playwright/test'
import { apiWrite, expect, type Club } from './realFixtures.ts'

export async function createSession(page: Page, club: Club, departmentId: string | null, title: string, delay = 300_000, duration = 3_600_000): Promise<string> {
  const start = Date.now() + delay
  const session = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/sessions`, {
    scopeType: departmentId ? 'DEPARTMENT' : 'CLUB', departmentId, title,
    description: 'Buổi sinh hoạt dành cho kiểm thử.', location: 'Phòng sinh hoạt CLB',
    startAt: new Date(start).toISOString(), endAt: new Date(start + duration).toISOString(),
    capacity: null, registrationDeadline: null,
  })
  return session.id
}

export async function createAttendanceEvent(page: Page, club: Club, title: string, days = 1): Promise<string> {
  const start = Date.now() + 300_000
  const event = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/events`, {
    name: title, description: 'Sự kiện dành cho kiểm thử.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + days * 86_400_000 - 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: null,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
  })
  return event.id
}

export async function closeSessionAttendance(page: Page, club: Club, id: string): Promise<void> {
  const response = await page.request.get(`/api/v1/clubs/${club.id}/sessions/${id}/attendance`)
  expect(response.ok()).toBe(true)
  const sheet = await response.json() as { version: number }
  await apiWrite(page, `/clubs/${club.id}/sessions/${id}/attendance/transitions`, { action: 'CLOSE', version: sheet.version })
}
