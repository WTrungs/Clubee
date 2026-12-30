import { apiWrite, createJoinRequest, expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, loginAs, settleToast, snap } from './helpers.ts'

test('menu có số việc chờ của mục, xử lý xong thì số giảm; thanh bên thu gọn còn chấm', async ({ page, browser, baseURL, club, member, secondMember }, testInfo) => {
  const asset = await apiWrite<{ id: string }>(page, '/clubs/' + club.id + '/assets', {
    name: 'Loa kiểm thử điều hướng', category: 'AUDIO_LIGHTING', unitValue: 800000,
    location: 'Kho CLB, tầng trệt', custodianId: null, note: '',
    quantities: { good: 4, damaged: 0, lost: 0, disposed: 0 },
  })
  const today = new Date(Date.now() + 7 * 3600_000)
  const due = new Date(today.getTime() + 2 * 86_400_000)
  for (const person of [member, secondMember]) {
    const context = await browser.newContext({ baseURL })
    try {
      const other = await context.newPage()
      await loginAs(other, person.email, person.password)
      await apiWrite(other, '/clubs/' + club.id + '/assets/' + asset.id + '/loans', {
        quantity: 1, purpose: 'Mượn kiểm thử điều hướng.', borrowOn: today.toISOString().slice(0, 10),
        dueOn: due.toISOString().slice(0, 10), programType: null, programId: null,
      })
    } finally {
      await context.close()
    }
  }
  await page.goto('/clubs/' + club.id + '/assets?tab=loans')
  const narrow = (page.viewportSize()?.width ?? 1440) < 1024
  if (narrow) {
    await expect(page.getByRole('button', { name: 'Mở menu' })).toHaveAccessibleDescription('Có việc đang chờ bạn xử lý')
    await page.getByRole('button', { name: 'Mở menu' }).click()
  }
  const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
  const link = nav.getByRole('link', { name: 'Tài sản', exact: true })
  await expect(link).toHaveAccessibleDescription('2 việc đang chờ bạn xử lý')
  await snap(page, testInfo, 'navCounts', { fullPage: false })
  if (narrow) await page.keyboard.press('Escape')
  await expect(page.getByRole('tab', { name: /^Lượt mượn/ })).toContainText('2')
  const card = page.getByRole('article', { name: '1 Loa kiểm thử điều hướng của ' + member.fullName })
  await card.getByRole('button', { name: 'Từ chối' }).click()
  const dialog = page.getByRole('dialog', { name: 'Từ chối yêu cầu mượn' })
  await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Loa đang bảo dưỡng.')
  await dialog.getByRole('button', { name: 'Từ chối' }).click()
  await settleToast(page, 'Đã từ chối yêu cầu mượn.')
  await expect(page.getByRole('tab', { name: /^Lượt mượn/ })).toContainText('1')
  if (narrow) {
    await page.getByRole('button', { name: 'Mở menu' }).click()
    await expect(link).toHaveAccessibleDescription('1 việc đang chờ bạn xử lý')
    await page.keyboard.press('Escape')
  } else {
    const sidebar = page.getByRole('complementary', { name: 'Thanh bên' })
    await sidebar.getByRole('button', { name: 'Thu gọn thanh bên' }).click()
    const collapsed = sidebar.getByRole('link', { name: 'Tài sản', exact: true })
    await expect(collapsed).toHaveAccessibleDescription('1 việc đang chờ bạn xử lý')
    await collapsed.hover()
    await expect(page.getByRole('tooltip', { name: 'Tài sản (1)' })).toBeVisible()
  }
})

test('số trên các tab chỉ đếm việc chờ bạn xử lý, cộng lại bằng số trên menu', async ({ page, browser, baseURL, playwright, club, member }, testInfo) => {
  test.slow()
  const first = await createJoinRequest(browser, baseURL, playwright, club)
  await createJoinRequest(browser, baseURL, playwright, club)
  const context = await browser.newContext({ baseURL })
  try {
    const other = await context.newPage()
    await loginAs(other, member.email, member.password)
    await apiWrite(other, '/clubs/' + club.id + '/my-membership/leave-requests', { reason: 'Tạm nghỉ trong kỳ thi.' })
  } finally {
    await context.close()
  }
  await apiWrite(page, '/clubs/' + club.id + '/departments', { name: 'Ban bổ sung', description: 'Ban kiểm thử.' })
  await page.goto('/clubs/' + club.id + '/members?tab=requests')
  const narrow = (page.viewportSize()?.width ?? 1440) < 1024
  if (narrow) {
    const menu = page.getByRole('button', { name: 'Mở menu' })
    await expect(menu).toHaveAccessibleDescription('Có việc đang chờ bạn xử lý')
    await menu.click()
  }
  const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
  await expect(nav.getByRole('link', { name: 'Thành viên', exact: true })).toHaveAccessibleDescription('3 việc đang chờ bạn xử lý')
  if (narrow) await page.keyboard.press('Escape')
  const tabs = page.getByRole('tablist', { name: 'Thành viên và các yêu cầu' })
  await expect(tabs.getByRole('tab', { name: /^Yêu cầu gia nhập/ })).toHaveText(/^Yêu cầu gia nhập\s*2$/)
  await expect(tabs.getByRole('tab', { name: /^Xin tạm nghỉ/ })).toHaveText(/^Xin tạm nghỉ\s*1$/)
  await expect(tabs.getByRole('tab', { name: /^Tồn đọng/ })).toHaveText(/^Tồn đọng$/)
  await snap(page, testInfo, 'tabActionCounts', { fullPage: false })
  const row = page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: first.fullName }) })
  await row.getByRole('button', { name: 'Từ chối' }).click()
  const dialog = page.getByRole('dialog', { name: 'Từ chối yêu cầu gia nhập' })
  await dialog.getByRole('textbox', { name: 'Lý do' }).fill('Đợt này đã đủ người.')
  await dialog.getByRole('button', { name: 'Từ chối' }).click()
  await settleToast(page, 'Đã từ chối yêu cầu của ' + first.fullName + '.')
  await expect(tabs.getByRole('tab', { name: /^Yêu cầu gia nhập/ })).toHaveText(/^Yêu cầu gia nhập\s*1$/)
  if (narrow) await page.getByRole('button', { name: 'Mở menu' }).click()
  await expect(nav.getByRole('link', { name: 'Thành viên', exact: true })).toHaveAccessibleDescription('2 việc đang chờ bạn xử lý')
})

test.describe('Thanh bên', () => {
  test('thu gọn thanh bên, rê chuột vào icon thấy tên mục, tải lại vẫn thu gọn', async ({ page, club }, testInfo) => {
    test.skip((page.viewportSize()?.width ?? 0) < 1024, 'Màn hẹp dùng menu dạng drawer, không có nút thu gọn')
    await page.goto(`/clubs/${club.id}`)
    const sidebar = page.getByRole('complementary', { name: 'Thanh bên' })
    const nav = sidebar.getByRole('navigation', { name: 'Điều hướng chính' })
    await expect(sidebar).toHaveCSS('width', '256px')

    await sidebar.getByRole('button', { name: 'Thu gọn thanh bên' }).click()
    await expect(sidebar).toHaveCSS('width', '72px')
    await expect(nav.getByText('Thành viên', { exact: true })).not.toBeInViewport({ ratio: 0.5 })
    const members = nav.getByRole('link', { name: 'Thành viên', exact: true })
    await members.hover()
    await expect(page.getByRole('tooltip', { name: 'Thành viên' })).toBeVisible()
    await snap(page, testInfo, 'sidebarCollapsed', { fullPage: false })
    await members.click()
    await expect(page.getByRole('heading', { level: 1, name: 'Thành viên' })).toBeVisible()

    await page.reload()
    await expect(sidebar).toHaveCSS('width', '72px')
    await sidebar.getByRole('button', { name: 'Mở rộng thanh bên' }).click()
    await expect(sidebar).toHaveCSS('width', '256px')
    await expect(nav.getByRole('link', { name: 'Thành viên', exact: true })).toContainText('Thành viên')
    await snap(page, testInfo, 'sidebarExpanded', { fullPage: false })
  })
})

test.describe('Giao diện', () => {
  test('menu Giao diện đổi sang Nhiều màu: thanh trên mang màu nhấn, tải lại vẫn giữ, đổi sang Tối', async ({ page, club }, testInfo) => {
    await page.goto(`/clubs/${club.id}`)
    const root = page.locator('html')
    const banner = page.getByRole('banner')
    await expect(banner).toHaveCSS('background-color', 'rgb(255, 255, 255)')

    await page.getByRole('button', { name: 'Giao diện: Sáng' }).click()
    await page.getByRole('menuitemradio', { name: 'Nhiều màu' }).click()
    await expect(root).toHaveAttribute('data-shell', 'tinted')
    await expect(banner).toHaveCSS('background-color', 'rgb(18, 63, 120)')
    await snap(page, testInfo, 'themeColorful', { fullPage: false })

    await page.reload()
    await expect(root).toHaveAttribute('data-shell', 'tinted')
    await page.getByRole('button', { name: 'Giao diện: Nhiều màu' }).click()
    await page.getByRole('menuitemradio', { name: 'Tối' }).click()
    await expect(root).toHaveClass(/\bdark\b/)
    await expect(root).not.toHaveAttribute('data-shell', 'tinted')
  })
})

test.describe('Nhóm mục CLB', () => {
  test('mặc định chỉ mở nhóm của trang đang xem, đóng mở được, tải lại vẫn nhớ', async ({ page, club }, testInfo) => {
    const openMenu = async () => {
      if ((page.viewportSize()?.width ?? 1440) < 1024) await page.getByRole('button', { name: 'Mở menu' }).click()
    }
    await page.goto(`/clubs/${club.id}`)
    await page.goto(`/clubs/${club.id}/members`)
    await openMenu()
    const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
    await expect(nav.getByRole('button', { name: 'Nhân sự', exact: true })).toHaveAttribute('aria-expanded', 'true')
    await expect(nav.getByRole('link', { name: 'Thành viên', exact: true })).toBeVisible()
    const resources = nav.getByRole('button', { name: 'Nguồn lực', exact: true })
    await expect(resources).toHaveAttribute('aria-expanded', 'false')
    await expect(nav.getByRole('link', { name: 'Tài chính', exact: true })).toHaveCount(0)
    await resources.click()
    await expect(nav.getByRole('link', { name: 'Tài chính', exact: true })).toBeVisible()
    await nav.getByRole('button', { name: 'Hoạt động', exact: true }).click()
    await expect(nav.getByRole('link', { name: 'Sự kiện', exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'navGroups', { fullPage: false })

    await page.reload()
    await openMenu()
    await expect(nav.getByRole('link', { name: 'Tài chính', exact: true })).toBeVisible()
    await expect(nav.getByRole('link', { name: 'Sự kiện', exact: true })).toBeVisible()
    await expect(nav.getByRole('button', { name: 'Quản trị', exact: true })).toHaveAttribute('aria-expanded', 'false')
    await expect(nav.getByRole('link', { name: 'Nhiệm kỳ', exact: true })).toHaveCount(0)
  })
})
