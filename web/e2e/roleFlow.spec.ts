import { expect, test, type Page } from '@playwright/test'
import { detailPage, expectNoHorizontalScroll, loginAs, openClubSettings, openNavLink, snap, switchUser } from './helpers.ts'

async function seedRoleHolders(page: Page) {
  await page.evaluate(async () => {
    const dbPath = '/src/api/mocks/db.ts'
    const permissionsPath = '/src/api/mocks/mockPermissions.ts'
    const timePath = '/src/api/mocks/mockTime.ts'
    const { db }: typeof import('../src/api/mocks/db.ts') = await import(dbPath)
    const { grantPosition }: typeof import('../src/api/mocks/mockPermissions.ts') = await import(permissionsPath)
    const { vnDate }: typeof import('../src/api/mocks/mockTime.ts') = await import(timePath)
    const source = db.roles.find((role) => role.id === 'role-c-guitar-secretary')!
    db.roles.push({ ...source, id: 'role-holder-lookup', name: 'Cố vấn các ban', scopeType: 'DEPARTMENT', permissions: ['MEM-01'] })
    db.roles.push({ ...source, id: 'role-holder-empty', name: 'Chưa phân công', permissions: [] })
    const department = db.departments.find((item) => item.clubId === 'c-guitar' && item.status === 'ACTIVE')!
    for (let index = 0; index < 53; index++) {
      const id = `d-holder-${index}`
      db.departments.push({ ...department, id, name: `Ban kiểm thử ${String(index).padStart(2, '0')}` })
      grantPosition({ userId: index === 0 ? 'u-long' : 'u-ha', clubId: 'c-guitar', role: 'CUSTOM', roleId: 'role-holder-lookup', scopeId: id, assignedBy: 'u-anh', startOn: vnDate(index === 52 ? 2 : 0) })
    }
  })
}

async function assignFromProfile(page: Page, person: RegExp, dialogName: string, roleLabel: string) {
  await openNavLink(page, 'Thành viên')
  await page.getByRole('button', { name: person }).first().click()
  const detail = await detailPage(page, dialogName)
  await detail.getByRole('button', { name: 'Gán chức vụ' }).click()
  const assign = page.getByRole('dialog', { name: 'Gán chức vụ' })
  await assign.getByRole('combobox', { name: 'Role', exact: true }).selectOption({ label: roleLabel })
  await assign.getByRole('button', { name: 'Gán chức vụ' }).click()
  await expect(page.getByText(new RegExp(`^Đã gán .* cho ${dialogName}\\.$`))).toBeVisible()
}

test.describe('Phân quyền', () => {
  test('xem người giữ role Giám khảo theo đợt tuyển', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await openNavLink(page, 'Phân quyền')
    const card = page.getByRole('listitem').filter({ has: page.getByRole('link', { name: 'Xem người giữ role Giám khảo', exact: true }) }).last()
    await expect(card).toContainText(/đợt tuyển/i)
    await card.getByRole('link', { name: 'Xem người giữ role Giám khảo', exact: true }).click()
    await expect(page.getByRole('button', { name: 'Bỏ lọc Role: Giám khảo' })).toBeVisible()
    await expect(page.getByText(/đến khi đợt tuyển đóng/).filter({ visible: true }).first()).toBeVisible()
    await expectNoHorizontalScroll(page)
  })

  test('sửa phạm vi và thời hạn role, xác nhận tác động và giữ dữ liệu khi mở lại', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await expect(page.getByRole('main')).toBeVisible()
    const dates = await page.evaluate(async () => {
      const dbPath = '/src/api/mocks/db.ts'
      const timePath = '/src/api/mocks/mockTime.ts'
      const { db }: typeof import('../src/api/mocks/db.ts') = await import(dbPath)
      const { vnDate }: typeof import('../src/api/mocks/mockTime.ts') = await import(timePath)
      const source = db.roles.find((role) => role.id === 'role-c-guitar-secretary')!
      db.roles.push({ ...source, id: 'role-period-editor', name: 'Cố vấn thời hạn', level: 3, permissions: ['MEM-01'], validFrom: null, validUntil: null })
      return { from: vnDate(0), until: vnDate(2) }
    })
    await openNavLink(page, 'Phân quyền')
    await page.getByRole('link', { name: 'Sửa role Cố vấn thời hạn', exact: true }).click()
    await page.getByRole('combobox', { name: 'Phạm vi', exact: true }).selectOption('DEPARTMENT')
    await page.getByLabel('Hiệu lực từ ngày', { exact: true }).fill(dates.from)
    await page.getByLabel('Hiệu lực đến hết ngày', { exact: true }).fill(dates.until)
    await page.getByRole('button', { name: 'Lưu role', exact: true }).click()
    const dialog = page.getByRole('dialog', { name: 'Thay đổi thời hạn role?' })
    await expect(dialog).toContainText('vẫn được giữ nguyên')
    await dialog.getByRole('button', { name: 'Hủy bỏ', exact: true }).click()
    await expect(page.getByLabel('Hiệu lực đến hết ngày', { exact: true })).toHaveValue(dates.until)
    await page.getByRole('button', { name: 'Lưu role', exact: true }).click()
    await dialog.getByRole('button', { name: 'Lưu thời hạn', exact: true }).click()
    await expect(page).toHaveURL(/\/roles\?tab=roles$/)
    await page.getByRole('link', { name: 'Sửa role Cố vấn thời hạn', exact: true }).click()
    await expect(page.getByRole('combobox', { name: 'Phạm vi', exact: true })).toHaveValue('DEPARTMENT')
    await expect(page.getByLabel('Hiệu lực từ ngày', { exact: true })).toHaveValue(dates.from)
    await expect(page.getByLabel('Hiệu lực đến hết ngày', { exact: true })).toHaveValue(dates.until)
    await expectNoHorizontalScroll(page)
  })

  test('mở người giữ role, phân trang theo chức vụ và thử lại role rỗng', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await expect(page.getByRole('main')).toBeVisible()
    await seedRoleHolders(page)
    await openNavLink(page, 'Phân quyền')
    const card = page.getByRole('listitem').filter({ has: page.getByRole('link', { name: 'Xem người giữ role Cố vấn các ban', exact: true }) }).last()
    await expect(card).toContainText('2 người giữ')
    await card.getByRole('link', { name: 'Xem người giữ role Cố vấn các ban', exact: true }).click()
    await expect(page).toHaveURL(/tab=positions&roleId=role-holder-lookup/)
    await expect(page.getByText('53 chức vụ', { exact: true })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Bỏ lọc Role: Cố vấn các ban' })).toBeVisible()
    await page.getByRole('button', { name: 'Trang sau', exact: true }).click()
    await expect(page.getByRole('navigation', { name: 'Phân trang' })).toContainText('2 / 2')
    await expect(page.getByText('Sắp hiệu lực', { exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
    await page.getByRole('button', { name: 'Bỏ lọc Role: Cố vấn các ban' }).click()
    await expect(page).not.toHaveURL(/roleId=/)
    await expect(page.getByRole('navigation', { name: 'Phân trang' })).toContainText('1 / 2')
    await openNavLink(page, 'Phân quyền')
    await page.evaluate(() => {
      const original = window.fetch.bind(window)
      let failed = false
      window.fetch = async (input, init) => {
        const url = new URL(input instanceof Request ? input.url : String(input), window.location.href)
        if (url.pathname.endsWith('/positions') && url.searchParams.get('roleId') === 'role-holder-empty' && !failed) {
          failed = true
          return Response.json({ status: 422, code: 'ORG_DATA_INCONSISTENT', detail: 'Chưa tải được danh sách.' }, { status: 422 })
        }
        return original(input, init)
      }
    })
    await page.getByRole('link', { name: 'Xem người giữ role Chưa phân công', exact: true }).click()
    await expect(page.getByText('Chưa tải được danh sách.', { exact: true })).toBeVisible()
    await page.getByRole('button', { name: 'Thử lại', exact: true }).click()
    await expect(page.getByText('Không có chức vụ phù hợp', { exact: true })).toBeVisible()
    await expect(page.getByText('53 chức vụ', { exact: true })).toHaveCount(0)
    await expectNoHorizontalScroll(page)
  })

  test('thành viên chỉ thấy chức vụ của mình khi xem người giữ role', async ({ page }) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/clubs/c-guitar')
    await expect(page.getByRole('main')).toBeVisible()
    await seedRoleHolders(page)
    await openClubSettings(page, 'Lê Thu Hà')
    await page.getByRole('link', { name: 'Xem quyền của tôi' }).click()
    await page.getByRole('tab', { name: 'Role', exact: true }).click()
    await page.getByRole('link', { name: 'Xem người giữ role Cố vấn các ban', exact: true }).click()
    await expect(page.getByText('52 chức vụ', { exact: true })).toBeVisible()
    await expect(page.getByText('Bạn chỉ được xem các chức vụ của mình trong role này.')).toBeVisible()
    await expect(page.getByText('Bùi Đức Long', { exact: true })).toHaveCount(0)
    await page.getByRole('button', { name: 'Trang sau', exact: true }).click()
    await expect(page.getByText('Sắp hiệu lực', { exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
  })

  test('lỗi tải nhóm có thể thử lại mà không mất bản nháp', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await expect(page.getByRole('button', { name: 'Mở menu' }).or(page.getByRole('navigation', { name: 'Điều hướng chính' })).first()).toBeVisible()
    await page.evaluate(() => {
      const original = window.fetch.bind(window)
      let failed = false
      window.fetch = async (input, init) => {
        const url = new URL(input instanceof Request ? input.url : String(input), window.location.href)
        if (url.pathname === '/api/v1/clubs/c-guitar/permission-groups' && !failed) {
          failed = true
          return Response.json({ status: 403, code: 'FORBIDDEN', detail: 'Nhóm tạm thời không khả dụng.' }, { status: 403 })
        }
        return original(input, init)
      }
      window.history.pushState({}, '', '/clubs/c-guitar/roles/new')
      window.dispatchEvent(new PopStateEvent('popstate'))
    })
    const groups = page.getByRole('region', { name: 'Nhóm quyền', exact: true })
    await expect(groups.getByRole('alert')).toContainText('Chưa tải được nhóm quyền')
    await page.getByRole('textbox', { name: 'Tên role' }).fill('Bản nháp giữ nguyên')
    const members = page.getByRole('checkbox', { name: 'Bật tất cả quyền Thành viên' })
    await members.click()
    await groups.getByRole('button', { name: 'Thử lại' }).click()
    await expect(groups.getByRole('alert')).toHaveCount(0)
    await expect(groups.getByRole('checkbox').first()).toBeVisible()
    await expect(page.getByRole('textbox', { name: 'Tên role' })).toHaveValue('Bản nháp giữ nguyên')
    await expect(members).toHaveAttribute('aria-checked', 'true')
    await expectNoHorizontalScroll(page)
  })

  test('nhóm chồng quyền phản ánh quyền nhỏ, xác nhận đầy đủ và lưu độc lập với nhóm', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/roles?tab=groups')
    await page.getByRole('tab', { name: 'Nhóm quyền' }).click()
    for (const [name, codes] of [
      ['Gói nền', ['FIN-15']],
      ['Gói duyệt', ['FIN-04', 'FIN-15', 'MEM-01']],
    ] as const) {
      await page.getByRole('button', { name: 'Tạo nhóm quyền', exact: true }).click()
      const form = page.getByRole('dialog', { name: 'Tạo nhóm quyền', exact: true })
      await form.getByRole('textbox', { name: 'Tên nhóm quyền' }).fill(name)
      for (const code of codes) await form.getByRole('switch', { name: new RegExp(`^${code}(?!\\d)`) }).click()
      await form.getByRole('button', { name: 'Tạo nhóm quyền', exact: true }).click()
      await expect(form).not.toBeVisible()
    }
    await page.getByRole('link', { name: 'Tạo role', exact: true }).click()
    await page.getByRole('textbox', { name: 'Tên role' }).fill('Điều phối quyền')
    const base = page.getByRole('checkbox', { name: 'Nhóm quyền Gói nền', exact: true })
    const approval = page.getByRole('checkbox', { name: 'Nhóm quyền Gói duyệt', exact: true })
    await expect(base).toHaveAttribute('aria-checked', 'false')
    await approval.click()
    await expect(base).toHaveAttribute('aria-checked', 'true')
    await expect(approval).toHaveAttribute('aria-checked', 'true')
    await base.click()
    const confirm = page.getByRole('dialog', { name: 'Tắt nhóm quyền?', exact: true })
    await expect(confirm.getByRole('listitem')).toHaveCount(2)
    await expect(confirm.getByText(/^FIN-04 /)).toBeVisible()
    await expect(confirm.getByText(/^FIN-15 /)).toBeVisible()
    await expectNoHorizontalScroll(page)
    await confirm.getByRole('button', { name: 'Hủy bỏ', exact: true }).click()
    await expect(base).toHaveAttribute('aria-checked', 'true')
    await base.click()
    await confirm.getByRole('button', { name: 'Tắt các quyền này' }).click()
    await expect(base).toHaveAttribute('aria-checked', 'false')
    await expect(approval).toHaveAttribute('aria-checked', 'mixed')
    await snap(page, testInfo, 'overlappingPermissionGroups')
    await expectNoHorizontalScroll(page)
    await approval.click()
    await page.getByRole('button', { name: 'Tạo role', exact: true }).click()
    await page.getByRole('link', { name: 'Sửa role Điều phối quyền', exact: true }).click()
    await expect(approval).toHaveAttribute('aria-checked', 'true')
    await expect(base).toHaveAttribute('aria-checked', 'true')
    await openNavLink(page, 'Phân quyền')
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

  test('Chủ nhiệm tạo role Cố vấn cấp 4 từ nhóm quyền, gán ở hồ sơ thành viên, người được gán thấy quyền mới', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await openNavLink(page, 'Phân quyền')
    await expect(page.getByRole('heading', { name: 'Phân quyền', exact: true })).toBeVisible()
    await expect(page.getByText('Phó chủ nhiệm', { exact: true }).first()).toBeVisible()
    const tiers = page.getByRole('list', { name: 'Role theo cấp' })
    const second = tiers.getByRole('listitem', { name: 'Cấp 2' })
    await expect(second.getByText('Phó chủ nhiệm', { exact: true })).toBeVisible()
    await expect(second.getByText('Thủ quỹ', { exact: true })).toBeVisible()
    await expect(tiers.getByRole('listitem', { name: 'Cấp 1' }).getByText('Chủ nhiệm', { exact: true })).toBeVisible()
    await expect(page.getByText('Bạn sửa được role từ cấp 2 trở xuống')).toBeVisible()
    await snap(page, testInfo, 'rolesList')
    await expectNoHorizontalScroll(page)

    await page.getByRole('tab', { name: 'Nhóm quyền' }).click()
    const group = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: 'Quản lý thành viên' }) })
    await group.getByRole('link', { name: 'Tạo role từ nhóm' }).click()
    await expect(page.getByRole('heading', { name: 'Tạo role' })).toBeVisible()
    await page.getByRole('textbox', { name: 'Tên role' }).fill('Cố vấn')
    await page.getByRole('combobox', { name: 'Cấp' }).selectOption({ label: 'Cấp 4' })
    await page.getByRole('radio', { name: 'Xanh ngọc' }).click()
    await expect(page.getByRole('checkbox', { name: 'Bật tất cả quyền Thành viên' })).toHaveAttribute('aria-checked', 'mixed')
    await snap(page, testInfo, 'roleEditor')
    await expectNoHorizontalScroll(page)
    await page.getByRole('button', { name: 'Tạo role' }).click()
    await expect(page.getByText('Đã tạo role Cố vấn.')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Sửa role Cố vấn' })).toBeVisible()

    await assignFromProfile(page, /Bùi Đức Long/, 'Bùi Đức Long', 'Cố vấn - cấp 4')

    await switchUser(page, 'Nguyễn Minh Anh', 'long.bui@demo.test')
    await openClubSettings(page, 'Bùi Đức Long')
    await page.getByRole('link', { name: 'Xem quyền của tôi' }).click()
    await expect(page.getByRole('tab', { name: 'Quyền của tôi' })).toHaveAttribute('aria-selected', 'true')
    const held = page.getByRole('region', { name: 'Role đang giữ' })
    await expect(held.getByText('Cố vấn')).toBeVisible()
    await expect(page.getByText('Sửa thông tin thành viên')).toBeVisible()
    await snap(page, testInfo, 'myPermissions')
    await expectNoHorizontalScroll(page)
  })

  test('Phó chủ nhiệm chỉ xem được role cấp 2, không sửa', async ({ page }) => {
    await loginAs(page, 'huy.pham@demo.test')
    await page.goto('/clubs/c-guitar/roles')
    await expect(page.getByText('Bạn sửa được role từ cấp 3 trở xuống')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Sửa role Thủ quỹ' })).toHaveCount(0)
    await page.getByRole('link', { name: 'Xem role Thủ quỹ' }).click()
    await expect(page.getByRole('heading', { name: 'Xem role Thủ quỹ' })).toBeVisible()
    await expect(page.getByText('Cấp của role không thấp hơn thẩm quyền của bạn nên bạn chỉ xem được role này (BR-ACL-04).')).toBeVisible()
    await expect(page.getByRole('textbox', { name: 'Tên role' })).toBeDisabled()
    const groupCheckboxes = page.getByRole('region', { name: 'Nhóm quyền', exact: true }).getByRole('checkbox')
    await expect(groupCheckboxes).toHaveCount(3)
    for (const checkbox of await groupCheckboxes.all()) await expect(checkbox).toBeDisabled()
    await expect(page.getByRole('button', { name: 'Lưu role' })).toHaveCount(0)
    await expect(page.getByRole('link', { name: 'Sửa role Trưởng ban' })).toHaveCount(0)
    await page.goto('/clubs/c-guitar/roles')
    await expect(page.getByRole('link', { name: 'Sửa role Trưởng ban' })).toBeVisible()
  })

  test('không tự tắt được quyền của role mình đang giữ, vẫn thêm được quyền', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await assignFromProfile(page, /Phạm Gia Huy/, 'Phạm Gia Huy', 'Thư ký - cấp 4')

    await switchUser(page, 'Nguyễn Minh Anh', 'huy.pham@demo.test')
    await openNavLink(page, 'Phân quyền')
    await page.getByRole('link', { name: 'Sửa role Thư ký' }).click()
    await expect(page.getByText('Đây là role bạn đang giữ: chỉ được thêm quyền, không tắt quyền đang có và không đổi cấp (BR-ACL-07).')).toBeVisible()
    await expect(page.getByRole('combobox', { name: 'Cấp' })).toBeDisabled()
    const mediaGroup = page.getByRole('checkbox', { name: 'Nhóm quyền Truyền thông', exact: true })
    await expect(mediaGroup).toHaveAttribute('aria-checked', 'mixed')
    await mediaGroup.click()
    await expect(mediaGroup).toHaveAttribute('aria-checked', 'true')
    await expect(mediaGroup).toBeDisabled()
    await page.getByRole('button', { name: /^Thông báo/ }).click()
    await expect(page.getByRole('switch', { name: /^NOT-01(?!\d)/ })).toBeDisabled()
    await expect(page.getByText('Đây là role bạn đang giữ: chỉ được thêm quyền, không tắt quyền (BR-ACL-07).').first()).toBeVisible()

    await page.getByRole('button', { name: /^Thành viên/ }).click()
    await page.getByRole('switch', { name: /^MEM-02(?!\d)/ }).click()
    await expect(page.getByText('Thêm 2, bỏ 0 quyền')).toBeVisible()
    await snap(page, testInfo, 'ownRoleEditor')
    await page.getByRole('button', { name: 'Lưu role' }).click()
    await expect(page.getByText('Đã lưu role Thư ký.')).toBeVisible()
  })
})
