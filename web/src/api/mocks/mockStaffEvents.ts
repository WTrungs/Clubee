import type { StaffEventSummary } from '@/features/account/model/accountTypes'
import { can } from './mockAccess'
import { db } from './db'
import { canAccessClub } from './mockMembers'
import { eventTarget, notify } from './mockNotifications'
import { endPositions, EVENT_STAFF_ACTIVE, grantPosition, hasPosition, positionHolderOf } from './mockPermissions'
import { nowIso } from './mockTime'
import type { DbEvent, DbSubcommittee } from './seed/eventSeed'

/** BR-ORG-04: mỗi người chỉ làm trưởng một tiểu ban trong cùng sự kiện. */
export function leadsOtherSubcommittee(eventId: string, userId: string, exceptSubcommitteeId?: string): boolean {
  return db.subcommittees.some((subcommittee) => subcommittee.eventId === eventId && subcommittee.id !== exceptSubcommitteeId && positionHolderOf('SUBCOMMITTEE_LEAD', subcommittee.id) === userId)
}

/** Chỉ định trưởng tiểu ban; người chưa là nhân sự của tiểu ban thì được thêm vào (FR-EVT-04). Nơi gọi kiểm BR-ORG-01, BR-ORG-04. */
export function assignSubcommitteeLead(event: DbEvent, subcommittee: DbSubcommittee, userId: string, actorId: string): void {
  const alreadyStaff = db.eventStaff.some((staff) => staff.subcommitteeId === subcommittee.id && staff.userId === userId && staff.leftAt === null)
  if (!alreadyStaff) db.eventStaff.push({ userId, eventId: event.id, subcommitteeId: subcommittee.id, kind: 'MEMBER', joinedAt: nowIso(), leftAt: null })
  grantPosition({ userId, clubId: event.clubId, role: 'SUBCOMMITTEE_LEAD', scopeId: subcommittee.id, assignedBy: actorId })
  notify([userId], { clubId: event.clubId, category: 'EVENT', title: `Bạn được chọn làm Trưởng tiểu ban ${subcommittee.name} của ${event.name}`, target: eventTarget(event.clubId, event.id), actorId })
}

/** Thay Trưởng BTC từ hôm nay: chức cũ kết thúc hôm qua, giữ bản ghi kèm lý do; báo cả người cũ và người mới (FR-NOT-02). */
export function replaceEventLead(event: DbEvent, newLeadId: string, actorId: string, reason: string): void {
  const previousId = positionHolderOf('EVENT_LEAD', event.id)
  if (previousId === newLeadId) return
  endPositions((position) => position.role === 'EVENT_LEAD' && position.scopeId === event.id, { reason, actorId })
  grantPosition({ userId: newLeadId, clubId: event.clubId, role: 'EVENT_LEAD', scopeId: event.id, assignedBy: actorId })
  const target = eventTarget(event.clubId, event.id)
  notify([previousId], { clubId: event.clubId, category: 'EVENT', title: `Bạn thôi làm Trưởng BTC ${event.name}`, body: `Lý do: ${reason}`, target, actorId })
  notify([newLeadId], { clubId: event.clubId, category: 'EVENT', title: `Bạn được chọn làm Trưởng BTC ${event.name}`, target, actorId })
}

/** Trưởng BTC còn hiệu lực; chức vụ sự kiện hết khi sự kiện Đã đóng hoặc Đã hủy (BR-ORG-03). */
export function isEventLead(userId: string, event: DbEvent): boolean {
  return EVENT_STAFF_ACTIVE.includes(event.status) && hasPosition(userId, 'EVENT_LEAD', event.id)
}

/** Nhân sự BTC còn trong tiểu ban; `outsideOnly` chỉ tính CTV và nhân sự CLB đồng tổ chức. */
export function isEventStaff(userId: string, event: DbEvent, { outsideOnly = false } = {}): boolean {
  return (
    EVENT_STAFF_ACTIVE.includes(event.status) &&
    db.eventStaff.some((staff) => staff.eventId === event.id && staff.userId === userId && staff.leftAt === null && (!outsideOnly || staff.kind !== 'MEMBER'))
  )
}

/** CLB đồng tổ chức (đang Chấp nhận) mà người này thuộc ban chủ nhiệm, khi sự kiện còn hoạt động (FR-EVT-09); undefined nếu không có. */
export function coHostBoardClubOf(userId: string, event: DbEvent): string | undefined {
  if (!EVENT_STAFF_ACTIVE.includes(event.status)) return undefined
  return db.eventCoHosts.find((coHost) => coHost.eventId === event.id && coHost.status === 'ACCEPTED' && can(userId, coHost.clubId, 'EVT-13'))?.clubId
}

/** FR-EVT-09: ban chủ nhiệm CLB đồng tổ chức chỉ xem tiến độ, nhân sự, quỹ của sự kiện chung; không thao tác gì. */
export const isCoHostBoard = (userId: string, event: DbEvent) => coHostBoardClubOf(userId, event) !== undefined

/** Ai xem được sự kiện: người ngoài CLB chỉ qua tư cách CTV, nhân sự hoặc ban chủ nhiệm CLB đồng tổ chức; thành viên đã rời thì mất quyền (BR-MEM-04). */
export function canViewEvent(userId: string, event: DbEvent): boolean {
  if (!canAccessClub(userId, event.clubId)) return isEventStaff(userId, event, { outsideOnly: true }) || isCoHostBoard(userId, event)
  // Ban chủ nhiệm vẫn xem được đề xuất mình đã từ chối (FR-EVT-03: về Dự thảo kèm lý do).
  if (event.status === 'DRAFT') return event.proposerId === userId || (event.rejectionReason !== null && can(userId, event.clubId, 'EVT-05'))
  if (event.status === 'PENDING_APPROVAL') return event.proposerId === userId || can(userId, event.clubId, 'EVT-05')
  return true
}

/** Ban chủ nhiệm, Trưởng BTC, nhân sự BTC: những người xem được danh sách tham dự, điểm danh (SRS 3.5). */
export function isOrganizer(userId: string, event: DbEvent): boolean {
  return can(userId, event.clubId, 'EVT-02') || isEventLead(userId, event) || isEventStaff(userId, event)
}

/** Cơ cấu BTC và tiến độ: người tổ chức, cộng ban chủ nhiệm CLB đồng tổ chức (FR-EVT-09). */
export function canViewStaff(userId: string, event: DbEvent): boolean {
  return isOrganizer(userId, event) || isCoHostBoard(userId, event)
}

/** Khách của sự kiện: không là thành viên nhưng đang làm BTC một sự kiện còn hoạt động của CLB (FR-EVT-07, SRS 3.5). */
export function isEventGuest(userId: string, clubId: string): boolean {
  return staffEventsOf(userId).some((event) => event.clubId === clubId)
}

/** Sự kiện người dùng đang làm BTC ở CLB mà họ không là thành viên, ví dụ CTV (FR-ACC-06). */
export function staffEventsOf(userId: string): StaffEventSummary[] {
  return db.events
    .filter((event) => EVENT_STAFF_ACTIVE.includes(event.status) && !canAccessClub(userId, event.clubId))
    .flatMap((event) => {
      const staff = db.eventStaff.find(
        (candidate) => candidate.eventId === event.id && candidate.userId === userId && candidate.leftAt === null && candidate.kind !== 'MEMBER',
      )
      const lead = hasPosition(userId, 'EVENT_LEAD', event.id)
      const coHostBoard = isCoHostBoard(userId, event)
      if (!staff && !lead && !coHostBoard) return []
      const club = db.clubs.find((candidate) => candidate.id === event.clubId)
      return [
        {
          eventId: event.id,
          eventName: event.name,
          clubId: event.clubId,
          clubName: club?.name ?? '',
          roleTitle: lead
            ? 'Trưởng BTC'
            : staff?.kind === 'COLLABORATOR'
              ? 'Cộng tác viên'
              : staff
                ? 'Nhân sự CLB đồng tổ chức'
                : 'Ban chủ nhiệm CLB đồng tổ chức',
        },
      ]
    })
}
