import { act, renderHook, waitFor } from '@testing-library/react'
import { http } from 'msw'
import type { ReactNode } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useNavigate } from 'react-router'
import type { ApiError } from '@/api/apiError'
import { problem } from '@/api/mocks/mockHttp'
import { server } from '@/api/mocks/server'
import { vnDate } from '@/api/mocks/mockTime'
import { db } from '@/api/mocks/db'
import { grantPosition } from '@/api/mocks/mockPermissions'
import { formatDate } from '@/shared/format/formatDate'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { termRepository } from '@/features/term/model/termRepository'
import { createTestWrapper, signInAs } from '@/testUtils'
import { orgRepository } from '../model/orgRepository'
import { roleRepository } from '../model/roleRepository'
import { currentHead, positionEndNote, positionPeriod, positionStatusDisplay } from './orgDisplay'
import { usePositionsLookupViewModel } from './usePositionsLookupViewModel'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)
const OLD_TERM = 't-guitar-2025'

afterEach(() => vi.restoreAllMocks())

describe('role holder lookup (FR-ORG-11)', () => {
  it('counts assignments across scopes separately from people and filters before pagination', async () => {
    signInAs('u-anh')
    const role = await roleRepository.createRole('c-guitar', { name: 'Cố vấn các ban', color: 'blue', level: 5, scopeType: 'DEPARTMENT', permissions: ['MEM-01'] })
    const scopes = db.departments.filter((item) => item.clubId === 'c-guitar' && item.status === 'ACTIVE')
    for (const [index, userId] of ['u-ha', 'u-ha', 'u-long'].entries()) {
      grantPosition({ userId, clubId: 'c-guitar', role: 'CUSTOM', roleId: role.id, scopeId: scopes[index]!.id, assignedBy: 'u-anh', startOn: vnDate(index === 1 ? 2 : 0) })
    }
    expect((await roleRepository.roles('c-guitar')).roles.find((item) => item.id === role.id)?.holderCount).toBe(2)
    const first = await orgRepository.positions('c-guitar', { roleId: role.id, size: 2 })
    const second = await orgRepository.positions('c-guitar', { roleId: role.id, size: 2, page: 1 })
    expect(first).toMatchObject({ totalElements: 3, totalPages: 2 })
    expect(second.content).toHaveLength(1)
    expect([...first.content, ...second.content].every((item) => item.roleRef.id === role.id)).toBe(true)
    expect([...first.content, ...second.content].some((item) => item.status === 'UPCOMING')).toBe(true)
    signInAs('u-ha')
    const own = await orgRepository.positions('c-guitar', { roleId: role.id, size: 1 })
    expect(own).toMatchObject({ totalElements: 2, totalPages: 2 })
    expect(own.content.every((item) => item.holder.id === 'u-ha' && item.revokeReason === null)).toBe(true)
    expect(await orgRepository.positions('c-guitar', { roleId: role.id, userId: 'u-long' })).toMatchObject({ content: [], totalElements: 0, totalPages: 0 })
  })

  it('rejects missing and foreign roles and returns an empty page for a role with no assignments', async () => {
    signInAs('u-anh')
    for (const roleId of ['missing-role', 'role-c-english-president']) {
      expect(await fail(orgRepository.positions('c-guitar', { roleId }))).toMatchObject({ status: 404, code: 'ROLE_NOT_FOUND' })
    }
    const role = await roleRepository.createRole('c-guitar', { name: 'Chưa phân công', color: 'blue', level: 5, scopeType: 'CLUB', permissions: [] })
    expect(await orgRepository.positions('c-guitar', { roleId: role.id })).toMatchObject({ content: [], totalElements: 0, totalPages: 0 })
  })

  it('does not expose revocation reasons to a holder without ORG-03', async () => {
    signInAs('u-anh')
    const role = await roleRepository.createRole('c-guitar', { name: 'Cố vấn đã kết thúc', color: 'blue', level: 5, scopeType: 'CLUB', permissions: [] })
    const ended = grantPosition({ userId: 'u-ha', clubId: 'c-guitar', role: 'CUSTOM', roleId: role.id, scopeId: 'c-guitar', assignedBy: 'u-anh', startOn: vnDate(-3), endOn: vnDate(-1) })
    ended.revokedAt = vnDate(-1)
    ended.revokeReason = 'Lý do cần giữ kín'
    signInAs('u-ha')
    const page = await orgRepository.positions('c-guitar', { roleId: role.id, holding: 'ENDED' })
    expect(page.content).toHaveLength(1)
    expect(page.content[0]).toMatchObject({ id: ended.id, revokeReason: null, status: 'ENDED' })
  })

  it('filters archived roles in a closed term using the historical role name', async () => {
    signInAs('u-anh')
    const role = await roleRepository.createRole('c-guitar', { name: 'Tên role lịch sử', color: 'blue', level: 5, scopeType: 'CLUB', permissions: [] })
    const ended = grantPosition({ userId: 'u-ha', clubId: 'c-guitar', role: 'CUSTOM', roleId: role.id, scopeId: 'c-guitar', assignedBy: 'u-anh', termId: OLD_TERM, startOn: vnDate(-300), endOn: vnDate(-100) })
    const storedRole = db.roles.find((item) => item.id === role.id)!
    storedRole.name = 'Tên sau khi đổi'
    storedRole.archivedAt = vnDate(-10)
    const page = await orgRepository.positions('c-guitar', { roleId: role.id, termId: OLD_TERM })
    expect(page).toMatchObject({ totalElements: 1, totalPages: 1 })
    expect(page.content[0]).toMatchObject({ id: ended.id, roleRef: { id: role.id, name: 'Tên role lịch sử' }, status: 'ENDED' })
  })
})

describe('looking up current positions (FR-ORG-06)', () => {
  it('lists only current and upcoming positions by default, in pages, without positions of closed terms', async () => {
    signInAs('u-ha')
    const page = await orgRepository.positions('c-guitar', {})
    expect(page).toMatchObject({ page: 0, size: 50 })
    expect(page.content.every((position) => position.status === 'ACTIVE')).toBe(true)
    expect(page.content.some((position) => position.id.startsWith('p-2025-'))).toBe(false)
    // Ban chủ nhiệm đứng trước, rồi tới trưởng ban theo tên ban.
    expect(page.content.slice(0, 3).map((position) => position.role)).toEqual(['PRESIDENT', 'VICE_PRESIDENT', 'TREASURER'])
    // Mở bằng mã nhiệm kỳ đang chạy cũng ra đúng danh sách đó.
    expect((await orgRepository.positions('c-guitar', { termId: 't-guitar-2026' })).totalElements).toBe(page.totalElements)

    const small = await orgRepository.positions('c-guitar', { size: 2, page: 1 })
    expect(small).toMatchObject({ page: 1, size: 2, totalElements: page.totalElements })
    expect(small.content.map((position) => position.id)).toEqual(page.content.slice(2, 4).map((position) => position.id))
  })

  it('filters by scope type and finds people or departments without diacritics', async () => {
    signInAs('u-ha')
    const events = await orgRepository.positions('c-guitar', { scopeType: 'EVENT' })
    expect(events.content.length).toBeGreaterThan(0)
    expect(events.content.every((position) => position.role === 'EVENT_LEAD' && position.scope.type === 'EVENT')).toBe(true)
    expect((await orgRepository.positions('c-guitar', { scopeType: 'SUBCOMMITTEE' })).content.every((position) => position.role === 'SUBCOMMITTEE_LEAD')).toBe(true)

    const linh = await orgRepository.positions('c-guitar', { q: 'khanh linh' })
    expect(linh.content.map((position) => position.holder.id)).toEqual(expect.arrayContaining(['u-linh']))
    expect(linh.content.every((position) => position.holder.id === 'u-linh')).toBe(true)
    expect((await orgRepository.positions('c-guitar', { q: 'hau can', scopeType: 'DEPARTMENT' })).content.map((position) => position.holder.id)).toEqual(['u-long'])

    expect(await fail(orgRepository.positions('c-guitar', { scopeType: 'TEAM' as never }))).toMatchObject({ status: 400, fieldErrors: [{ field: 'scopeType', message: 'Loại phạm vi không hợp lệ.' }] })
  })
})

describe('positions of a closed term (FR-ORG-06, BR-DATA-02)', () => {
  it('returns the standing positions held during that term with department names as they were', async () => {
    signInAs('u-ha')
    const old = await orgRepository.positions('c-guitar', { termId: OLD_TERM })
    expect(old.totalElements).toBe(7)
    expect(old.content.every((position) => position.status === 'ENDED')).toBe(true)
    expect(old.content.some((position) => position.scope.type === 'EVENT' || position.scope.type === 'SUBCOMMITTEE')).toBe(false)
    expect(old.content.find((position) => position.holder.id === 'u-linh')?.scope).toMatchObject({ id: 'd-media', name: 'Truyền thông và Sự kiện' })
    // Người đã rời CLB vẫn có trong lịch sử.
    expect(old.content.map((position) => position.holder.id)).toEqual(expect.arrayContaining(['u-dat', 'u-phuong']))

    const longVice = old.content.find((position) => position.holder.id === 'u-long')
    expect(longVice).toMatchObject({ role: 'DEPARTMENT_VICE_HEAD', endOn: vnDate(-201), revokedOn: vnDate(-200), revokeReason: null, allowedActions: [] })
    expect((await orgRepository.positions('c-guitar', { termId: OLD_TERM, scopeType: 'DEPARTMENT' })).totalElements).toBe(4)

    // Chỉ ban chủ nhiệm thấy lý do thu hồi (SRS 3.5); ngày thu hồi là ngày thao tác, ngày hiệu lực cuối là hôm trước.
    signInAs('u-anh')
    const seenByBoard = (await orgRepository.positions('c-guitar', { termId: OLD_TERM, q: 'long' })).content[0]
    expect(seenByBoard).toMatchObject({ endOn: vnDate(-201), revokedOn: vnDate(-200), revokeReason: 'Xin thôi chức để tập trung thi cuối kỳ.' })
    if (!seenByBoard) throw new Error('Thiếu chức cũ của Long')
    expect(positionEndNote(seenByBoard)).toBe(`Thu hồi ngày ${formatDate(vnDate(-200))}: Xin thôi chức để tập trung thi cuối kỳ.`)
  })

  it('keeps a position revoked with a future handover date active until its last day, with the action date as revokedOn', async () => {
    signInAs('u-anh')
    const linh = (await orgRepository.positions('c-guitar', { q: 'khanh linh', scopeType: 'DEPARTMENT' })).content[0]
    if (!linh) throw new Error('Thiếu Trưởng ban của Linh')
    await orgRepository.revoke('c-guitar', linh.id, { reason: 'Chuyển sang lo hậu cần cho sự kiện lớn.', handoverOn: vnDate(5), version: linh.version })
    const after = (await orgRepository.positions('c-guitar', { q: 'khanh linh', scopeType: 'DEPARTMENT' })).content[0]
    expect(after).toMatchObject({ id: linh.id, status: 'ACTIVE', endOn: vnDate(4), revokedOn: vnDate(0), revokeReason: 'Chuyển sang lo hậu cần cho sự kiện lớn.' })
  })

  it('refuses terms of other clubs, preparing terms and people outside the club', async () => {
    signInAs('u-anh')
    expect(await fail(orgRepository.positions('c-guitar', { termId: 't-english-2026' }))).toMatchObject({ status: 404, code: 'TERM_NOT_FOUND' })
    const preparing = await termRepository.create('c-guitar', { name: 'Nhiệm kỳ 2027–2028', startOn: vnDate(301), endOn: vnDate(665) })
    expect(await fail(orgRepository.positions('c-guitar', { termId: preparing.id }))).toMatchObject({ status: 400 })

    signInAs('u-tu')
    expect(await fail(orgRepository.positions('c-guitar', { termId: OLD_TERM }))).toMatchObject({ status: 403, code: 'NOT_A_MEMBER' })
  })
})

describe('position display', () => {
  it('describes the period, early end and status', () => {
    expect(positionPeriod({ startOn: '2026-09-01', endOn: '2027-08-31', untilHandover: false })).toBe('01/09/2026 – 31/08/2027')
    expect(positionPeriod({ startOn: '2026-09-01', endOn: '2027-08-31', untilHandover: true })).toBe('Từ 01/09/2026, đến khi bàn giao xong')
    expect(positionPeriod({ startOn: '2026-11-01', endOn: null, untilHandover: false })).toBe('Từ 01/11/2026, đến khi sự kiện đóng')
    expect(positionPeriod({ role: 'JUDGE', startOn: '2026-11-01', endOn: null, untilHandover: false })).toBe('Từ 01/11/2026, đến khi đợt tuyển đóng')
    expect(positionPeriod({ startOn: '2026-11-20', endOn: '2026-11-15', untilHandover: false })).toBe('Hủy trước ngày bắt đầu 20/11/2026')
    expect(positionEndNote({ revokedOn: '2026-03-02', revokeReason: 'Xin thôi chức.' })).toBe('Thu hồi ngày 02/03/2026: Xin thôi chức.')
    expect(positionEndNote({ revokedOn: '2026-03-02', revokeReason: null })).toBe('Thu hồi ngày 02/03/2026')
    expect(positionEndNote({ revokedOn: null, revokeReason: null })).toBeNull()
    expect(positionStatusDisplay.ENDED.label).toBe('Đã kết thúc')
    expect(currentHead([{ role: 'DEPARTMENT_HEAD' as const, status: 'ENDED' as const }])).toBeUndefined()
  })
})

describe('usePositionsLookupViewModel', () => {
  async function renderLookup(path: string) {
    signInAs('u-ha')
    const club = await clubRepository.getClub('c-guitar')
    const { wrapper: Base } = createTestWrapper(path)
    const wrapper = ({ children }: { children: ReactNode }) => (
      <Base>
        <ClubContext.Provider value={{ clubId: 'c-guitar', club }}>{children}</ClubContext.Provider>
      </Base>
    )
    return renderHook(() => usePositionsLookupViewModel(true), { wrapper })
  }

  it('resets pagination on role navigation, removes the role filter and never shows another role as placeholder', async () => {
    signInAs('u-ha')
    const club = await clubRepository.getClub('c-guitar')
    const sample = await orgRepository.positions('c-guitar', {})
    let finish: (value: typeof sample) => void = () => undefined
    const requests = vi.spyOn(orgRepository, 'positions').mockImplementation((_clubId, query) => query.roleId
      ? new Promise((resolve) => { finish = resolve })
      : Promise.resolve({ ...sample, page: query.page ?? 0, totalElements: 120, totalPages: 3 }))
    const { wrapper: Base } = createTestWrapper('/clubs/c-guitar/structure?tab=positions')
    const wrapper = ({ children }: { children: ReactNode }) => <Base><ClubContext.Provider value={{ clubId: club.id, club }}>{children}</ClubContext.Provider></Base>
    const { result } = renderHook(() => ({ vm: usePositionsLookupViewModel(true), navigate: useNavigate() }), { wrapper })
    await waitFor(() => expect(result.current.vm.positions.length).toBeGreaterThan(0))
    act(() => result.current.vm.setPage(2))
    await waitFor(() => expect(result.current.vm.page).toBe(2))
    act(() => void result.current.navigate('/clubs/c-guitar/structure?tab=positions&roleId=role-c-guitar-president'))
    await waitFor(() => expect(requests).toHaveBeenCalledWith('c-guitar', expect.objectContaining({ roleId: 'role-c-guitar-president', page: 0 })))
    expect(result.current.vm.loading).toBe(true)
    expect(result.current.vm.positions).toEqual([])
    expect(result.current.vm.totalElements).toBe(0)
    expect(result.current.vm.refreshing).toBe(false)
    await act(async () => finish({ ...sample, content: [], totalElements: 0, totalPages: 0 }))
    await waitFor(() => expect(result.current.vm.loading).toBe(false))
    act(() => void result.current.navigate(-1))
    await waitFor(() => expect(result.current.vm.roleId).toBe(''))
    await waitFor(() => expect(result.current.vm.page).toBe(0))
    act(() => void result.current.navigate(1))
    await waitFor(() => expect(result.current.vm.roleId).toBe('role-c-guitar-president'))
    act(() => result.current.vm.clearFilters())
    await waitFor(() => expect(result.current.vm.roleId).toBe(''))
    expect(result.current.vm.page).toBe(0)
  })

  it('does not reuse another club result while loading and resets its page', async () => {
    signInAs('u-ha')
    const [guitar, english] = await Promise.all([clubRepository.getClub('c-guitar'), clubRepository.getClub('c-english')])
    const sample = await orgRepository.positions('c-guitar', {})
    let currentClub = guitar
    let finish: (value: typeof sample) => void = () => undefined
    const requests = vi.spyOn(orgRepository, 'positions').mockImplementation((clubId, query) => clubId === guitar.id
      ? Promise.resolve({ ...sample, page: query.page ?? 0, totalElements: 120, totalPages: 3 })
      : new Promise((resolve) => { finish = resolve }))
    const { wrapper: Base } = createTestWrapper()
    const wrapper = ({ children }: { children: ReactNode }) => <Base><ClubContext.Provider value={{ clubId: currentClub.id, club: currentClub }}>{children}</ClubContext.Provider></Base>
    const { result, rerender } = renderHook(() => usePositionsLookupViewModel(true), { wrapper })
    await waitFor(() => expect(result.current.positions.length).toBeGreaterThan(0))
    act(() => result.current.setPage(2))
    await waitFor(() => expect(result.current.page).toBe(2))
    currentClub = english
    rerender()
    await waitFor(() => expect(requests).toHaveBeenCalledWith(english.id, expect.objectContaining({ page: 0 })))
    expect(result.current.positions).toEqual([])
    expect(result.current.totalElements).toBe(0)
    expect(result.current.loading).toBe(true)
    await act(async () => finish({ ...sample, content: [], totalElements: 0, totalPages: 0 }))
    await waitFor(() => expect(result.current.loading).toBe(false))
  })

  it('retries failed role results and can remove only the role while keeping other filters', async () => {
    server.use(http.get('*/clubs/:clubId/positions', () => problem(503, 'Máy chủ đang bận.', 'UNAVAILABLE')))
    const { result } = await renderLookup('/clubs/c-guitar/structure?tab=positions&roleId=role-c-guitar-president&scope=CLUB')
    await waitFor(() => expect(result.current.error).not.toBeNull())
    expect(result.current.positions).toEqual([])
    server.resetHandlers()
    act(() => result.current.refetch())
    await waitFor(() => expect(result.current.error).toBeNull())
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(result.current.positions).toEqual([])
    act(() => result.current.setRoleId(''))
    await waitFor(() => expect(result.current.roleId).toBe(''))
    expect(result.current.scopeType).toBe('CLUB')
    await waitFor(() => expect(result.current.positions.length).toBeGreaterThan(0))
  })

  it('opens the closed term from the URL, offers it in the term picker and hides event scopes', async () => {
    const { result } = await renderLookup(`/clubs/c-guitar/structure?tab=positions&term=${OLD_TERM}`)
    await waitFor(() => expect(result.current.closedTerm?.id).toBe(OLD_TERM))
    await waitFor(() => expect(result.current.totalElements).toBe(7))
    expect(result.current.termOptions).toEqual([
      { value: '', label: 'Hiện tại - Nhiệm kỳ 2026–2027' },
      { value: OLD_TERM, label: 'Nhiệm kỳ 2025–2026 (đã đóng)' },
    ])
    expect(result.current.scopeFilters.map((filter) => filter.value)).toEqual(['', 'CLUB', 'DEPARTMENT'])
  })

  it('ignores an event scope in an old link to a closed term, and keeps every scope for the running term', async () => {
    const past = await renderLookup(`/clubs/c-guitar/structure?tab=positions&term=${OLD_TERM}&scope=EVENT`)
    expect(past.result.current.scopeType).toBe('')
    await waitFor(() => expect(past.result.current.totalElements).toBe(7))
    past.unmount()

    const running = await renderLookup('/clubs/c-guitar/structure?tab=positions&term=t-guitar-2026&scope=EVENT')
    expect(running.result.current.scopeType).toBe('EVENT')
    expect(running.result.current.scopeFilters.map((filter) => filter.value)).toEqual(['', 'CLUB', 'DEPARTMENT', 'EVENT', 'SUBCOMMITTEE', 'RECRUITMENT'])
  })

  it('drops an event scope when switching to a closed term, since closed terms only list standing positions', async () => {
    const { result } = await renderLookup('/clubs/c-guitar/structure?tab=positions&scope=EVENT')
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(result.current.scopeType).toBe('EVENT')
    act(() => result.current.setTermId(OLD_TERM))
    await waitFor(() => expect(result.current.termId).toBe(OLD_TERM))
    expect(result.current.scopeType).toBe('')
  })

  it('reports a failed term list and keeps the chosen term in the picker instead of showing the current term', async () => {
    server.use(http.get('*/clubs/:clubId/terms', () => problem(503, 'Máy chủ đang bận.', 'UNAVAILABLE')))
    const { result } = await renderLookup(`/clubs/c-guitar/structure?tab=positions&term=${OLD_TERM}`)
    await waitFor(() => expect(result.current.termsError).not.toBeNull())
    expect(result.current.termOptions.at(-1)).toEqual({ value: OLD_TERM, label: 'Nhiệm kỳ đã chọn' })
    // Danh sách chức vụ vẫn tải được, chỉ thiếu dòng nêu tên nhiệm kỳ.
    await waitFor(() => expect(result.current.totalElements).toBe(7))
    expect(result.current.closedTerm).toBeNull()
  })
})
