import { http, HttpResponse } from 'msw'
import { db } from '../db'
import { API, currentUser, writer, networkDelay, problem } from '../mockHttp'
import { completePresidencyRequest, createPresidencyRequest, officialIn } from '../mockPresidencyTransfers'

const adminOnly = () => problem(403, 'Chỉ quản trị viên hệ thống được thực hiện thao tác này.', 'ADMIN_ONLY')
const notFound = () => problem(404, 'Không tìm thấy yêu cầu.', 'NOT_FOUND')
function writable(clubId: string): Response | null {
  const club = db.clubs.find((item) => item.id === clubId)
  if (!club) return problem(404, 'Không tìm thấy CLB.', 'CLUB_NOT_FOUND')
  return club.status === 'DISSOLVED' ? problem(422, 'CLB đã giải thể nên chỉ xem được, không thay đổi được dữ liệu.', 'CLUB_DISSOLVED') : null
}

async function readBody(request: Request): Promise<Record<string, unknown> | null> {
  const body: unknown = await request.json().catch(() => null)
  return body !== null && typeof body === 'object' && !Array.isArray(body) ? body as Record<string, unknown> : null
}

export const presidencyTransferHandlers = [
  http.post(`${API}/clubs/:clubId/presidency-transfer-requests`, async ({ request, params }) => {
    await networkDelay()
    const actor = writer(request)
    if (!actor.ok) return actor.response
    if (actor.value.accountType === 'ADMIN') return adminOnly()
    const clubId = String(params.clubId)
    const denied = writable(clubId)
    if (denied) return denied
    const body = await readBody(request)
    const result = createPresidencyRequest(clubId, actor.value.id, body?.reason)
    return result instanceof Response ? result : HttpResponse.json(result, { status: 201 })
  }),
  http.get(`${API}/admin/presidency-transfer-requests`, async () => {
    await networkDelay()
    const actor = currentUser()
    if (!actor.ok) return actor.response
    if (actor.value.accountType !== 'ADMIN' || actor.value.status !== 'ACTIVE') return adminOnly()
    return HttpResponse.json(db.presidencyTransferRequests.filter((item) => item.status === 'PENDING').toSorted((a, b) => a.createdAt.localeCompare(b.createdAt)))
  }),
  http.get(`${API}/admin/presidency-transfer-requests/:requestId/candidates`, async ({ params }) => {
    await networkDelay()
    const actor = currentUser()
    if (!actor.ok) return actor.response
    if (actor.value.accountType !== 'ADMIN' || actor.value.status !== 'ACTIVE') return adminOnly()
    const item = db.presidencyTransferRequests.find((row) => row.id === String(params.requestId) && row.status === 'PENDING')
    if (!item) return notFound()
    return HttpResponse.json(db.users.filter((user) => officialIn(item.clubId, user.id)).map((user) => ({ accountId: user.id, fullName: user.fullName })).toSorted((a, b) => a.fullName.localeCompare(b.fullName)))
  }),
  http.post(`${API}/admin/presidency-transfer-requests/:requestId/completion`, async ({ request, params }) => {
    await networkDelay()
    const actor = writer(request)
    if (!actor.ok) return actor.response
    if (actor.value.accountType !== 'ADMIN' || actor.value.status !== 'ACTIVE') return adminOnly()
    const body = await readBody(request)
    if (typeof body?.accountId !== 'string' || !body.accountId) return problem(400, 'Dữ liệu không hợp lệ, vui lòng kiểm tra lại các trường được đánh dấu.', 'VALIDATION', [{ field: 'accountId', message: 'Chọn người kế nhiệm.' }])
    const item = db.presidencyTransferRequests.find((row) => row.id === String(params.requestId))
    if (!item) return notFound()
    const denied = writable(item.clubId)
    if (denied) return denied
    const result = completePresidencyRequest(item, body.accountId, actor.value.id)
    return result instanceof Response ? result : HttpResponse.json(result)
  }),
]
