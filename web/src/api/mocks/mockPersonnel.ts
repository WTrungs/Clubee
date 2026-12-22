import type { PersonnelChangeKind } from '@/features/org/model/orgTypes'
import { db, type DbMembership, type DbMembershipChange, type DbPosition } from './db'
import { newId } from './mockHttp'
import { SYSTEM_ACTOR } from './mockSchedule'
import { nowIso, vnToday } from './mockTime'
import { departmentNameOf, isStandingPosition, membershipChangeInput, roleTitleOf, snapshotChange, type PersonnelChangeInput } from './personnelRules'

export function recordPersonnelChange(input: PersonnelChangeInput): void {
  db.personnelChanges.push(snapshotChange(db, input, newId('pc')))
}

export function recordPositionGranted(position: DbPosition, actorId: string): void {
  if (!isStandingPosition(position)) return
  recordPersonnelChange({ clubId: position.clubId, at: nowIso(), effectiveOn: position.startOn, kind: 'GRANT_ROLE', userId: position.userId, before: null, after: roleTitleOf(db, position), actorId, reason: null })
}

export function recordPositionEnded(position: DbPosition, kind: Extract<PersonnelChangeKind, 'REVOKE_ROLE' | 'ROLE_EXPIRED'>, actorId: string, reason: string): void {
  if (!isStandingPosition(position)) return
  const lastDay = position.endOn ?? vnToday()
  recordPersonnelChange({
    clubId: position.clubId,
    at: nowIso(),
    effectiveOn: lastDay < position.startOn ? position.startOn : lastDay,
    kind,
    userId: position.userId,
    before: roleTitleOf(db, position),
    after: null,
    actorId: kind === 'ROLE_EXPIRED' ? SYSTEM_ACTOR : actorId,
    reason,
  })
}

export function recordMembershipPersonnelChange(membership: DbMembership, change: DbMembershipChange): void {
  const input = membershipChangeInput(membership, change)
  if (input) recordPersonnelChange(input)
}

export function recordDepartmentTransfer(membership: DbMembership, fromDepartmentId: string | null, toDepartmentId: string, actorId: string, on: string): void {
  recordPersonnelChange({
    clubId: membership.clubId,
    at: nowIso(),
    effectiveOn: on,
    kind: 'TRANSFER',
    userId: membership.userId,
    before: departmentNameOf(db, fromDepartmentId),
    after: departmentNameOf(db, toDepartmentId),
    actorId,
    reason: null,
  })
}
