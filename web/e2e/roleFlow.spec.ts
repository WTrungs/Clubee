import { expect, test, type Page } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, openNavLink, snap, switchUser } from './helpers.ts'

async function assignFromProfile(page: Page, person: RegExp, dialogName: string, roleLabel: string) {
  await openNavLink(page, 'Thành viên')
  await page.getByRole('button', { name: person }).first().click()
  const sheet = page.getByRole('dialog', { name: dialogName })
  await sheet.getByRole('button', { name: 'Gán chức vụ' }).click()
  const assign = page.getByRole('dialog', { name: 'Gán chức vụ' })
  await assign.getByRole('combobox', { name: 'Role', exact: true }).selectOption({ label: roleLabel })
  await assign.getByRole('button', { name: 'Gán chức vụ' }).click()
  await expect(page.getByText(new RegExp(`^Đã gán .* cho ${dialogName}\\.$`))).toBeVisible()
  await page.keyboard.press('Escape')
}

test.describe('Phân quyền', () => {
  test('Chủ nhiệm tạo role Cố vấn cấp 4 từ nhóm quyền, gán ở hồ sơ thành viên, người được gán thấy quyền mới', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await openNavLink(page, 'Phân quyền')
    await expect(page.getByRole('heading', { name: 'Phân quyền', exact: true })).toBeVisible()
    await expect(page.getByText('Phó chủ nhiệm', { exact: true }).first()).toBeVisible()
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
    await openNavLink(page, 'Thành viên')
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
    await expect(page.getByRole('link', { name: 'Sửa role Thủ quỹ' })).toHaveCount(0)
    await page.getByRole('link', { name: 'Xem role Thủ quỹ' }).click()
    await expect(page.getByRole('heading', { name: 'Xem role Thủ quỹ' })).toBeVisible()
    await expect(page.getByText('Cấp của role không thấp hơn thẩm quyền của bạn nên bạn chỉ xem được role này (BR-ACL-04).')).toBeVisible()
    await expect(page.getByRole('textbox', { name: 'Tên role' })).toBeDisabled()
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
    await page.getByRole('button', { name: /^Thông báo/ }).click()
    await expect(page.getByRole('switch', { name: /^NOT-01(?!\d)/ })).toBeDisabled()
    await expect(page.getByText('Đây là role bạn đang giữ: chỉ được thêm quyền, không tắt quyền (BR-ACL-07).').first()).toBeVisible()

    await page.getByRole('button', { name: /^Thành viên/ }).click()
    await page.getByRole('switch', { name: /^MEM-02(?!\d)/ }).click()
    await expect(page.getByText('Thêm 1, bỏ 0 quyền')).toBeVisible()
    await snap(page, testInfo, 'ownRoleEditor')
    await page.getByRole('button', { name: 'Lưu role' }).click()
    await expect(page.getByText('Đã lưu role Thư ký.')).toBeVisible()
  })
})
