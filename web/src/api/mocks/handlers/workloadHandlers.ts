import { http, HttpResponse } from 'msw'
import type { WorkloadScope, WorkloadScopeType } from '@/features/task/model/taskTypes'
import { db } from '../db'
import { exportFile } from '../mockExport'
import { API, currentUser, downloadResponse, networkDelay, problem } from '../mockHttp'
import { canAccessClub } from '../mockMembers'
import { auditExport } from '../mockReportExports'
import { RANGE_ERROR, timelineOf, timelineRange, timelineScopesOf } from '../mockTimeline'
import { timelineExportDocument, timelineFiltersOf } from '../mockTimelineExport'
import { workloadOf, workloadScopeExists as scopeExists, workloadScopesOf } from '../mockWorkload'

// FR-TASK-08: khối lượng việc theo người, trong phạm vi người gọi quản lý.

const SCOPE_TYPES: WorkloadScopeType[] = ['CLUB', 'DEPARTMENT', 'EVENT']
const noScope = () => problem(403, 'Chỉ ban chủ nhiệm, Trưởng ban, Phó ban và Trưởng BTC xem được khối lượng việc theo người.', 'FORBIDDEN')

function pickScope(url: URL, clubId: string, scopes: WorkloadScope[], fallback: WorkloadScope | null, forbidden: string): WorkloadScope | Response {
  const type = url.searchParams.get('scopeType') as WorkloadScopeType | null
  if (!type && fallback) return fallback
  const id = type === 'CLUB' ? null : url.searchParams.get('scopeId')
  if (!type || !SCOPE_TYPES.includes(type) || (type !== 'CLUB' && !id)) {
    return problem(400, 'Chọn phạm vi cần xem.', 'VALIDATION', [{ field: 'scopeType', message: 'Phạm vi là CLUB, hoặc DEPARTMENT, EVENT kèm scopeId.' }])
  }
  if (!scopeExists(clubId, type, id)) return problem(404, 'Không tìm thấy ban hoặc sự kiện này.', 'SCOPE_NOT_FOUND')
  return scopes.find((candidate) => candidate.type === type && candidate.id === id) ?? problem(403, forbidden, 'FORBIDDEN')
}

export const workloadHandlers = [
  http.get(`${API}/clubs/:clubId/workload-scopes`, async ({ params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
    return HttpResponse.json(workloadScopesOf(user.value.id, clubId))
  }),

  http.get(`${API}/clubs/:clubId/workload`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
    const scopes = workloadScopesOf(user.value.id, clubId)
    if (scopes.length === 0) return noScope()
    const scope = pickScope(new URL(request.url), clubId, scopes, null, 'Bạn không quản lý phạm vi này nên không xem được khối lượng việc của nó.')
    return scope instanceof Response ? scope : HttpResponse.json(workloadOf(clubId, scope))
  }),

  http.get(`${API}/clubs/:clubId/task-timeline`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
    const scopes = timelineScopesOf(user.value.id, clubId)
    if (scopes.length === 0) return problem(403, 'Chỉ ban chủ nhiệm, Trưởng ban, Phó ban và Trưởng BTC xem được timeline tiến độ.', 'FORBIDDEN')
    const url = new URL(request.url)
    const scope = pickScope(url, clubId, scopes, scopes[0] ?? null, 'Bạn không quản lý phạm vi này nên không xem được timeline của nó.')
    if (scope instanceof Response) return scope
    const range = timelineRange(url.searchParams.get('from'), url.searchParams.get('to'))
    if (!range) return problem(400, RANGE_ERROR, 'VALIDATION', [{ field: 'from', message: RANGE_ERROR }])
    return HttpResponse.json(timelineOf(clubId, scopes, scope, range, user.value.id))
  }),

  http.get(`${API}/clubs/:clubId/task-timeline/export`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
    const scopes = timelineScopesOf(user.value.id, clubId)
    if (scopes.length === 0) return problem(403, 'Chỉ ban chủ nhiệm, Trưởng ban, Phó ban và Trưởng BTC xem được timeline tiến độ.', 'FORBIDDEN')
    const url = new URL(request.url)
    if (url.searchParams.get('format') !== 'xlsx') return problem(400, 'Timeline chỉ xuất được Excel.', 'VALIDATION', [{ field: 'format', message: 'Chọn xlsx.' }])
    const scope = pickScope(url, clubId, scopes, scopes[0] ?? null, 'Bạn không quản lý phạm vi này nên không xem được timeline của nó.')
    if (scope instanceof Response) return scope
    const range = timelineRange(url.searchParams.get('from'), url.searchParams.get('to'))
    if (!range) return problem(400, RANGE_ERROR, 'VALIDATION', [{ field: 'from', message: RANGE_ERROR }])
    const filters = timelineFiltersOf(url)
    if (!filters) return problem(400, 'Bộ lọc trạng thái không hợp lệ.', 'VALIDATION', [{ field: 'status', message: 'Chọn OPEN, ALL hoặc một trạng thái việc.' }])
    const clubName = db.clubs.find((club) => club.id === clubId)?.name ?? ''
    const built = timelineExportDocument(timelineOf(clubId, scopes, scope, range, user.value.id), filters, clubName)
    const file = await exportFile(built.document, 'xlsx')
    auditExport(user.value.id, clubId, `Timeline công việc ${scope.name}`, 'xlsx', built.rows)
    return downloadResponse(file.blob, file.fileName, file.contentType)
  }),
]
