import { expect, newAccount, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, snap } from './helpers.ts'

test.describe('Đăng ký tài khoản', () => {
  test('đăng ký có MSSV, khoa, lớp chọn từ danh sách; MSSV đã có tài khoản bị chặn', async ({ page, account }, testInfo) => {
    const candidate = newAccount()
    await page.goto('/register')
    await page.getByRole('textbox', { name: 'Họ và tên' }).fill('Nguyễn Văn Thử')
    await page.getByRole('textbox', { name: 'Email' }).fill(candidate.email)
    await page.getByRole('textbox', { name: 'MSSV' }).fill(account.studentId)
    const klass = page.getByRole('combobox', { name: 'Lớp' })
    await expect(klass).toBeDisabled()
    await page.getByRole('combobox', { name: 'Khoa' }).selectOption({ label: 'Công nghệ phần mềm' })
    await klass.selectOption('KTPM2024.1')
    const password = `Aa1!${crypto.randomUUID()}`
    await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
    await page.getByRole('textbox', { name: 'Nhập lại mật khẩu' }).fill(password)
    await page.getByRole('button', { name: 'Đăng ký' }).click()
    await expect(page.getByText('MSSV đã có tài khoản.')).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'registerStudentIdTaken')

    await page.getByRole('textbox', { name: 'MSSV' }).fill(candidate.studentId)
    await page.getByRole('button', { name: 'Đăng ký' }).click()
    await expect(page.getByRole('heading', { name: 'Kiểm tra hộp thư của bạn' })).toBeVisible()
  })
})
