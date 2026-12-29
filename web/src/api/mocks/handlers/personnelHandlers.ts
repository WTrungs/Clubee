import { http, HttpResponse } from 'msw'
import type { PersonRef } from '@/api/commonTypes'
import type { PersonnelChange, PersonnelChangeKind, PersonnelChangeList } from '@/features/org/model/orgTypes'
import { db } from '../db'
import { can, forbidden } from '../mockAccess'
import { API, currentUser, networkDelay, paginate, problem } from '../mockHttp'
import { canAccessClub } from '../mockMembers'
import { currentTermOf } from '../mockPermissions'
import { SYSTEM_ACTOR } from '../mockSchedule'
import { isRealDate } from '../mockTime'
import { changesInTerm, filterPersonnelChanges, PERSONNEL_CHANGE_KINDS, type DbPersonnelChange } from '../personnelRules'

const toChange = (change: DbPersonnelChange): PersonnelChange => ({
  id: change.id,
  at: change.at,
  effectiveOn: change.effectiveOn,
  kind: change.kind,
  person: { id: change.userId, fullName: change.personName },
  before: change.before,
  after: change.after,
  actor: change.actorId === SYSTEM_ACTOR ? null : { id: change.actorId, fullName: change.actorName },
  reason: change.reason,
})

const notMember = () => problem(403, 'Bạn không phải thành viên của CLB này.', 'NOT_A_MEMBER')
const isKind = (value: string): value is PersonnelChangeKind => PERSONNEL_CHANGE_KINDS.some((kind) => kind === value)

export const personnelHandlers = [
  http.get(`${API}/clubs/:clubId/personnel-changes`, async ({ request, params }) => {
    await networkDelay()
    const user = currentUser()
    if (!user.ok) return user.response
    const clubId = String(params.clubId)
    if (!canAccessClub(user.value.id, clubId)) return notMember()
    if (!can(user.value.id, clubId, 'ORG-03')) return forbidden(clubId, 'ORG-03', 'xem lịch sử thay đổi nhân sự')
    const url = new URL(request.url)
    const termId = url.searchParams.get('termId')
    const kind = url.searchParams.get('kind')
    const from = url.searchParams.get('from')
    const to = url.searchParams.get('to')
    const errors = [
      ...(kind !== null && !isKind(kind) ? [{ field: 'kind', message: 'Loại thay đổi không hợp lệ.' }] : []),
      ...(from !== null && !isRealDate(from) ? [{ field: 'from', message: 'Ngày không hợp lệ.' }] : []),
      ...(to !== null && !isRealDate(to) ? [{ field: 'to', message: 'Ngày không hợp lệ.' }] : []),
      ...(from !== null && to !== null && isRealDate(from) && isRealDate(to) && from > to ? [{ field: 'to', message: 'Đến ngày phải sau hoặc bằng từ ngày.' }] : []),
    ]
    if (errors.length > 0) return problem(400, 'Bộ lọc chưa hợp lệ.', 'VALIDATION', errors)
    const term = termId === null ? currentTermOf(clubId) : db.terms.find((candidate) => candidate.id === termId && candidate.clubId === clubId)
    if (termId !== null && !term) return problem(404, 'Không tìm thấy nhiệm kỳ.', 'TERM_NOT_FOUND')
    if (term?.status === 'PREPARING') return problem(400, 'Nhiệm kỳ chưa bắt đầu nên chưa có thay đổi nhân sự.', 'VALIDATION', [{ field: 'termId', message: 'Chọn nhiệm kỳ hiện tại hoặc đã đóng.' }])
    const inTerm = term ? changesInTerm(db.personnelChanges, term) : []
    const people = new Map<string, PersonRef>()
    for (const change of inTerm) if (!people.has(change.userId)) people.set(change.userId, { id: change.userId, fullName: change.personName })
    const rows = filterPersonnelChanges(inTerm, { kind: kind && isKind(kind) ? kind : undefined, userId: url.searchParams.get('userId') ?? undefined, from: from ?? undefined, to: to ?? undefined })
    const body: PersonnelChangeList = {
      ...paginate(rows.map(toChange), url, 20),
      term: term ? { id: term.id, name: term.name, startOn: term.startOn, endOn: term.endOn, closed: term.status === 'CLOSED' } : null,
      people: [...people.values()].toSorted((a, b) => a.fullName.localeCompare(b.fullName, 'vi')),
    }
    return HttpResponse.json(body)
  }),
]
