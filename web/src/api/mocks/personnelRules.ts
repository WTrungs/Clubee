import type { MemberStatus } from '@/features/account/model/accountTypes'
import type { PersonnelChangeKind } from '@/features/org/model/orgTypes'
import { userNameOf } from './auditLabels'
import type { DbMembership, DbPosition, DbTerm, MockDb } from './db'
import { SYSTEM_ACTOR } from './mockSchedule'
import { positionTitles } from './seed/orgSeed'

export interface DbPersonnelChange {
  id: string
  clubId: string
  at: string
  effectiveOn: string
  kind: PersonnelChangeKind
  userId: string
  personName: string
  before: string | null
  after: string | null
  actorId: string
  actorName: string
  reason: string | null
}

export type PersonnelSource = Pick<MockDb, 'users' | 'departments' | 'roles'>

export type PersonnelChangeInput = Omit<DbPersonnelChange, 'id' | 'personName' | 'actorName'>

export const PERSONNEL_CHANGE_KINDS: PersonnelChangeKind[] = ['GRANT_ROLE', 'REVOKE_ROLE', 'ROLE_EXPIRED', 'JOIN', 'CONFIRM', 'ON_LEAVE', 'RETURN', 'RESIGN', 'REMOVED', 'TRANSFER']

const STATUS_NAMES: Record<MemberStatus, string> = {
  PENDING: 'Chờ duyệt',
  PROBATION: 'Thử việc',
  ACTIVE: 'Chính thức',
  ON_LEAVE: 'Tạm nghỉ',
  LEFT: 'Đã rời',
}

export const departmentNameOf = (source: PersonnelSource, departmentId: string | null) =>
  departmentId ? (source.departments.find((department) => department.id === departmentId)?.name ?? 'Ban không còn tồn tại') : null

export function roleTitleOf(source: PersonnelSource, position: Pick<DbPosition, 'role' | 'roleId' | 'scopeId' | 'clubId'>): string {
  const name = source.roles.find((role) => role.id === position.roleId)?.name ?? positionTitles[position.role]
  return position.scopeId === position.clubId ? name : `${name} ${departmentNameOf(source, position.scopeId) ?? ''}`.trim()
}

export function snapshotChange(source: PersonnelSource, input: PersonnelChangeInput, id: string): DbPersonnelChange {
  return { id, ...input, personName: userNameOf(source, input.userId), actorName: userNameOf(source, input.actorId) }
}

export function membershipChangeKind(from: MemberStatus | null, to: MemberStatus, bySelf: boolean): PersonnelChangeKind | null {
  if (to === 'PENDING') return null
  if (from === null || from === 'PENDING') return to === 'LEFT' ? null : 'JOIN'
  if (from === 'PROBATION' && to === 'ACTIVE') return 'CONFIRM'
  if (to === 'ON_LEAVE') return 'ON_LEAVE'
  if (from === 'ON_LEAVE' && to === 'ACTIVE') return 'RETURN'
  if (to === 'LEFT') return bySelf ? 'RESIGN' : 'REMOVED'
  return null
}

export function membershipChangeInput(
  membership: Pick<DbMembership, 'userId' | 'clubId'>,
  change: { at: string; actorId: string; fromStatus: MemberStatus | null; toStatus: MemberStatus; reason: string | null },
): PersonnelChangeInput | null {
  const kind = membershipChangeKind(change.fromStatus, change.toStatus, change.actorId === membership.userId)
  if (!kind) return null
  return {
    clubId: membership.clubId,
    at: change.at,
    effectiveOn: change.at.slice(0, 10),
    kind,
    userId: membership.userId,
    before: change.fromStatus && change.fromStatus !== 'PENDING' ? STATUS_NAMES[change.fromStatus] : null,
    after: STATUS_NAMES[change.toStatus],
    actorId: change.actorId,
    reason: change.reason,
  }
}

const presidentOn = (positions: DbPosition[], clubId: string, day: string) =>
  positions.find((position) => position.clubId === clubId && position.role === 'PRESIDENT' && position.startOn <= day && (position.endOn === null || day <= position.endOn))?.userId

export const isStandingPosition = (position: Pick<DbPosition, 'role'>) => position.role !== 'EVENT_LEAD' && position.role !== 'SUBCOMMITTEE_LEAD'

export function seedPersonnelChanges(source: PersonnelSource & Pick<MockDb, 'positions' | 'memberships' | 'terms'>): DbPersonnelChange[] {
  const closedEnds = new Map(source.terms.filter((term) => term.status === 'CLOSED').map((term) => [`${term.clubId}|${term.endOn}`, term.name]))
  const inputs: PersonnelChangeInput[] = []
  for (const position of source.positions.filter(isStandingPosition)) {
    const title = roleTitleOf(source, position)
    const base = { clubId: position.clubId, userId: position.userId }
    inputs.push({ ...base, at: `${position.startOn}T08:00:00+07:00`, effectiveOn: position.startOn, kind: 'GRANT_ROLE', before: null, after: title, actorId: position.assignedBy ?? SYSTEM_ACTOR, reason: null })
    if (position.revokedAt) {
      const day = position.revokedAt.slice(0, 10)
      inputs.push({ ...base, at: position.revokedAt, effectiveOn: day, kind: 'REVOKE_ROLE', before: title, after: null, actorId: presidentOn(source.positions, position.clubId, day) ?? SYSTEM_ACTOR, reason: position.revokeReason })
    } else if (position.endOn && closedEnds.has(`${position.clubId}|${position.endOn}`)) {
      inputs.push({ ...base, at: `${position.endOn}T23:59:00+07:00`, effectiveOn: position.endOn, kind: 'ROLE_EXPIRED', before: title, after: null, actorId: SYSTEM_ACTOR, reason: `Kết thúc ${closedEnds.get(`${position.clubId}|${position.endOn}`) ?? 'nhiệm kỳ'}` })
    }
  }
  for (const membership of source.memberships) {
    for (const change of membership.history) {
      const input = membershipChangeInput(membership, change)
      if (input) inputs.push(input)
    }
    const stints = membership.departmentHistory.toSorted((a, b) => a.fromOn.localeCompare(b.fromOn))
    stints.forEach((stint, index) => {
      const previous = stints[index - 1]
      if (!previous || previous.departmentId === stint.departmentId) return
      inputs.push({
        clubId: membership.clubId,
        at: `${stint.fromOn}T08:00:00+07:00`,
        effectiveOn: stint.fromOn,
        kind: 'TRANSFER',
        userId: membership.userId,
        before: departmentNameOf(source, previous.departmentId),
        after: departmentNameOf(source, stint.departmentId),
        actorId: stint.changedBy ?? SYSTEM_ACTOR,
        reason: null,
      })
    })
  }
  return inputs.toSorted((a, b) => a.at.localeCompare(b.at)).map((input, index) => snapshotChange(source, input, `pc-seed-${index + 1}`))
}

export interface PersonnelFilter {
  kind?: PersonnelChangeKind
  userId?: string
  from?: string
  to?: string
}

export function changesInTerm(changes: readonly DbPersonnelChange[], term: Pick<DbTerm, 'clubId' | 'startOn' | 'endOn' | 'status'>): DbPersonnelChange[] {
  return changes.filter(
    (change) => change.clubId === term.clubId && change.effectiveOn >= term.startOn && (term.status !== 'CLOSED' || change.effectiveOn <= term.endOn),
  )
}

export function filterPersonnelChanges(changes: readonly DbPersonnelChange[], filter: PersonnelFilter): DbPersonnelChange[] {
  return changes
    .filter(
      (change) =>
        (!filter.kind || change.kind === filter.kind) &&
        (!filter.userId || change.userId === filter.userId) &&
        (!filter.from || change.effectiveOn >= filter.from) &&
        (!filter.to || change.effectiveOn <= filter.to),
    )
    .toSorted((a, b) => b.at.localeCompare(a.at) || b.id.localeCompare(a.id))
}
