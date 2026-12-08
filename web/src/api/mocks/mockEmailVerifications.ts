import { db, type DbUser } from './db'
import { nowIso } from './mockTime'

export interface DbEmailVerification {
  token: string
  userId: string
  newEmail: string | null
  createdAt: string
  usedAt: string | null
  revokedAt: string | null
}

export const isOpenVerification = (verification: DbEmailVerification) => verification.usedAt === null && verification.revokedAt === null

export function issueVerificationLink(user: DbUser, newEmail: string | null = null): DbEmailVerification {
  const now = nowIso()
  for (const other of db.emailVerifications) {
    if (other.userId === user.id && (other.newEmail === null) === (newEmail === null) && isOpenVerification(other)) other.revokedAt = now
  }
  const verification: DbEmailVerification = {
    token: crypto.randomUUID().replaceAll('-', ''),
    userId: user.id,
    newEmail,
    createdAt: now,
    usedAt: null,
    revokedAt: null,
  }
  db.emailVerifications.push(verification)
  return verification
}

export function cancelEmailChange(user: DbUser): void {
  const now = nowIso()
  for (const verification of db.emailVerifications) {
    if (verification.userId === user.id && verification.newEmail !== null && isOpenVerification(verification)) verification.revokedAt = now
  }
  user.pendingEmail = null
}

const MAIL_COOLDOWN_MS = 60_000

export const isEmailChangeCoolingDown = (user: DbUser) =>
  db.emailVerifications.some(
    (verification) =>
      verification.userId === user.id &&
      verification.newEmail !== null &&
      isOpenVerification(verification) &&
      Date.now() - Date.parse(verification.createdAt) < MAIL_COOLDOWN_MS,
  )

export const findVerificationLink = (token: string) => db.emailVerifications.find((verification) => verification.token === token)

export const verifyEmailPath = (token: string) => `/verify-email?token=${encodeURIComponent(token)}`

export function latestVerificationLinkFor(email: string): string | null {
  const normalized = email.trim().toLowerCase()
  const verification = db.emailVerifications.findLast(
    (candidate) =>
      isOpenVerification(candidate) &&
      (candidate.newEmail ?? db.users.find((user) => user.id === candidate.userId)?.email.toLowerCase()) === normalized,
  )
  return verification ? verifyEmailPath(verification.token) : null
}
