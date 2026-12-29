import type { Page } from '@playwright/test'
import { apiWrite, expect, test, type Club, type Member } from './realFixtures.ts'
import { detailPage, expectNoHorizontalScroll, openClubSettings, snap, switchUser } from './helpers.ts'

type Role = { id: string; name: string; level: number; scopeType: string; permissions: string[]; version: number }
type Term = { startOn: string; endOn: string }

async function createRole(page: Page, club: Club, name: string, scopeType: string, permissions: string[], level = 4): Promise<Role> {
  return apiWrite<Role>(page, `/clubs/${club.id}/roles`, { name, color: 'teal', level, scopeType, permissions, validFrom: null, validUntil: null })
}

async function currentTerm(page: Page, club: Club): Promise<Term> {
  const response = await page.request.get(`/api/v1/clubs/${club.id}`)
  expect(response.ok()).toBe(true)
  const detail = await response.json() as { currentTerm: Term | null }
  if (!detail.currentTerm) throw new Error('CLB kiểm thử chưa có nhiệm kỳ hiện hành')
  return detail.currentTerm
}

async function assignRole(page: Page, club: Club, member: Member, role: string, roleId: string | null, scopeId: string, startOn?: string): Promise<void> {
  const term = await currentTerm(page, club)
  await apiWrite(page, `/clubs/${club.id}/positions`, {
    userId: member.id, role, roleId, scopeId, startOn: startOn ?? term.startOn, endOn: term.endOn,
  })
}

test.describe('Chức vụ và quyền với API thật', () => {
  test('xem người giữ role Giám khảo theo đợt tuyển', async ({ page, club, member }) => {
    const now = Date.now()
    const recruitment = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/recruitments`, {
      name: 'Đợt tuyển phân quyền', description: 'Đợt tuyển kiểm thử.',
      opensAt: new Date(now + 7 * 86_400_000).toISOString(), closesAt: new Date(now + 14 * 86_400_000).toISOString(),
      quotas: [{ departmentId: member.departmentId, quota: 4 }], rounds: [{ name: 'Lọc hồ sơ' }],
      questions: [], judgeIds: [member.id], criteria: [], version: null,
    })
    await page.goto(`/clubs/${club.id}/roles`)
    const card = page.getByRole('listitem').filter({ has: page.getByRole('link', { name: 'Xem người giữ role Giám khảo', exact: true }) }).last()
    await expect(card).toContainText(/đợt tuyển/i)
    await card.getByRole('link', { name: 'Xem người giữ role Giám khảo', exact: true }).click()
    await expect(page.getByRole('button', { name: 'Bỏ lọc Role: Giám khảo' })).toBeVisible()
    await expect(page.getByText(member.fullName).first()).toBeVisible()
    await expect(page.getByText(/đến khi đợt tuyển đóng/).filter({ visible: true }).first()).toBeVisible()
    expect(recruitment.id).toBeTruthy()
    await expectNoHorizontalScroll(page)
  })

  test('sửa phạm vi và thời hạn, hủy xác nhận rồi lưu và mở lại', async ({ page, club }) => {
    await createRole(page, club, 'Cố vấn thời hạn', 'CLUB', ['MEM-01'])
    const from = new Date().toISOString().slice(0, 10)
    const until = new Date(Date.now() + 2 * 86_400_000).toISOString().slice(0, 10)
    await page.goto(`/clubs/${club.id}/roles`)
    await page.getByRole('link', { name: 'Sửa role Cố vấn thời hạn', exact: true }).click()
    await page.getByRole('combobox', { name: 'Phạm vi', exact: true }).selectOption('DEPARTMENT')
    await page.getByLabel('Hiệu lực từ ngày', { exact: true }).fill(from)
    await page.getByLabel('Hiệu lực đến hết ngày', { exact: true }).fill(until)
    await page.getByRole('button', { name: 'Lưu role', exact: true }).click()
    const confirm = page.getByRole('dialog', { name: 'Thay đổi thời hạn role?' })
    await expect(confirm).toContainText('vẫn được giữ nguyên')
    await confirm.getByRole('button', { name: 'Hủy bỏ', exact: true }).click()
    await expect(page.getByLabel('Hiệu lực đến hết ngày', { exact: true })).toHaveValue(until)
    await page.getByRole('button', { name: 'Lưu role', exact: true }).click()
    await confirm.getByRole('button', { name: 'Lưu thời hạn', exact: true }).click()
    await expect(page).toHaveURL(/\/roles\?tab=roles$/)
    await page.getByRole('link', { name: 'Sửa role Cố vấn thời hạn', exact: true }).click()
    await expect(page.getByRole('combobox', { name: 'Phạm vi', exact: true })).toHaveValue('DEPARTMENT')
    await expect(page.getByLabel('Hiệu lực từ ngày', { exact: true })).toHaveValue(from)
    await expect(page.getByLabel('Hiệu lực đến hết ngày', { exact: true })).toHaveValue(until)
    await expectNoHorizontalScroll(page)
  })

  test('lọc và phân trang chức vụ, thành viên chỉ xem phân công của mình', async ({ page, club, account, member, secondMember }) => {
    test.setTimeout(600_000)
    const role = await createRole(page, club, 'Cố vấn các ban', 'DEPARTMENT', ['MEM-01'])
    const term = await currentTerm(page, club)
    const futureStart = new Date(Date.now() + 2 * 86_400_000).toISOString().slice(0, 10)
    await assignRole(page, club, secondMember, 'CUSTOM', role.id, member.departmentId)
    for (let index = 0; index < 51; index += 1) {
      const department = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/departments`, {
        name: `Ban tra cứu ${index}`, description: 'Ban kiểm thử phân trang.',
      })
      await apiWrite(page, `/clubs/${club.id}/positions`, {
        userId: member.id, role: 'CUSTOM', roleId: role.id, scopeId: department.id,
        startOn: index === 50 ? futureStart : term.startOn, endOn: term.endOn,
      })
    }
    await page.goto(`/clubs/${club.id}/roles`)
    await page.getByRole('link', { name: 'Xem người giữ role Cố vấn các ban', exact: true }).click()
    await expect(page).toHaveURL(new RegExp(`roleId=${role.id}`))
    await expect(page.getByText('52 chức vụ', { exact: true })).toBeVisible()
    await page.getByRole('button', { name: 'Trang sau', exact: true }).click()
    await expect(page.getByRole('navigation', { name: 'Phân trang' })).toContainText('2 / 2')
    await expect(page.getByText('Sắp hiệu lực', { exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
    await page.getByRole('button', { name: 'Bỏ lọc Role: Cố vấn các ban' }).click()
    await expect(page).not.toHaveURL(/roleId=/)
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/roles`)
    await page.getByRole('tab', { name: 'Role', exact: true }).click()
    await page.getByRole('link', { name: 'Xem người giữ role Cố vấn các ban', exact: true }).click()
    await expect(page.getByText('Bạn chỉ được xem các chức vụ của mình trong role này.')).toBeVisible()
    await expect(page.getByText('51 chức vụ', { exact: true })).toBeVisible()
    await expect(page.getByText(secondMember.fullName, { exact: true })).toHaveCount(0)
    await page.getByRole('button', { name: 'Trang sau', exact: true }).click()
    await expect(page.getByRole('navigation', { name: 'Phân trang' })).toContainText('2 / 2')
    await expect(page.getByText('Sắp hiệu lực', { exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
  })

  test('thử lại danh sách người giữ role rỗng', async ({ page, club }) => {
    const role = await createRole(page, club, 'Chưa phân công', 'CLUB', [])
    await page.route((url) => url.pathname === `/api/v1/clubs/${club.id}/positions` && url.searchParams.get('roleId') === role.id, async (route) => {
      await route.fulfill({ status: 422, contentType: 'application/problem+json', body: JSON.stringify({ status: 422, code: 'ORG_DATA_INCONSISTENT', detail: 'Chưa tải được danh sách.' }) })
    }, { times: 1 })
    await page.goto(`/clubs/${club.id}/roles`)
    await page.getByRole('link', { name: 'Xem người giữ role Chưa phân công', exact: true }).click()
    await expect(page.getByText('Chưa tải được danh sách.', { exact: true })).toBeVisible()
    await page.getByRole('button', { name: 'Thử lại', exact: true }).click()
    await expect(page.getByText('Không có chức vụ phù hợp', { exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
  })

  test('lỗi tải nhóm có thể thử lại mà giữ bản nháp', async ({ page, club }) => {
    await page.route(`**/api/v1/clubs/${club.id}/permission-groups`, async (route) => {
      await route.fulfill({ status: 403, contentType: 'application/problem+json', body: JSON.stringify({ status: 403, code: 'FORBIDDEN', detail: 'Nhóm tạm thời không khả dụng.' }) })
    }, { times: 1 })
    await page.goto(`/clubs/${club.id}/roles/new`)
    const groups = page.getByRole('region', { name: 'Nhóm quyền', exact: true })
    await expect(groups.getByRole('alert')).toContainText('Chưa tải được nhóm quyền')
    await page.getByRole('textbox', { name: 'Tên role' }).fill('Bản nháp giữ nguyên')
    const members = page.getByRole('checkbox', { name: 'Bật tất cả quyền Thành viên' })
    await members.click()
    await groups.getByRole('button', { name: 'Thử lại' }).click()
    await expect(groups.getByRole('alert')).toHaveCount(0)
    await expect(page.getByRole('textbox', { name: 'Tên role' })).toHaveValue('Bản nháp giữ nguyên')
    await expect(members).toHaveAttribute('aria-checked', 'true')
    await expectNoHorizontalScroll(page)
  })

  test('nhóm quyền chồng nhau, xác nhận tắt và lưu role độc lập với nhóm', async ({ page, club }, testInfo) => {
    await apiWrite(page, `/clubs/${club.id}/permission-groups`, { name: 'Gói nền', permissions: ['FIN-15'] })
    await apiWrite(page, `/clubs/${club.id}/permission-groups`, { name: 'Gói duyệt', permissions: ['FIN-04', 'FIN-15', 'MEM-01'] })
    await page.goto(`/clubs/${club.id}/roles/new`)
    await page.getByRole('textbox', { name: 'Tên role' }).fill('Điều phối quyền')
    const base = page.getByRole('checkbox', { name: 'Nhóm quyền Gói nền', exact: true })
    const approval = page.getByRole('checkbox', { name: 'Nhóm quyền Gói duyệt', exact: true })
    await approval.click()
    await expect(base).toHaveAttribute('aria-checked', 'true')
    await base.click()
    const confirm = page.getByRole('dialog', { name: 'Tắt nhóm quyền?' })
    await expect(confirm.getByRole('listitem')).toHaveCount(2)
    await expect(confirm.getByText(/^FIN-04 /)).toBeVisible()
    await confirm.getByRole('button', { name: 'Hủy bỏ', exact: true }).click()
    await expect(base).toHaveAttribute('aria-checked', 'true')
    await base.click()
    await confirm.getByRole('button', { name: 'Tắt các quyền này' }).click()
    await expect(base).toHaveAttribute('aria-checked', 'false')
    await expect(approval).toHaveAttribute('aria-checked', 'mixed')
    await snap(page, testInfo, 'realOverlappingPermissionGroups')
    await approval.click()
    await page.getByRole('button', { name: 'Tạo role', exact: true }).click()
    await page.getByRole('tab', { name: 'Nhóm quyền' }).click()
    await page.getByRole('button', { name: 'Xóa nhóm quyền Gói duyệt', exact: true }).click()
    await page.getByRole('dialog', { name: 'Xóa nhóm quyền Gói duyệt?' }).getByRole('button', { name: 'Xóa nhóm quyền', exact: true }).click()
    await expect(page.getByRole('button', { name: 'Xóa nhóm quyền Gói duyệt', exact: true })).toHaveCount(0)
    await page.getByRole('tab', { name: 'Role', exact: true }).click()
    await page.getByRole('link', { name: 'Sửa role Điều phối quyền', exact: true }).click()
    await expect(approval).toHaveCount(0)
    await expect(base).toHaveAttribute('aria-checked', 'true')
    await expect(page.getByText('Đang bật 3', { exact: true })).toBeVisible()
  })

  test('tạo role từ nhóm, gán ở hồ sơ và xem quyền hiệu lực', async ({ page, club, account, member }, testInfo) => {
    await apiWrite(page, `/clubs/${club.id}/permission-groups`, { name: 'Quản lý thành viên', permissions: ['MEM-01'] })
    await page.goto(`/clubs/${club.id}/roles`)
    await expect(page.getByRole('list', { name: 'Role theo cấp' }).getByRole('listitem', { name: 'Cấp 1' })).toContainText('Chủ nhiệm')
    await expect(page.getByText('Bạn sửa được role từ cấp 2 trở xuống')).toBeVisible()
    await page.getByRole('tab', { name: 'Nhóm quyền' }).click()
    await page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: 'Quản lý thành viên' }) }).getByRole('link', { name: 'Tạo role từ nhóm' }).click()
    await page.getByRole('textbox', { name: 'Tên role' }).fill('Cố vấn')
    await page.getByRole('combobox', { name: 'Cấp' }).selectOption('4')
    await page.getByRole('radio', { name: 'Xanh ngọc' }).click()
    await snap(page, testInfo, 'realRoleEditor')
    await page.getByRole('button', { name: 'Tạo role', exact: true }).click()
    await expect(page.getByText('Đã tạo role Cố vấn.')).toBeVisible()
    await page.goto(`/clubs/${club.id}/members`)
    await page.getByRole('button', { name: new RegExp(member.fullName) }).click()
    const detail = await detailPage(page, member.fullName)
    await detail.getByRole('button', { name: 'Gán chức vụ' }).click()
    const assign = page.getByRole('dialog', { name: 'Gán chức vụ' })
    await assign.getByRole('combobox', { name: 'Role', exact: true }).selectOption({ label: 'Cố vấn - cấp 4' })
    await assign.getByRole('button', { name: 'Gán chức vụ' }).click()
    await expect(page.getByText(`Đã gán Cố vấn cho ${member.fullName}.`)).toBeVisible()
    await switchUser(page, account.fullName, member.email, member.password)
    await openClubSettings(page, member.fullName, club.id)
    await page.getByRole('link', { name: 'Xem quyền của tôi' }).click()
    await expect(page.getByRole('region', { name: 'Role đang giữ' }).getByText('Cố vấn')).toBeVisible()
    await expect(page.getByRole('region', { name: 'Quyền hiệu lực' }).getByText('Xem MSSV')).toBeVisible()
    await expectNoHorizontalScroll(page)
  })

  test('phó chủ nhiệm chỉ xem role cùng cấp', async ({ page, club, account, member }) => {
    await assignRole(page, club, member, 'VICE_PRESIDENT', null, club.id)
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/roles`)
    await expect(page.getByText('Bạn sửa được role từ cấp 3 trở xuống')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Sửa role Thủ quỹ' })).toHaveCount(0)
    await page.getByRole('link', { name: 'Xem role Thủ quỹ' }).click()
    await expect(page.getByRole('textbox', { name: 'Tên role' })).toBeDisabled()
    await expect(page.getByRole('button', { name: 'Lưu role' })).toHaveCount(0)
    for (const checkbox of await page.getByRole('region', { name: 'Nhóm quyền', exact: true }).getByRole('checkbox').all()) await expect(checkbox).toBeDisabled()
    await expectNoHorizontalScroll(page)
  })

  test('không tắt quyền của role đang giữ nhưng vẫn thêm được quyền', async ({ page, club, account, member }, testInfo) => {
    const role = await createRole(page, club, 'Thư ký kiểm thử', 'CLUB', ['MEM-01'])
    await assignRole(page, club, member, 'VICE_PRESIDENT', null, club.id)
    await assignRole(page, club, member, 'CUSTOM', role.id, club.id)
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}/roles`)
    await page.getByRole('link', { name: 'Sửa role Thư ký kiểm thử' }).click()
    await expect(page.getByRole('combobox', { name: 'Cấp' })).toBeDisabled()
    await expect(page.getByText(/Đây là role bạn đang giữ: chỉ được thêm quyền/)).toBeVisible()
    const members = page.getByRole('button', { name: /^Thành viên/ })
    if (await members.getAttribute('aria-expanded') !== 'true') await members.click()
    await expect(page.getByRole('switch', { name: /^MEM-01(?!\d)/ })).toBeDisabled()
    await page.getByRole('switch', { name: /^MEM-02(?!\d)/ }).click()
    await expect(page.getByText('Thêm 1, bỏ 0 quyền')).toBeVisible()
    await snap(page, testInfo, 'realOwnRoleEditor')
    await page.getByRole('button', { name: 'Lưu role' }).click()
    await expect(page.getByText('Đã lưu role Thư ký kiểm thử.')).toBeVisible()
  })
})
