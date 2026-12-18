import { http, HttpResponse } from 'msw'
import type { FieldError } from '@/api/apiError'
import type { ContributionAdjustmentRequest, ContributionRules, UpdateContributionRulesRequest } from '@/features/contribution/model/contributionTypes'
import { isValidPoints } from '@/shared/lib/contributionRules'
import { REASON_MAX, REASON_MIN } from '@/shared/lib/reasonRules'
import { matchesKeyword } from '@/shared/lib/searchText'
import { db } from '../db'
import { addContribution, canViewLeaderboard, leaderboardOf, recordsInRange, contributionRowsOf, contributionRulesView, contributionSummaryOf, managesContributions, ruleSetsOf, toContributionRecord } from '../mockContributions'
import { forbidden } from '../mockAccess'
import { audit } from '../mockAudit'
import { contributionTarget, notify } from '../mockNotifications'
import { resolveReportRange } from '../mockReportPeriods'
import { auditExport, formatOf, reportFileResponse, slug } from '../mockReportExports'
import { SOURCE_LABELS } from '@/features/contribution/viewModel/contributionDisplay'
import { formatDate, formatDateTime } from '@/shared/format/formatDate'
import { API, currentUser, networkDelay, newId, paginate, problem, writer } from '../mockHttp'
import { canAccessClub, personRef } from '../mockMembers'
import { nowIso } from '../mockTime'

export const notMember = () => problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
export const notBoard = (clubId: string) => forbidden(clubId, 'KPI-03', 'quản lý điểm đóng góp')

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
    if (!managesContributions(user.value.id, clubId)) return notBoard(clubId)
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

  http.post(`${API}/clubs/:clubId/contribution-adjustments`, async ({ request, params }) => {
    await networkDelay()
    const user = writer(request)
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!managesContributions(user.value.id, clubId)) return notBoard(clubId)
    const body = (await request.json()) as Partial<ContributionAdjustmentRequest>
    const reason = (body.reason ?? '').trim()
    const target = typeof body.userId === 'string' ? body.userId : ''
    const errors = [
      ...(!canAccessClub(target, clubId) ? [{ field: 'userId', message: 'Chọn một thành viên của CLB.' }] : []),
      ...(!isValidPoints(body.points) || body.points === 0 ? [{ field: 'points', message: 'Số điểm là số nguyên khác 0, từ −100 đến 100.' }] : []),
      ...(reason.length < REASON_MIN || reason.length > REASON_MAX ? [{ field: 'reason', message: `Lý do từ ${REASON_MIN} đến ${REASON_MAX} ký tự.` }] : []),
    ]
    if (errors.length > 0) return problem(400, 'Điều chỉnh điểm chưa hợp lệ.', 'VALIDATION', errors)
    const points = body.points as number
    const record = addContribution({ clubId, userId: target, source: 'MANUAL', ref: null, refLabel: 'Điều chỉnh thủ công', detail: points > 0 ? 'Cộng điểm' : 'Trừ điểm', points, at: nowIso(), ruleSetId: null, adjustedBy: user.value.id, reason })
    if (!record) return problem(400, 'Điều chỉnh điểm chưa hợp lệ.', 'VALIDATION')
    audit({ actorId: user.value.id, clubId, action: 'ADJUST_CONTRIBUTION', objectType: 'CONTRIBUTION', objectId: record.id, objectLabel: record.userName, before: null, after: { userId: target, points }, reason })
    notify([target], { clubId, category: 'MEMBERSHIP', title: `Bạn được ${points > 0 ? 'cộng' : 'trừ'} ${Math.abs(points)} điểm đóng góp`, body: `Lý do: ${reason}`, target: contributionTarget(clubId), actorId: user.value.id })
    return HttpResponse.json(toContributionRecord(record), { status: 201 })
  }),

  http.get(`${API}/me/contributions`, async ({ request }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const url = new URL(request.url)
    const clubId = url.searchParams.get('clubId') ?? ''
    const club = db.clubs.find((candidate) => candidate.id === clubId)
    if (!club || !canAccessClub(user.value.id, clubId)) return notMember()
    const resolved = resolveReportRange(url, club)
    if (!resolved.ok) return problem(400, 'Kỳ chưa hợp lệ.', 'VALIDATION', resolved.errors)
    return HttpResponse.json(contributionSummaryOf(user.value.id, clubId, resolved.range))
  }),

  http.get(`${API}/clubs/:clubId/contributions`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const club = db.clubs.find((candidate) => candidate.id === clubId)
    if (!club || !canAccessClub(user.value.id, clubId)) return notMember()
    if (!managesContributions(user.value.id, clubId)) return notBoard(clubId)
    const url = new URL(request.url)
    const resolved = resolveReportRange(url, club)
    if (!resolved.ok) return problem(400, 'Kỳ chưa hợp lệ.', 'VALIDATION', resolved.errors)
    const rows = contributionRowsOf(clubId, resolved.range).filter((row) => matchesKeyword(row.person.fullName, url.searchParams.get('q')))
    return HttpResponse.json({ ...paginate(rows, url, 20), range: resolved.range })
  }),

  http.get(`${API}/clubs/:clubId/contributions/:userId`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const club = db.clubs.find((candidate) => candidate.id === clubId)
    if (!club || !canAccessClub(user.value.id, clubId)) return notMember()
    if (!managesContributions(user.value.id, clubId)) return notBoard(clubId)
    const userId = String(params.userId)
    if (!db.memberships.some((membership) => membership.userId === userId && membership.clubId === clubId && membership.joinedOn !== null)) {
      return problem(404, 'Không tìm thấy thành viên.', 'MEMBER_NOT_FOUND')
    }
    const resolved = resolveReportRange(new URL(request.url), club)
    if (!resolved.ok) return problem(400, 'Kỳ chưa hợp lệ.', 'VALIDATION', resolved.errors)
    return HttpResponse.json(contributionSummaryOf(userId, clubId, resolved.range))
  }),

  http.get(`${API}/clubs/:clubId/contribution-leaderboard`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const club = db.clubs.find((candidate) => candidate.id === clubId)
    if (!club || !canAccessClub(user.value.id, clubId)) return notMember()
    if (!canViewLeaderboard(user.value.id, clubId)) return problem(403, 'CLB chưa bật bảng xếp hạng điểm đóng góp.', 'LEADERBOARD_DISABLED')
    const resolved = resolveReportRange(new URL(request.url), club)
    if (!resolved.ok) return problem(400, 'Kỳ chưa hợp lệ.', 'VALIDATION', resolved.errors)
    return HttpResponse.json(leaderboardOf(clubId, resolved.range, user.value.id))
  }),

  // FR-KPI-05, FR-RPT-07: có điểm của mọi thành viên nên ghi nhật ký xuất (BR-DATA-03).
  http.get(`${API}/clubs/:clubId/contribution-report/export`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    const club = db.clubs.find((candidate) => candidate.id === clubId)
    if (!club || !canAccessClub(user.value.id, clubId)) return notMember()
    if (!managesContributions(user.value.id, clubId)) return notBoard(clubId)
    const url = new URL(request.url)
    const format = formatOf(url)
    if (format instanceof Response) return format
    const resolved = resolveReportRange(url, club)
    if (!resolved.ok) return problem(400, 'Kỳ chưa hợp lệ.', 'VALIDATION', resolved.errors)
    const range = resolved.range
    const board = leaderboardOf(clubId, range, user.value.id)
    const sources = ['ATTENDANCE', 'ATTENDANCE_EDIT', 'TASK', 'EVENT_ROLE', 'MANUAL'] as const
    const rows = contributionRowsOf(clubId, range)
    const records = recordsInRange(clubId, range.from, range.to).toSorted((a, b) => a.at.localeCompare(b.at))
    auditExport(user.value.id, clubId, 'Báo cáo điểm đóng góp', format, rows.length)
    return reportFileResponse(
      {
        title: `Báo cáo điểm đóng góp - ${club.name}`,
        subtitle: `Kỳ ${range.label} (${formatDate(range.from)} – ${formatDate(range.to)})`,
        fileBase: `diem-dong-gop-${slug(club.name)}`,
        sheets: [
          {
            name: 'Tổng hợp',
            columns: [{ label: 'Hạng' }, { label: 'Họ tên' }, { label: 'Ban' }, { label: 'Tổng' }, ...sources.map((source) => ({ label: SOURCE_LABELS[source] }))],
            rows: rows.map((row, index) => [
              board.rows[index]?.rank ?? index + 1,
              row.person.fullName,
              row.departmentName ?? '',
              row.total,
              ...sources.map((source) => row.bySource.find((item) => item.source === source)?.points ?? 0),
            ]),
          },
          {
            name: 'Chi tiết',
            columns: [{ label: 'Thời điểm' }, { label: 'Họ tên' }, { label: 'Nguồn' }, { label: 'Nội dung' }, { label: 'Điểm' }, { label: 'Lý do' }],
            rows: records.map((record) => [formatDateTime(record.at), record.userName, SOURCE_LABELS[record.source], `${record.refLabel}: ${record.detail}`, record.points, record.reason ?? '']),
          },
        ],
      },
      format,
    )
  }),
]
