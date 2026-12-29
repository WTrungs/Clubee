import { expect, type ConsoleMessage, type Locator, type Page, type TestInfo } from '@playwright/test'

function testPassword(): string {
  if (process.env.E2E_REAL_API === 'true' && !process.env.E2E_PASSWORD) {
    throw new Error('Cần đặt E2E_PASSWORD trong server/.env để chạy E2E với API thật')
  }
  return process.env.E2E_PASSWORD || crypto.randomUUID()
}

export async function loginAs(page: Page, email: string, password?: string): Promise<void> {
  await page.goto('/login')
  await page.getByRole('textbox', { name: 'Email' }).fill(email)
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password ?? testPassword())
  await page.getByRole('button', { name: 'Đăng nhập' }).click()
  await page.waitForURL('**/clubs')
}

/** Tài khoản quản trị hệ thống vào thẳng khu `/admin` (SRS 3.4). */
export async function loginAsAdmin(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByRole('textbox', { name: 'Email' }).fill('admin@demo.test')
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(testPassword())
  await page.getByRole('button', { name: 'Đăng nhập' }).click()
  await page.waitForURL('**/admin')
}

/** NFR-USA-01: không cuộn ngang ở mọi chiều rộng. */
export async function expectNoHorizontalScroll(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  expect(overflow, 'trang bị cuộn ngang').toBeLessThanOrEqual(0)
}

/** Trang vừa một màn hình; chờ qua hiệu ứng xuất hiện vì phần tử đang trượt vào có thể tạm làm trang dài hơn. */
export async function expectNoVerticalScroll(page: Page): Promise<void> {
  await expect
    .poll(() => page.evaluate(() => document.documentElement.scrollHeight - document.documentElement.clientHeight), { message: 'trang bị cuộn dọc' })
    .toBeLessThanOrEqual(0)
}

export async function useDarkTheme(page: Page): Promise<void> {
  await page.addInitScript(() => {
    try {
      localStorage.setItem('clubee.theme', 'dark')
    } catch {
      // Ignore: the screenshot then simply stays light.
    }
  })
}

/**
 * Chụp màn hình sau khi hiệu ứng vào trang đã chạy xong.
 * Đang kéo thả thì truyền `fullPage: false`: chụp toàn trang làm cửa sổ đổi kích thước và dnd-kit hủy thao tác kéo.
 */
export async function snap(page: Page, testInfo: TestInfo, name: string, { fullPage = true }: { fullPage?: boolean } = {}): Promise<void> {
  await page.waitForTimeout(1000)
  await expectNoHorizontalScroll(page)
  await page.screenshot({ path: `test-results/screens/${testInfo.project.name}/${name}.png`, fullPage })
}

/** Đi tới trang qua menu trong app (không tải lại trang, nên dữ liệu mock vừa ghi vẫn còn); màn hẹp thì mở drawer trước. */
export async function expandNavGroups(page: Page): Promise<void> {
  const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
  await expect(nav.locator('button[aria-expanded]').first()).toBeVisible()
  const closed = nav.locator('button[aria-expanded="false"]')
  while ((await closed.count()) > 0) await closed.first().click()
}

export async function openNavLink(page: Page, name: string): Promise<void> {
  // Menu dạng drawer chỉ có dưới 1024 px (lg).
  if ((page.viewportSize()?.width ?? 1440) < 1024) await page.getByRole('button', { name: 'Mở menu' }).click()
  const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
  const link = nav.getByRole('link', { name, exact: true }).first()
  await expect(async () => {
    if ((await link.count()) === 0) {
      const closed = nav.locator('button[aria-expanded="false"]')
      while ((await closed.count()) > 0) await closed.first().click()
    }
    await expect(link).toBeVisible({ timeout: 1000 })
  }).toPass({ timeout: 15_000 })
  const destination = await link.getAttribute('href')
  if (!destination) throw new Error(`Mục điều hướng ${name} không có địa chỉ`)
  const targetUrl = new URL(destination, page.url()).href
  await link.click()
  await page.waitForURL(targetUrl)
}

/** Đổi người dùng bằng menu trong app (không tải lại trang) để dữ liệu mock vừa ghi vẫn còn. */
export async function switchUser(page: Page, currentName: string, email: string, password?: string): Promise<void> {
  const sessionErrors: string[] = []
  const recordSessionError = (message: ConsoleMessage) => {
    if (message.type() === 'error' && message.text().includes('useCurrentUser must be used inside RequireAuth')) sessionErrors.push(message.text())
  }
  page.on('console', recordSessionError)
  await page.getByRole('button', { name: `Tài khoản: ${currentName}` }).click()
  await page.getByRole('menuitem', { name: 'Đăng xuất' }).click()
  await page.waitForURL('**/login')
  await page.getByRole('textbox', { name: 'Email' }).fill(email)
  await page.getByRole('textbox', { name: 'Mật khẩu', exact: true }).fill(password ?? testPassword())
  await page.getByRole('button', { name: 'Đăng nhập' }).click()
  await page.waitForURL((url) => url.pathname.startsWith('/clubs'))
  page.off('console', recordSessionError)
  expect(sessionErrors).toEqual([])
}

export async function openClubSettings(page: Page, fullName: string, clubId = 'c-guitar'): Promise<void> {
  await page.getByRole('button', { name: `Tài khoản: ${fullName}` }).click()
  await page.getByRole('menuitem', { name: 'Cài đặt' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Cài đặt' })).toBeVisible()
  const picker = page.getByRole('combobox', { name: 'CLB' })
  if (await picker.isVisible()) await picker.selectOption(clubId)
  await expect(page.getByRole('tab', { name: 'Câu lạc bộ' })).toHaveAttribute('aria-selected', 'true')
}

/** Dưới 640 px toast nằm ở đáy và che nút; chuột còn trên toast thì toast không tự tắt, nên đưa chuột ra ngoài rồi chờ tắt (Task R). */
export async function settleToast(page: Page, toast: string): Promise<void> {
  await expect(page.getByText(toast)).toBeVisible()
  if ((page.viewportSize()?.width ?? 1440) >= 640) return
  await page.mouse.move(1, 1)
  await expect(page.getByText(toast)).toBeHidden({ timeout: 10_000 })
}

/** Mở thông báo mới nhất có tiêu đề khớp, từ chuông trên đầu trang. */
export async function openNotification(page: Page, title: RegExp): Promise<void> {
  await page.getByRole('link', { name: /^Thông báo/ }).click()
  await page.getByRole('button', { name: title }).first().click()
}

/** Mở nút Lọc của danh sách và trả về bảng lọc; trang có nhiều thanh lọc thì truyền `scope` là vùng chứa thanh cần mở. */
export async function openFilters(page: Page, scope: Locator | Page = page): Promise<Locator> {
  await scope.getByRole('button', { name: /^Bộ lọc/ }).first().click()
  const panel = page.getByRole('dialog', { name: 'Bộ lọc' })
  await expect(panel).toBeVisible()
  return panel
}

/** Đóng bảng lọc bằng nút Xong. */
export async function closeFilters(page: Page): Promise<void> {
  await page.getByRole('dialog', { name: 'Bộ lọc' }).getByRole('button', { name: 'Xong' }).click()
  await expect(page.getByRole('dialog', { name: 'Bộ lọc' })).toHaveCount(0)
}

export async function detailPage(page: Page, title: string | RegExp): Promise<Locator> {
  await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
  return page.locator('main')
}

export async function goBack(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Quay lại', exact: true }).click()
}
