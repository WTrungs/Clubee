import { expect, test } from '@playwright/test'
import { admit, foundClub, inSeconds, signIn } from './client.ts'

test('tuyển thành viên: mở đợt, nộp đơn, chấm vòng, chốt, nhận chỗ, dự bị', async ({ browser }) => {
  const [president, judge, winner, reserve] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly'), signIn(browser, 'linh.dang'), signIn(browser, 'son.ta')])
  const club = await foundClub(president)
  const media = await president.do('orgRepository', 'createDepartment', club.id, { name: 'Truyền thông', description: '' })
  await admit(club, [judge], media.id)
  let drive = await president.do('recruitmentRepository', 'create', club.id, {
    name: 'Tuyển ban Truyền thông', description: 'Cần bạn viết bài và chụp ảnh.', opensAt: inSeconds(2), closesAt: inSeconds(12),
    quotas: [{ departmentId: media.id, quota: 1 }], rounds: [{ id: null, name: 'Phỏng vấn' }], questions: [{ id: null, text: 'Vì sao bạn muốn tham gia?', required: true }],
    judgeIds: [judge.id], criteria: [{ id: null, name: 'Thái độ', maxScore: 10 }],
  })
  await expect.poll(async () => (await president.do('recruitmentRepository', 'get', club.id, drive.id)).status, { timeout: 15_000 }).toBe('OPEN')
  const question = drive.questions[0]?.id ?? ''
  await winner.refused('VALIDATION', 'recruitmentRepository', 'apply', drive.id, { choices: [media.id], answers: [] })
  for (const applicant of [winner, reserve]) await applicant.do('recruitmentRepository', 'apply', drive.id, { choices: [media.id], answers: [{ questionId: question, text: 'Em thích làm truyền thông.' }] })
  await winner.refused('ALREADY_APPLIED', 'recruitmentRepository', 'apply', drive.id, { choices: [media.id], answers: [{ questionId: question, text: 'Em nộp lại.' }] })
  await president.refused('RECRUITMENT_HAS_APPLICATIONS', 'recruitmentRepository', 'earlyClose', club.id, drive.id, (await president.do('recruitmentRepository', 'get', club.id, drive.id)).version, 'Đã đủ đơn.')
  await expect.poll(async () => (await president.do('recruitmentRepository', 'get', club.id, drive.id)).status, { timeout: 25_000 }).not.toBe('OPEN')
  drive = await president.do('recruitmentRepository', 'get', club.id, drive.id)

  const board = await judge.do('recruitmentRepository', 'judging', club.id, drive.id)
  expect(board.rows.length).toBe(2)
  for (const row of board.rows) {
    if (row.related === null) await judge.do('recruitmentRepository', 'declareConflict', club.id, drive.id, row.application.id, row.roundId, { related: false, note: '' })
    await judge.do('recruitmentRepository', 'submitScorecard', club.id, drive.id, row.application.id, row.roundId, { scores: board.criteria.map((criterion) => ({ criterionId: criterion.id, score: 8 })), comment: 'Trả lời tốt.', conclusion: 'PASS', version: null })
  }
  const roundId = drive.rounds[0]?.id ?? ''
  const applications = await president.do('recruitmentRepository', 'applications', club.id, drive.id, {})
  for (const application of applications.content) {
    await president.do('recruitmentRepository', 'reviewRound', club.id, drive.id, application.id, roundId, { result: 'PASS', score: application.applicant.id === winner.id ? 90 : 70, note: '', version: application.version })
  }
  const proposal = await president.do('recruitmentRepository', 'proposal', club.id, drive.id)
  expect(proposal.blockers).toEqual([])
  expect(proposal.rows[0]).toMatchObject({ decision: 'ADMITTED', application: { applicant: { id: winner.id } } })
  await president.do('recruitmentRepository', 'finalize', club.id, drive.id, {
    decisions: proposal.rows.map((row) => ({ applicationId: row.application.id, decision: row.decision, departmentId: row.departmentId, reserveOrder: row.reserveOrder })), responseDays: 3, version: proposal.version,
  })
  const mine = (await winner.do('recruitmentRepository', 'myApplications')).find((row) => row.recruitment.id === drive.id)
  if (!mine) throw new Error('Thiếu đơn của người trúng tuyển')
  await winner.do('recruitmentRepository', 'respond', mine.id, { decision: 'DECLINE', version: mine.version })
  drive = await president.do('recruitmentRepository', 'get', club.id, drive.id)
  const called = (await reserve.do('recruitmentRepository', 'myApplications')).find((row) => row.recruitment.id === drive.id)
  if (called?.status === 'RESERVE') await president.do('recruitmentRepository', 'callReserve', club.id, drive.id, media.id, drive.version)
  const offered = (await reserve.do('recruitmentRepository', 'myApplications')).find((row) => row.recruitment.id === drive.id)
  expect(offered?.status).toBe('ADMITTED')
  await reserve.do('recruitmentRepository', 'respond', offered?.id ?? '', { decision: 'ACCEPT', version: offered?.version ?? 0 })
  const joined = await reserve.do('memberRepository', 'myMembership', club.id)
  expect(['PROBATION', 'ACTIVE']).toContain(joined.status)
})
