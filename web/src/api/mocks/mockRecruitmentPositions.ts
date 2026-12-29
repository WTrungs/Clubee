import { db, type DbRecruitment } from './db'
import { authorityOf, can, personLevelOf } from './mockAccess'
import { grantPosition, endPositions } from './mockPermissions'
import { problem } from './mockHttp'
import { notify, recruitmentTarget } from './mockNotifications'

export function judgeChangeError(recruitment: DbRecruitment, actorId: string, next: string[]): Response | null {
  const added = next.filter((id) => !recruitment.judgeIds.includes(id))
  const removed = recruitment.judgeIds.filter((id) => !next.includes(id))
  if (added.length === 0 && removed.length === 0) return null
  if (!can(actorId, recruitment.clubId, 'REC-06')) return problem(403, 'Bạn không có quyền phân công Giám khảo.', 'FORBIDDEN')
  const role = db.roles.find((candidate) => candidate.clubId === recruitment.clubId && candidate.templateKey === 'JUDGE' && candidate.archivedAt === null)
  if (added.length > 0 && !role) return problem(404, 'Không tìm thấy role Giám khảo.', 'ROLE_NOT_FOUND')
  const authority = authorityOf(actorId, recruitment.clubId, 'REC-06', { type: 'CLUB' })
  if (role && added.length > 0 && (authority === null || authority >= role.level)) return problem(403, 'Cấp Giám khảo phải thấp hơn thẩm quyền của bạn.', 'LEVEL_TOO_HIGH')
  if (role && added.length > 0 && role.permissions.some((code) => !can(actorId, recruitment.clubId, code as `${string}-${string}`))) return problem(403, 'Bạn chỉ trao được quyền mình đang có.', 'FORBIDDEN')
  if (removed.some((id) => {
    const target = personLevelOf(id, recruitment.clubId, { type: 'RECRUITMENT', id: recruitment.id })
    const level = role?.level ?? 5
    return id === actorId ? target === null || level <= target
      : authority === null || Math.min(level, target ?? level) <= authority
  })) return problem(403, 'Không thể thu hồi Giám khảo có cấp ngang hoặc cao hơn bạn.', 'LEVEL_TOO_HIGH')
  return null
}

export function syncJudgePositions(recruitment: DbRecruitment, actorId: string, next: string[]): void {
  const added = next.filter((id) => !recruitment.judgeIds.includes(id))
  const removed = recruitment.judgeIds.filter((id) => !next.includes(id))
  endPositions((position) => position.clubId === recruitment.clubId && position.role === 'JUDGE' && position.scopeId === recruitment.id && removed.includes(position.userId), { actorId, reason: 'Gỡ phân công Giám khảo' })
  recruitment.judgeIds = [...next]
  for (const userId of added) grantPosition({ userId, clubId: recruitment.clubId, role: 'JUDGE', scopeId: recruitment.id, assignedBy: actorId })
  notify(added, { clubId: recruitment.clubId, actorId, category: 'POSITION', title: `Bạn được phân công Giám khảo: ${recruitment.name}`, target: recruitmentTarget(recruitment.clubId, recruitment.id) })
  notify(removed, { clubId: recruitment.clubId, actorId, category: 'POSITION', title: `Đã kết thúc phân công Giám khảo: ${recruitment.name}`, target: recruitmentTarget(recruitment.clubId, recruitment.id) })
}

export function finishJudgePositions(recruitment: DbRecruitment, actorId: string, reason: string): void {
  const ended = endPositions((position) => position.clubId === recruitment.clubId && position.role === 'JUDGE' && position.scopeId === recruitment.id, { actorId, reason })
  notify(ended.map((position) => position.userId), { clubId: recruitment.clubId, actorId, category: 'POSITION', title: `Đã kết thúc phân công Giám khảo: ${recruitment.name}`, target: recruitmentTarget(recruitment.clubId, recruitment.id) })
}
