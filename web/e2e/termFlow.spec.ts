import { expect, test } from '@playwright/test'
import { expectNoHorizontalScroll, loginAs, openNavLink, openNotification, settleToast, snap, switchUser, useDarkTheme } from './helpers.ts'

// Ngày tính theo năm hiện tại để test không hết hạn theo thời gian.
const year = new Date().getFullYear() + 1
const nextTerm = { name: `Nhiệm kỳ ${year}–${year + 1}`, start: `01/09/${year}`, end: `31/08/${year + 1}` }
const vnText = (date: Date) => [date.getDate(), date.getMonth() + 1].map((part) => String(part).padStart(2, '0')).join('/') + `/${date.getFullYear()}`
const parseVn = (text: string) => {
  const [day, month, yearPart] = text.split('/').map(Number)
  return new Date(yearPart ?? 0, (month ?? 1) - 1, day ?? 1)
}
const addDays = (date: Date, days: number) => new Date(date.getFullYear(), date.getMonth(), date.getDate() + days)

test.describe('Nhiệm kỳ', () => {
  test('sửa nhiệm kỳ bằng version cũ không ghi đè thay đổi từ phiên khác', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/terms')
    await page.getByRole('button', { name: 'Khai báo nhiệm kỳ mới' }).click()
    const create = page.getByRole('dialog', { name: 'Khai báo nhiệm kỳ mới' })
    await create.getByRole('textbox', { name: 'Tên nhiệm kỳ' }).fill(nextTerm.name)
    await create.getByRole('textbox', { name: 'Ngày bắt đầu dự kiến' }).fill(nextTerm.start)
    await create.getByRole('textbox', { name: 'Ngày kết thúc' }).fill(nextTerm.end)
    await create.getByRole('button', { name: 'Khai báo', exact: true }).click()
    await expect(create).not.toBeVisible()
    await page.getByRole('button', { name: 'Sửa tên, ngày' }).click()
    const editing = page.getByRole('dialog', { name: `Sửa ${nextTerm.name}` })
    await editing.getByRole('textbox', { name: 'Tên nhiệm kỳ' }).fill('Tên từ phiên cũ')
    await page.evaluate(async () => {
      const path = '/src/api/mocks/db.ts'
      const { db }: typeof import('../src/api/mocks/db.ts') = await import(path)
      const term = db.terms.find((row) => row.clubId === 'c-guitar' && row.status === 'PREPARING')
      if (!term) throw new Error('Thiếu nhiệm kỳ chuẩn bị')
      term.name = 'Tên đã lưu từ phiên khác'
      term.version += 1
    })
    await editing.getByRole('button', { name: 'Lưu thay đổi', exact: true }).click()
    await expect(editing).not.toBeVisible()
    await expect(page.getByRole('region', { name: 'Tên đã lưu từ phiên khác' })).toBeVisible()
    await expect(page.getByRole('region', { name: 'Tên từ phiên cũ' })).toHaveCount(0)
    await expectNoHorizontalScroll(page)
  })

  test('tra cứu snapshot cơ cấu và sổ quỹ nhiệm kỳ đã đóng', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/terms/t-guitar-2025')
    await expect(page.getByText('Lịch sử ghi nhận ngày', { exact: false })).toBeVisible()
    await expect(page.getByText('Ban Truyền thông và Sự kiện', { exact: true })).toBeVisible()
    await page.getByRole('tab', { name: 'Chức vụ', exact: true }).click()
    await expect(page.getByRole('list', { name: 'Chức vụ trong nhiệm kỳ', exact: true })).toBeVisible()
    await page.getByRole('tab', { name: 'Sổ quỹ', exact: true }).click()
    await expect(page.getByRole('list', { name: 'Sổ Quỹ chung trong nhiệm kỳ' })).toBeVisible()
    await expect(page.getByText('Thu quỹ nhiệm kỳ trước', { exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
  })

  test('khởi tạo và tìm ứng viên để lưu kết quả bầu', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/terms')
    await page.getByRole('button', { name: 'Khai báo nhiệm kỳ mới' }).click()
    const create = page.getByRole('dialog', { name: 'Khai báo nhiệm kỳ mới' })
    await create.getByRole('textbox', { name: 'Tên nhiệm kỳ' }).fill(nextTerm.name)
    await create.getByRole('textbox', { name: 'Ngày bắt đầu dự kiến' }).fill(nextTerm.start)
    await create.getByRole('textbox', { name: 'Ngày kết thúc' }).fill(nextTerm.end)
    await create.getByRole('button', { name: 'Khai báo', exact: true }).click()
    await page.getByRole('button', { name: 'Bắt đầu bàn giao', exact: true }).click()
    await page.getByRole('dialog', { name: 'Bắt đầu bàn giao' }).getByRole('button', { name: 'Bắt đầu bàn giao', exact: true }).click()
    await expect(page.getByRole('heading', { name: 'Bàn giao nhiệm kỳ' })).toBeVisible()
    await page.getByRole('button', { name: 'Sửa kết quả bầu' }).click()
    const sheet = page.getByRole('dialog', { name: 'Kết quả bầu' })
    await sheet.getByRole('textbox', { name: 'Tìm người được bầu' }).fill('Linh')
    await sheet.getByRole('button', { name: 'Thêm người được bầu' }).click()
    await sheet.getByRole('combobox', { name: 'Người được bầu', exact: true }).selectOption('u-linh')
    await sheet.getByRole('button', { name: 'Lưu kết quả bầu', exact: true }).click()
    await expect(sheet).not.toBeVisible()
    await expect(page.getByText('Đặng Khánh Linh', { exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
  })

  test('ban chủ nhiệm khai báo nhiệm kỳ mới rồi sửa kế hoạch ban', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await openNavLink(page, 'Nhiệm kỳ')
    const current = page.getByRole('region', { name: 'Nhiệm kỳ 2026–2027' })
    await expect(current.getByText('Đang chạy').first()).toBeVisible()

    await page.getByRole('button', { name: 'Khai báo nhiệm kỳ mới' }).click()
    const create = page.getByRole('dialog', { name: 'Khai báo nhiệm kỳ mới' })
    await create.getByRole('textbox', { name: 'Tên nhiệm kỳ' }).fill('Nhiệm kỳ 2026–2027')
    await create.getByRole('textbox', { name: 'Ngày bắt đầu dự kiến' }).fill(nextTerm.start)
    await create.getByRole('textbox', { name: 'Ngày kết thúc' }).fill(nextTerm.start)
    await create.getByRole('button', { name: 'Khai báo', exact: true }).click()
    await expect(create.getByText('Ngày kết thúc phải sau ngày bắt đầu.')).toBeVisible()
    await create.getByRole('textbox', { name: 'Ngày kết thúc' }).fill(nextTerm.end)
    await create.getByRole('button', { name: 'Khai báo', exact: true }).click()
    // Trùng tên chỉ máy chủ biết, nên lỗi về từ máy chủ và gắn đúng ô.
    await expect(create.getByText('CLB đã có nhiệm kỳ trùng tên.')).toBeVisible()
    await create.getByRole('textbox', { name: 'Tên nhiệm kỳ' }).fill(nextTerm.name)
    await create.getByRole('button', { name: 'Khai báo', exact: true }).click()
    await expect(page.getByText(`Đã khai báo ${nextTerm.name} ở trạng thái Chuẩn bị.`)).toBeVisible()

    const preparing = page.getByRole('region', { name: nextTerm.name })
    await expect(preparing.getByText('Giữ 5 ban')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Khai báo nhiệm kỳ mới' })).toHaveCount(0)
    await snap(page, testInfo, 'termsPreparing')

    await preparing.getByRole('button', { name: 'Sửa kế hoạch ban' }).click()
    const plan = page.getByRole('dialog', { name: 'Kế hoạch ban' })
    const media = plan.getByRole('listitem').filter({ hasText: 'Truyền thông' })
    await expect(media.getByRole('switch', { name: /Bỏ ban khi bàn giao xong/ })).toBeDisabled()
    await expect(media.getByText(/còn \d+ thành viên có ban chính là ban này nên chưa bỏ được/)).toBeVisible()
    await media.getByRole('textbox', { name: 'Tên ban' }).fill('Truyền thông – Nội dung')
    await plan.getByRole('button', { name: 'Thêm ban mới' }).click()
    const fresh = plan.getByRole('listitem').filter({ hasText: 'Ban mới 6' })
    await expect(fresh.getByRole('textbox', { name: 'Tên ban' })).toBeFocused()
    await fresh.getByRole('textbox', { name: 'Tên ban' }).fill('Hậu cần')
    await plan.getByRole('button', { name: 'Lưu kế hoạch' }).click()
    await expect(fresh.getByText('Kế hoạch đã có ban trùng tên.')).toBeVisible()
    await fresh.getByRole('textbox', { name: 'Tên ban' }).fill('Sự kiện')
    await expect(plan.getByText('Giữ 5 ban - đổi tên 1 - thêm 1')).toBeVisible()
    await snap(page, testInfo, 'termsPlanSheet')
    await plan.getByRole('button', { name: 'Lưu kế hoạch' }).click()
    await expect(page.getByText('Đã lưu kế hoạch ban.')).toBeVisible()

    await openNavLink(page, 'Cơ cấu')
    await openNavLink(page, 'Nhiệm kỳ')
    await expect(page.getByRole('button', { name: 'Khai báo nhiệm kỳ mới' })).toHaveCount(0)

    await expect(preparing.getByText('Giữ 5 ban - đổi tên 1 - thêm 1')).toBeVisible()
    const planList = preparing.getByRole('list', { name: 'Kế hoạch ban' })
    await expect(planList.getByRole('listitem').filter({ hasText: 'Truyền thông – Nội dung' })).toContainText('Đổi tên')
    await expect(planList.getByRole('listitem').filter({ hasText: 'Sự kiện' })).toContainText('Ban mới')

    // Kế hoạch chưa đổi cơ cấu đang chạy.
    await openNavLink(page, 'Cơ cấu')
    await expect(page.getByRole('button', { name: /^Ban Truyền thông \d+ người/ })).toBeVisible()
    await expect(page.getByRole('button', { name: /^Ban Sự kiện/ })).toHaveCount(0)
  })

  test('ban chủ nhiệm gia hạn nhiệm kỳ, chức vụ thường trực dời theo và người giữ chức được báo', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/terms')
    const current = page.getByRole('region', { name: 'Nhiệm kỳ 2026–2027' })
    await current.getByRole('button', { name: 'Thời gian nhiệm kỳ' }).click()
    const period = (await page.getByRole('dialog', { name: 'Thời gian nhiệm kỳ' }).textContent()) ?? ''
    await page.keyboard.press('Escape')
    const oldEnd = parseVn(period.split(' – ')[1]?.slice(0, 10) ?? '')
    const newEnd = vnText(addDays(oldEnd, 60))

    await current.getByRole('button', { name: 'Gia hạn nhiệm kỳ' }).click()
    const dialog = page.getByRole('dialog', { name: 'Gia hạn Nhiệm kỳ 2026–2027' })
    await expect(dialog.getByText('6 chức vụ thường trực hết hạn cùng nhiệm kỳ sẽ dời theo ngày mới.')).toBeVisible()
    await dialog.getByRole('textbox', { name: 'Ngày kết thúc mới' }).fill(vnText(addDays(oldEnd, 400)))
    await dialog.getByRole('button', { name: 'Gia hạn', exact: true }).click()
    await expect(dialog.getByText('Mỗi lần gia hạn dời tối đa 365 ngày so với ngày kết thúc hiện tại.')).toBeVisible()
    await expect(dialog.getByText('Vui lòng nhập ít nhất 5 ký tự.')).toBeVisible()
    await dialog.getByRole('textbox', { name: 'Ngày kết thúc mới' }).fill(newEnd)
    await dialog.getByRole('textbox', { name: 'Lý do gia hạn' }).fill('Lùi đại hội bầu ban chủ nhiệm vì trùng lịch thi cuối kỳ.')
    await expect(dialog.getByText(`6 chức vụ thường trực dời hạn tới ${newEnd}.`)).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'termsExtendDialog')
    await dialog.getByRole('button', { name: 'Gia hạn', exact: true }).click()
    await settleToast(page, `Đã gia hạn Nhiệm kỳ 2026–2027 tới ${newEnd}.`)

    const history = current.getByRole('list', { name: 'Lịch sử gia hạn' })
    await expect(history.getByRole('listitem')).toHaveCount(1)
    await expect(history).toContainText(newEnd)
    await expect(history).toContainText('6 chức vụ dời theo')
    await expect(history).toContainText('Lùi đại hội bầu ban chủ nhiệm vì trùng lịch thi cuối kỳ.')
    await current.getByRole('button', { name: 'Thời gian nhiệm kỳ' }).click()
    await expect(page.getByRole('dialog', { name: 'Thời gian nhiệm kỳ' })).toContainText(`– ${newEnd}`)
    await page.keyboard.press('Escape')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'termsExtended')

    await openNavLink(page, 'Cơ cấu')
    await openNavLink(page, 'Nhiệm kỳ')
    await expect(current.getByRole('list', { name: 'Lịch sử gia hạn' }).getByRole('listitem')).toHaveCount(1)
    await expect(current.getByRole('list', { name: 'Lịch sử gia hạn' })).toContainText(newEnd)
    await current.getByRole('button', { name: 'Gia hạn nhiệm kỳ' }).click()
    await expect(dialog).toContainText(`Đang kết thúc ngày ${newEnd}.`)
    await dialog.getByRole('button', { name: 'Hủy bỏ' }).click()

    await switchUser(page, 'Nguyễn Minh Anh', 'linh.dang@demo.test')
    // Thông báo mở thẳng trang Nhiệm kỳ.
    await openNotification(page, new RegExp(`Nhiệm kỳ 2026–2027 được gia hạn tới ${newEnd}`))
    await expect(page.getByRole('list', { name: 'Lịch sử gia hạn' })).toContainText(newEnd)
    await expect(page.getByRole('button', { name: 'Gia hạn nhiệm kỳ' })).toHaveCount(0)
  })

  test('thành viên thường chỉ xem, không có nút khai báo', async ({ page }, testInfo) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/clubs/c-guitar')
    await openNavLink(page, 'Nhiệm kỳ')
    await expect(page.getByRole('region', { name: 'Nhiệm kỳ 2026–2027' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Khai báo nhiệm kỳ mới' })).toHaveCount(0)
    await snap(page, testInfo, 'termsMemberView')

    // FR-TERM-08: từ nhiệm kỳ đã qua mở trang tra cứu nhiệm kỳ đó.
    const past = page.getByRole('region', { name: 'Nhiệm kỳ đã qua' })
    await expect(past.getByText('Nhiệm kỳ 2025–2026')).toBeVisible()
    await past.getByRole('link', { name: 'Xem Nhiệm kỳ 2025–2026' }).click()
    await expect(page.getByRole('heading', { name: 'Nhiệm kỳ 2025–2026' })).toBeVisible()
    await expect(page.getByText('Ban Truyền thông và Sự kiện')).toBeVisible()
  })

  test('giao diện tối', async ({ page }, testInfo) => {
    await useDarkTheme(page)
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/terms')
    await expect(page.getByRole('region', { name: 'Nhiệm kỳ 2026–2027' })).toBeVisible()
    await snap(page, testInfo, 'termsDark')
  })
})
