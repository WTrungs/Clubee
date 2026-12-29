import { expect, test } from '@playwright/test'
import { inSeconds, signIn, vnDay } from './client.ts'

test('bàn giao nhiệm kỳ: khai báo, kết quả bầu, xác nhận, hoàn tất, Thủ quỹ mới, tra cứu nhiệm kỳ cũ', async ({ browser }) => {
  const people = await Promise.all([signIn(browser, 'tu.chau'), signIn(browser, 'tam.duong'), signIn(browser, 'ha.le')])
  const sample = (await people[0].do('clubRepository', 'directory', { q: 'Tiếng Anh' })).content.find((item) => item.shortName === 'ECC')
  if (!sample) throw new Error('Thiếu CLB mẫu ECC')
  const club = { id: sample.id }
  const details = await Promise.all(people.map((person) => person.do('clubRepository', 'getClub', club.id)))
  const president = people[details.findIndex((detail) => detail.myPositionTitles.includes('Chủ nhiệm'))]
  const [successor, treasurer] = people.filter((person) => person !== president)
  if (!president || !successor || !treasurer) throw new Error('Không tìm được Chủ nhiệm của CLB mẫu')
  test.skip(details[0]?.currentTerm?.startOn === vnDay(), 'Nhiệm kỳ mới bắt đầu hôm nay nên chưa bàn giao tiếp được; tạo lại dữ liệu mẫu để chạy lại.')
  const task = await president.do('taskRepository', 'create', club.id, {
    title: 'Kiểm kho', description: '', scopeType: 'CLUB', scopeId: club.id, ownerId: successor.id, collaboratorIds: [], startAt: inSeconds(0), dueAt: inSeconds(5 * 86_400), prerequisiteIds: [], priority: 'LOW',
  })
  const current = (await president.do('termRepository', 'list', club.id)).find((term) => term.status === 'RUNNING')
  if (!current) throw new Error('Thiếu nhiệm kỳ đang chạy')
  const next = await president.do('termRepository', 'create', club.id, { name: 'Nhiệm kỳ kế tiếp', startOn: vnDay(1), endOn: vnDay(365) })
  await president.refused('TERM_PREPARING_EXISTS', 'termRepository', 'create', club.id, { name: 'Nhiệm kỳ thừa', startOn: vnDay(2), endOn: vnDay(366) })
  const started = await president.do('termRepository', 'startHandover', club.id, { fromTermId: current.id, toTermId: next.id })
  await successor.refused('FORBIDDEN', 'termRepository', 'appointments', club.id, started.id)
  await president.do('termRepository', 'saveAppointments', club.id, started.id, {
    appointments: [{ role: 'PRESIDENT', departmentId: null, userId: successor.id }, { role: 'TREASURER', departmentId: null, userId: treasurer.id }],
    version: started.version,
  })
  const pending = await successor.do('termRepository', 'items', club.id, started.id, { page: 0, size: 50 })
  expect(pending.content.length).toBeGreaterThan(0)
  const waiting = pending.content.filter((item) => item.status === 'PENDING')
  await successor.do('termRepository', 'confirmItems', club.id, started.id, { items: waiting.map((item) => ({ itemId: item.id, version: item.version, ...(item.event ? { eventLead: { action: 'KEEP' as const } } : {}) })) })
  const ready = await president.do('termRepository', 'handover', club.id, started.id)
  expect(ready.blockers).toEqual([])
  const done = await president.do('termRepository', 'complete', club.id, started.id, { action: 'COMPLETE', version: ready.version })
  expect(done.status).toBe('COMPLETED')

  expect((await successor.do('clubRepository', 'getClub', club.id)).myPositionTitles).toContain('Chủ nhiệm')
  expect((await president.do('clubRepository', 'getClub', club.id)).allowedActions).not.toContain('MANAGE_ORG')
  const fund = await treasurer.do('financeRepository', 'fund', club.id, (await treasurer.do('clubRepository', 'getClub', club.id)).generalFundId)
  expect(fund.allowedActions.length).toBeGreaterThan(0)
  const past = await successor.do('termRepository', 'overview', club.id, current.id)
  expect(past.board.some((row) => row.person.id === president.id)).toBe(true)
  expect((await successor.do('taskRepository', 'get', club.id, task.id)).title).toBe('Kiểm kho')
})
