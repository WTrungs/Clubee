import type { OpenActivity, OpenActivityType, PublicActivitySummary } from '@/features/club/model/clubTypes'
import { newsExcerpt } from '@/shared/lib/newsRules'
import { db, type DbClub } from './db'
import { toOpenRecruitment } from './mockApplications'
import { matchesKeyword } from './mockHttp'
import { guestEventsOf, toPublicEventSummary } from './mockPublicEvents'
import { recruitmentStatusOf } from './mockRecruitments'
import type { DbEvent } from './seed/eventSeed'

const PAST_STATUSES: DbEvent['status'][] = ['ENDED', 'CLOSED']
const EXCERPT_MAX = 160

export const attendedCountOf = (eventId: string) =>
  new Set(db.attendance.filter((record) => record.activityType === 'EVENT' && record.activityId === eventId && (record.status === 'PRESENT' || record.status === 'LATE')).map((record) => record.userId)).size

const publicOf = (clubId: string) => db.events.filter((event) => event.clubId === clubId && event.publicActivity)

export const ongoingActivitiesOf = (clubId: string) =>
  publicOf(clubId)
    .filter((event) => event.status === 'ONGOING')
    .toSorted((a, b) => a.startAt.localeCompare(b.startAt))

export const pastActivitiesOf = (clubId: string) =>
  publicOf(clubId)
    .filter((event) => PAST_STATUSES.includes(event.status))
    .toSorted((a, b) => b.startAt.localeCompare(a.startAt))

export function toPublicActivity(event: DbEvent): PublicActivitySummary {
  return {
    id: event.id,
    name: event.name,
    startAt: event.startAt,
    endAt: event.endAt,
    format: event.format,
    location: event.location,
    excerpt: newsExcerpt(event.description, EXCERPT_MAX),
  }
}

export interface OpenActivityFilter {
  type: OpenActivityType | null
  field: string | null
  q: string | null
  excludeClubIds: ReadonlySet<string>
}

const deadlineOf = (activity: OpenActivity) => (activity.type === 'EVENT' ? (activity.registrationDeadline ?? activity.startAt) : activity.closesAt)

export function openActivities(filter: OpenActivityFilter): OpenActivity[] {
  const clubs = db.clubs.filter((club) => club.status === 'ACTIVE' && !filter.excludeClubIds.has(club.id) && (!filter.field || club.field === filter.field))
  const events = (club: DbClub): OpenActivity[] =>
    guestEventsOf(club.id).map((event) => {
      const summary = toPublicEventSummary(event)
      return {
        type: 'EVENT',
        id: event.id,
        clubId: club.id,
        clubName: club.name,
        clubField: club.field,
        name: event.name,
        startAt: summary.startAt,
        endAt: summary.endAt,
        format: summary.format,
        location: summary.location,
        seatsLeft: summary.seatsLeft,
        registrationDeadline: summary.registrationDeadline,
      }
    })
  const recruitments = (club: DbClub): OpenActivity[] =>
    db.recruitments
      .filter((recruitment) => recruitment.clubId === club.id && recruitmentStatusOf(recruitment) === 'OPEN')
      .map((recruitment) => ({
        type: 'RECRUITMENT',
        id: recruitment.id,
        clubId: club.id,
        clubName: club.name,
        clubField: club.field,
        name: recruitment.name,
        closesAt: recruitment.closesAt,
        departments: toOpenRecruitment(recruitment).departments.map((department) => department.name),
      }))
  return clubs
    .flatMap((club) => [...(filter.type === 'RECRUITMENT' ? [] : events(club)), ...(filter.type === 'EVENT' ? [] : recruitments(club))])
    .filter((activity) => matchesKeyword(`${activity.name} ${activity.clubName}`, filter.q))
    .toSorted((a, b) => deadlineOf(a).localeCompare(deadlineOf(b)) || a.name.localeCompare(b.name, 'vi'))
}
