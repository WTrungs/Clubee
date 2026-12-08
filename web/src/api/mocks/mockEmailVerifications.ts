import { db, type DbUser } from './db'
import { nowIso } from './mockTime'

export interface DbEmailVerification {
  token: string
  userId: string
  newEmail: string | null
  createdAt: string
  expiresAt: string
  usedAt: string | null
  revokedAt: string | null
}

const LINK_LIFETIME_MS = 24 * 60 * 60_000
const RESEND_INTERVAL_MS = 15 * 60_000

export const isExpiredVerification = (verification: DbEmailVerification) => Date.parse(verification.expiresAt) <= Date.now()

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
    expiresAt: new Date(Date.parse(now) + LINK_LIFETIME_MS).toISOString(),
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

export function resendVerificationLink(user: DbUser): void {
  const recent = db.emailVerifications.some(
    (verification) =>
      verification.userId === user.id &&
      verification.newEmail === null &&
      isOpenVerification(verification) &&
      Date.now() - Date.parse(verification.createdAt) < RESEND_INTERVAL_MS,
  )
  if (!recent) issueVerificationLink(user)
}

export function hideExpiredEmailChange(user: DbUser): void {
  const expired = db.emailVerifications.some(
    (verification) =>
      verification.userId === user.id && verification.newEmail !== null && isOpenVerification(verification) && isExpiredVerification(verification),
  )
  if (expired) user.pendingEmail = null
}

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
