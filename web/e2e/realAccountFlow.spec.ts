import { expect, mailLink, test } from './realFixtures.ts'
import { loginAs, snap } from './helpers.ts'

test('đăng ký với MSSV đã thuộc tài khoản khác bị từ chối', async ({ page, account }) => {
  await page.goto('/register')
  await page.getByRole('textbox', { name: 'Họ và tên' }).fill('Bạn Đăng Ký')
  await page.getByRole('textbox', { name: 'Email' }).fill(`e2e.${crypto.randomUUID()}@demo.test`)
  await page.getByRole('textbox', { name: 'MSSV' }).fill(account.studentId)
  const klass = page.getByRole('combobox', { name: 'Lớp' })
  await expect(klass).toBeDisabled()
  await page.getByRole('combobox', { name: 'Khoa' }).selectOption({ label: 'Công nghệ phần mềm' })
  await klass.selectOption('KTPM2024.1')
  const password = `E2e-${crypto.randomUUID()}!`
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
  await page.getByRole('textbox', { name: 'Nhập lại mật khẩu' }).fill(password)
  await page.getByRole('button', { name: 'Đăng ký' }).click()
  await expect(page.getByText('MSSV đã có tài khoản.')).toBeVisible()
})

test('liên kết xác thực email không hợp lệ bị từ chối', async ({ page }) => {
  await page.goto('/verify-email?token=khong-co')
  await page.getByRole('button', { name: 'Xác thực email' }).click()
  await expect(page.getByRole('heading', { name: 'Liên kết không đúng' })).toBeVisible()
})

test('liên kết đặt lại mật khẩu không hợp lệ bị từ chối', async ({ page }) => {
  await page.goto('/reset-password?token=khong-co')
  await expect(page.getByRole('heading', { name: 'Liên kết không đúng' })).toBeVisible()
})

test('liên kết đặt lại mật khẩu quá 30 phút không dùng được', async ({ browser, baseURL, page }, testInfo) => {
  const context = await browser.newContext({ baseURL })
  let accountId: string
  try {
    const owner = await context.newPage()
    await loginAs(owner, 'anh.nguyen@demo.test')
    const response = await owner.request.get('/api/v1/me')
    expect(response.ok()).toBe(true)
    accountId = (await response.json() as { id: string }).id
  } finally {
    await context.close()
  }
  await page.goto(`/reset-password?token=${accountId}`)
  await expect(page.getByRole('heading', { name: 'Liên kết đã hết hạn' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Đặt mật khẩu' })).toHaveCount(0)
  await snap(page, testInfo, 'resetPasswordExpired')
  await page.getByRole('link', { name: 'Gửi lại liên kết' }).click()
  await expect(page.getByRole('heading', { name: 'Quên mật khẩu' })).toBeVisible()
})

test('khách tìm và xem CLB từ seed server', async ({ page }) => {
  await page.goto('/explore')
  await expect(page.getByRole('heading', { name: 'Danh sách CLB', level: 1 })).toBeVisible()
  await page.getByRole('searchbox', { name: 'Tìm CLB theo tên' }).fill('CLB Guitar Sinh viên')
  const list = page.getByRole('list', { name: 'Danh sách CLB' })
  await list.getByRole('link', { name: /CLB Guitar Sinh viên/ }).click()
  await expect(page.getByRole('heading', { name: 'CLB Guitar Sinh viên', level: 1 })).toBeVisible()
  await expect(page.getByRole('list', { name: 'Liên hệ công khai' })).toContainText('guitar.gsv@demo.test')
})

test('tài khoản mới tạo CLB riêng với API thật', async ({ page, account }) => {
  await page.goto('/login')
  await page.getByRole('textbox', { name: 'Email' }).fill(account.email)
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Đăng nhập' }).click()
  await page.waitForURL('**/clubs')
  const name = `CLB Kiểm thử ${crypto.randomUUID().slice(0, 8)}`
  await page.getByRole('button', { name: 'Tạo CLB' }).click()
  const sheet = page.getByRole('dialog', { name: 'Tạo CLB' })
  await sheet.getByRole('textbox', { name: 'Tên CLB' }).fill(name)
  await sheet.getByRole('textbox', { name: 'Tên viết tắt' }).fill(`E${crypto.randomUUID().slice(0, 7)}`)
  await sheet.getByRole('combobox', { name: 'Lĩnh vực' }).selectOption('Nghệ thuật')
  await sheet.getByRole('textbox', { name: 'Mô tả' }).fill('Câu lạc bộ dành cho kiểm thử tự động.')
  await sheet.getByRole('button', { name: 'Tạo CLB' }).click()
  await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Quản lý CLB' })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Quản lý CLB' })).toBeVisible()
})

test('đặt lại mật khẩu bằng thư gửi đến tài khoản riêng', async ({ page, playwright, account }, testInfo) => {
  await page.goto('/forgot-password')
  await page.getByRole('textbox', { name: 'Email' }).fill(account.email)
  await page.getByRole('button', { name: 'Gửi liên kết' }).click()
  await expect(page.getByRole('heading', { name: 'Đã gửi hướng dẫn' })).toBeVisible()
  await expect(page.getByText('hết hạn sau 30 phút')).toBeVisible()
  await snap(page, testInfo, 'forgotPasswordSent')
  await page.goto(await mailLink(playwright, account.email, 'reset-password'))
  await expect(page.getByRole('heading', { name: 'Đặt mật khẩu mới' })).toBeVisible()
  await expect(page.getByText('e2***@demo.test')).toBeVisible()
  const password = `Moi-${crypto.randomUUID()}!`
  await page.getByRole('textbox', { name: 'Mật khẩu mới', exact: true }).fill(password)
  await page.getByRole('textbox', { name: 'Nhập lại mật khẩu mới' }).fill(password)
  await snap(page, testInfo, 'resetPassword')
  await page.getByRole('button', { name: 'Đặt mật khẩu' }).click()
  await expect(page.getByRole('heading', { name: 'Đã đặt mật khẩu mới' })).toBeVisible()
  await snap(page, testInfo, 'resetPasswordDone')
  await page.getByRole('link', { name: 'Đăng nhập', exact: true }).click()
  await page.getByRole('textbox', { name: 'Email' }).fill(account.email)
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Đăng nhập' }).click()
  await expect(page.getByText('Email hoặc mật khẩu không đúng.')).toBeVisible()
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password)
  await page.getByRole('button', { name: 'Đăng nhập' }).click()
  await page.waitForURL('**/clubs')
})
