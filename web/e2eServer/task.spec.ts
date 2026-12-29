import { expect, test } from '@playwright/test'
import { admit, foundClub, inSeconds, pdfFile, signIn, textFile } from './client.ts'

const day = 86_400

test('giao việc: tiền đề, nộp, yêu cầu làm lại, nghiệm thu, bình luận, đổi người, hủy, khối lượng việc', async ({ browser }) => {
  const [president, owner, helper] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly'), signIn(browser, 'vy.hoang')])
  const club = await foundClub(president)
  await admit(club, [owner, helper])
  const base = { description: '', scopeType: 'CLUB' as const, scopeId: club.id, startAt: inSeconds(0), dueAt: inSeconds(3 * day), priority: 'MEDIUM' as const }
  const first = await president.do('taskRepository', 'create', club.id, { ...base, title: 'Đặt phòng', ownerId: owner.id, collaboratorIds: [helper.id], prerequisiteIds: [] })
  const second = await president.do('taskRepository', 'create', club.id, { ...base, title: 'Trang trí', ownerId: helper.id, collaboratorIds: [], prerequisiteIds: [first.id] })
  expect(second.prerequisites[0]).toMatchObject({ id: first.id, canOpen: true, scopeName: 'Toàn CLB' })
  await owner.refused('SCOPE_FORBIDDEN', 'taskRepository', 'create', club.id, { ...base, title: 'Tự giao việc', ownerId: owner.id, collaboratorIds: [], prerequisiteIds: [] })

  let task = await owner.do('taskRepository', 'transition', club.id, first.id, { action: 'START', version: first.version })
  const file = await owner.do('taskRepository', 'uploadAttachment', club.id, first.id, pdfFile('biên nhận phòng.pdf'))
  await owner.refused('INVALID_FILE', 'taskRepository', 'uploadAttachment', club.id, first.id, textFile('virus.exe', 'application/octet-stream', 'MZ'))
  task = await owner.do('taskRepository', 'transition', club.id, first.id, { action: 'SUBMIT', version: task.version, note: 'Em đã đặt phòng.', attachmentIds: [file.id] })
  await owner.refused('FORBIDDEN', 'taskRepository', 'transition', club.id, first.id, { action: 'APPROVE', version: task.version })
  task = await president.do('taskRepository', 'transition', club.id, first.id, { action: 'REQUEST_CHANGES', version: task.version, reason: 'Thiếu giờ nhận phòng.' })
  expect(task.status).toBe('IN_PROGRESS')
  task = await owner.do('taskRepository', 'transition', club.id, first.id, { action: 'SUBMIT', version: task.version, note: 'Em đã bổ sung.', attachmentIds: [(await owner.do('taskRepository', 'uploadAttachment', club.id, first.id, pdfFile('biên nhận mới.pdf'))).id] })
  expect((await president.do('taskRepository', 'downloadAttachment', club.id, first.id, file.id)).blob.size).toBeGreaterThan(10)
  const comment = await helper.do('taskRepository', 'addComment', club.id, first.id, { body: 'Phòng này có máy chiếu <b>không</b>?', attachmentIds: [] })
  expect(comment.body).toBe('Phòng này có máy chiếu <b>không</b>?')
  await helper.do('taskRepository', 'hideComment', club.id, first.id, comment.id)
  task = await president.do('taskRepository', 'transition', club.id, first.id, { action: 'APPROVE', version: task.version, note: 'Tốt lắm.' })
  expect(task.status).toBe('DONE')

  let next = await helper.do('taskRepository', 'transition', club.id, second.id, { action: 'START', version: second.version })
  next = await president.do('taskRepository', 'update', club.id, second.id, { ownerId: owner.id, reason: 'Bạn Vy bận thi.', version: next.version })
  expect(next.owner.id).toBe(owner.id)
  next = await president.do('taskRepository', 'update', club.id, second.id, { dueAt: inSeconds(5 * day), reason: 'Gia hạn thêm.', version: next.version })
  const load = await president.do('taskRepository', 'workload', club.id, { type: 'CLUB', id: null })
  expect(load).toBeTruthy()
  next = await president.do('taskRepository', 'transition', club.id, second.id, { action: 'CANCEL', version: next.version, reason: 'Không cần trang trí nữa.' })
  expect(next.status).toBe('CANCELLED')
  const mine = await owner.do('taskRepository', 'listMine', { clubId: club.id })
  expect(mine.content.map((item) => item.title)).toContain('Đặt phòng')
})
