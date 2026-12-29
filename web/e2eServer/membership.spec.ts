import { expect, test } from '@playwright/test'
import { admit, foundClub, membershipOf, signIn, vnDay } from './client.ts'

test('gia nhập: mời, gửi yêu cầu, duyệt, từ chối, gửi lại', async ({ browser }) => {
  const [president, applicant, declined] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly'), signIn(browser, 'vy.hoang')])
  const club = await foundClub(president)
  const invitation = await president.do('memberRepository', 'createInvitation', club.id, { kind: 'LINK' })
  const preview = await applicant.do('memberRepository', 'invitationPreview', invitation.token)
  expect(preview.club.name).toBe(club.name)

  await applicant.do('memberRepository', 'requestToJoin', club.id, { introduction: 'Em muốn tham gia câu lạc bộ.', invitationToken: invitation.token })
  await applicant.refused('ALREADY_MEMBER', 'memberRepository', 'requestToJoin', club.id, { introduction: 'Em gửi lại lần nữa.' })
  await applicant.refused('MEMBERSHIP_PENDING', 'clubRepository', 'getClub', club.id)
  await declined.do('memberRepository', 'requestToJoin', club.id, { introduction: 'Em cũng muốn tham gia.' })

  const requests = await president.do('memberRepository', 'joinRequests', club.id, {})
  expect(requests.totalElements).toBe(2)
  const first = requests.content.find((item) => item.applicant.id === applicant.id)
  const second = requests.content.find((item) => item.applicant.id === declined.id)
  if (!first || !second) throw new Error('Thiếu yêu cầu gia nhập')
  expect(first.invitedBy?.id).toBe(president.id)
  const media = await president.do('orgRepository', 'createDepartment', club.id, { name: 'Truyền thông', description: '' })
  await president.do('memberRepository', 'transition', club.id, first.membershipId, { action: 'APPROVE_PROBATION', version: first.version, departmentId: media.id })
  await president.refused('VERSION_CONFLICT', 'memberRepository', 'transition', club.id, first.membershipId, { action: 'CONFIRM', version: first.version, reason: 'Hoàn thành thử việc.' })
  await president.do('memberRepository', 'transition', club.id, second.membershipId, { action: 'REJECT', version: second.version, reason: 'Đợt này đã đủ người.' })

  const probation = await membershipOf(club, applicant)
  expect(probation.status).toBe('PROBATION')
  await president.do('memberRepository', 'transition', club.id, probation.membershipId, { action: 'CONFIRM', version: probation.version, reason: 'Hoàn thành thử việc.' })
  expect((await membershipOf(club, applicant)).status).toBe('ACTIVE')
  await declined.refused('NOT_A_MEMBER', 'clubRepository', 'getClub', club.id)
  await declined.do('memberRepository', 'requestToJoin', club.id, { introduction: 'Em xin gửi lại yêu cầu.' })

  await president.do('memberRepository', 'revokeInvitation', club.id, invitation.id, invitation.version)
  const revoked = await declined.do('memberRepository', 'invitationPreview', invitation.token).catch((error: Error) => error)
  expect(revoked instanceof Error || revoked.allowedActions.length === 0).toBe(true)
})

test('tạm nghỉ, quay lại, xin rời CLB, tồn đọng', async ({ browser }) => {
  const [president, worker, other] = await Promise.all([signIn(browser, 'tam.duong'), signIn(browser, 'kiet.ly'), signIn(browser, 'vy.hoang')])
  const club = await foundClub(president)
  const media = await president.do('orgRepository', 'createDepartment', club.id, { name: 'Truyền thông', description: 'Lo hình ảnh và bài đăng.' })
  await admit(club, [worker, other], media.id)

  let row = await membershipOf(club, worker)
  await president.do('memberRepository', 'transition', club.id, row.membershipId, { action: 'PUT_ON_LEAVE', version: row.version, reason: 'Bận thực tập.' })
  await worker.refused('FORBIDDEN', 'eventRepository', 'create', club.id, {
    name: 'Sự kiện khi đang nghỉ', description: '', startAt: new Date(Date.now() + 86_400_000).toISOString(), endAt: new Date(Date.now() + 90_000_000).toISOString(),
    format: 'OFFLINE', location: 'Hội trường', onlineUrl: null, capacity: null, registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
  })
  const mine = await worker.do('memberRepository', 'myMembership', club.id)
  await worker.do('memberRepository', 'transitionMine', club.id, { action: 'RETURN', version: mine.version })

  const now = new Date()
  const due = new Date(Date.now() + 2 * 86_400_000).toISOString()
  const task = await president.do('taskRepository', 'create', club.id, {
    title: 'Thiết kế áp phích', description: '', scopeType: 'CLUB', scopeId: club.id, ownerId: worker.id, collaboratorIds: [], startAt: now.toISOString(), dueAt: due, prerequisiteIds: [], priority: 'MEDIUM',
  })
  const leave = await worker.do('memberRepository', 'requestLeave', club.id, 'Em chuyển sang CLB khác.')
  expect(leave.leaveRequest?.status ?? 'PENDING').toBe('PENDING')
  const requests = await president.do('memberRepository', 'leaveRequests', club.id, {})
  const request = requests.content.find((item) => item.member.id === worker.id)
  if (!request) throw new Error('Thiếu đơn xin rời')
  expect(request.blockers).toEqual([])

  row = await membershipOf(club, worker)
  await president.do('memberRepository', 'transition', club.id, row.membershipId, { action: 'REMOVE', version: row.version, reason: 'Không còn tham gia.' })
  await worker.refused('NOT_A_MEMBER', 'taskRepository', 'listInClub', club.id, {})
  const backlog = await president.do('memberRepository', 'backlog', club.id, { status: 'OPEN' })
  const item = backlog.content.find((candidate) => candidate.kind === 'TASK')
  if (!item) throw new Error('Việc của người rời CLB không vào danh sách tồn đọng')
  await president.do('memberRepository', 'resolveBacklog', club.id, item.id, { action: 'REASSIGN', userId: other.id, version: item.version })
  expect((await president.do('taskRepository', 'get', club.id, task.id)).owner.id).toBe(other.id)
  const history = await worker.do('myReportRepository', 'clubHistory')
  expect(history.find((entry) => entry.clubId === club.id)).toMatchObject({ status: 'LEFT', departmentName: 'Truyền thông', leftOn: vnDay() })
})
