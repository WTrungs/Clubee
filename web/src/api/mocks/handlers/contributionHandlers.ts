import { http, HttpResponse } from 'msw'
import type { FieldError } from '@/api/apiError'
import type { ContributionRules, UpdateContributionRulesRequest } from '@/features/contribution/model/contributionTypes'
import { isValidPoints } from '@/shared/lib/contributionRules'
import { db } from '../db'
import { contributionRulesView, managesContributions, ruleSetsOf } from '../mockContributions'
import { API, currentUser, networkDelay, newId, problem, writer } from '../mockHttp'
import { canAccessClub, personRef } from '../mockMembers'
import { nowIso } from '../mockTime'

export const notMember = () => problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
export const notBoard = () => problem(403, 'Chỉ ban chủ nhiệm quản lý điểm đóng góp.', 'FORBIDDEN')

const ATTENDANCE_KEYS = ['PRESENT', 'LATE', 'EXCUSED', 'ABSENT'] as const
const ROLE_KEYS = ['EVENT_LEAD', 'SUBCOMMITTEE_LEAD', 'MEMBER', 'COLLABORATOR'] as const

/** Mọi mức là số nguyên −100..100; lỗi theo từng ô, ví dụ `attendance.ABSENT`. */
function rulesErrors(rules: Partial<ContributionRules> | undefined): FieldError[] {
  const message = 'Điểm là số nguyên từ −100 đến 100.'
  return [
    ...ATTENDANCE_KEYS.filter((key) => !isValidPoints(rules?.attendance?.[key])).map((key) => ({ field: `attendance.${key}`, message })),
    ...(['taskDone', 'taskLatePenalty'] as const).filter((key) => !isValidPoints(rules?.[key])).map((key) => ({ field: key, message })),
    ...ROLE_KEYS.filter((key) => !isValidPoints(rules?.eventRoles?.[key])).map((key) => ({ field: `eventRoles.${key}`, message })),
  ]
}

export const contributionHandlers = [
  http.get(`${API}/clubs/:clubId/contribution-rules`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    return HttpResponse.json(contributionRulesView(clubId, user.value.id))
  }),

  http.put(`${API}/clubs/:clubId/contribution-rules`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!managesContributions(user.value.id, clubId)) return notBoard()
    const body = (await request.json()) as Partial<UpdateContributionRulesRequest>
    if (body.version !== ruleSetsOf(clubId).length) return problem(409, 'Quy tắc điểm vừa được người khác lưu. Tải lại để xem bản mới nhất.', 'VERSION_CONFLICT')
    const errors = rulesErrors(body.rules)
    if (errors.length > 0 || !body.rules) return problem(400, 'Quy tắc điểm chưa hợp lệ.', 'VALIDATION', errors)
    const rules = body.rules
    db.contributionRuleSets.push({
      id: newId('kpi-rules'),
      clubId,
      effectiveFrom: nowIso(),
      createdBy: user.value.id,
      createdByName: personRef(user.value.id).fullName,
      rules: {
        attendance: { PRESENT: rules.attendance.PRESENT, LATE: rules.attendance.LATE, EXCUSED: rules.attendance.EXCUSED, ABSENT: rules.attendance.ABSENT },
        taskDone: rules.taskDone,
        taskLatePenalty: rules.taskLatePenalty,
        eventRoles: { EVENT_LEAD: rules.eventRoles.EVENT_LEAD, SUBCOMMITTEE_LEAD: rules.eventRoles.SUBCOMMITTEE_LEAD, MEMBER: rules.eventRoles.MEMBER, COLLABORATOR: rules.eventRoles.COLLABORATOR },
      },
    })
    return HttpResponse.json(contributionRulesView(clubId, user.value.id))
  }),
]
