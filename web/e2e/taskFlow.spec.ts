import { statSync } from 'node:fs'
import { expect, test, type Page } from '@playwright/test'
import { closeFilters, detailPage, goBack, loginAs, openFilters, openNavLink, settleToast, snap, switchUser, useDarkTheme } from './helpers.ts'

const column = (page: Page, label: string) => page.getByRole('region', { name: new RegExp(`^Cột ${label},`) })

test.describe('Công việc', () => {
  test('bảng Kanban, chi tiết và danh sách', async ({ page }, testInfo) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/me/tasks')
    await expect(page.getByRole('heading', { name: 'Công việc của tôi' })).toBeVisible()
    await expect(page.getByText('Thiết kế poster Đêm nhạc Mùa đông').first()).toBeVisible()
    await snap(page, testInfo, 'myTasksBoard')

    await page.getByRole('button', { name: 'Thiết kế poster Đêm nhạc Mùa đông', exact: true }).click()
    const detail = await detailPage(page, 'Thiết kế poster Đêm nhạc Mùa đông')
    await expect(page).toHaveURL(/\/clubs\/c-guitar\/tasks\/t-poster$/)
    await expect(detail.getByText('Bạn là người chính')).toBeVisible()
    await snap(page, testInfo, 'taskDetail')
    await goBack(page)
    await expect(page).toHaveURL(/\/me\/tasks$/)

    await page.getByRole('button', { name: 'Danh sách' }).click()
    await expect(page.getByRole('button', { name: 'Thiết kế poster Đêm nhạc Mùa đông', exact: true }).filter({ visible: true }).first()).toBeVisible()
    // Danh sách chỉ một trang thì không hiện thanh phân trang.
    await expect(page.getByRole('navigation', { name: 'Phân trang' })).toHaveCount(0)
    await snap(page, testInfo, 'myTasksList')
  })

  test('mở việc từ danh sách đã lọc rồi quay lại: giữ dạng xem, bộ lọc và vị trí cuộn', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await page.getByRole('group', { name: 'Kiểu hiển thị' }).getByRole('button', { name: 'Danh sách' }).click()
    await expect(page).toHaveURL(/\?layout=list$/)
    const filters = await openFilters(page)
    await filters.getByRole('combobox', { name: 'Mức ưu tiên' }).selectOption({ label: 'Cao' })
    await closeFilters(page)
    await expect(page).toHaveURL(/\/clubs\/c-guitar\/tasks\?layout=list&priority=HIGH$/)
    await expect(page.getByText('Soạn hợp âm bài mở màn')).toHaveCount(0)

    const target = page.getByRole('button', { name: 'Gặp đối tác tài trợ', exact: true }).filter({ visible: true }).first()
    await target.scrollIntoViewIfNeeded()
    await page.evaluate(() => window.scrollBy(0, 40))
    const scrolled = await page.evaluate(() => Math.round(window.scrollY))
    await target.click()
    await detailPage(page, 'Gặp đối tác tài trợ')
    await expect(page).toHaveURL(/\/clubs\/c-guitar\/tasks\/[^/?]+$/)
    await goBack(page)

    await expect(page).toHaveURL(/\/clubs\/c-guitar\/tasks\?layout=list&priority=HIGH$/)
    await expect(page.getByRole('button', { name: 'Gặp đối tác tài trợ', exact: true }).filter({ visible: true }).first()).toBeVisible()
    await expect(page.getByText('Soạn hợp âm bài mở màn')).toHaveCount(0)
    await expect.poll(() => page.evaluate((y) => Math.abs(Math.round(window.scrollY) - y), scrolled)).toBeLessThanOrEqual(8)
  })

  test('lọc việc của CLB theo ban và theo người thực hiện, gỡ từng chip (FR-TASK-02)', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/tasks?layout=list')
    const row = (title: string) => page.getByRole('button', { name: title, exact: true }).filter({ visible: true })
    await expect(row('Soạn hợp âm bài mở màn').first()).toBeVisible()

    let filters = await openFilters(page)
    await filters.getByRole('combobox', { name: 'Ban', exact: true }).selectOption({ label: 'Ban Truyền thông' })
    await closeFilters(page)
    await expect(page).toHaveURL(/department=d-media/)
    await expect(row('Viết bài giới thiệu thành viên mới').first()).toBeVisible()
    await expect(row('Soạn hợp âm bài mở màn')).toHaveCount(0)
    await page.getByRole('button', { name: 'Bỏ lọc Ban Truyền thông' }).click()
    await expect(page).not.toHaveURL(/department=/)

    filters = await openFilters(page)
    await filters.getByRole('combobox', { name: 'Người thực hiện' }).selectOption({ label: 'Lý Tuấn Kiệt' })
    await closeFilters(page)
    await expect(page).toHaveURL(/assignee=u-kiet/)
    await expect(row('Gặp đối tác tài trợ').first()).toBeVisible()
    await expect(row('Viết kịch bản dẫn chương trình').first()).toBeVisible()
    await expect(row('Soạn hợp âm bài mở màn')).toHaveCount(0)
    await expect(page.getByRole('button', { name: 'Bộ lọc, 1 đang bật' })).toBeVisible()
    await snap(page, testInfo, 'clubTasksByAssignee')
    await page.getByRole('button', { name: 'Bỏ lọc Người thực hiện: Lý Tuấn Kiệt' }).click()
    await expect(row('Soạn hợp âm bài mở màn').first()).toBeVisible()
  })

  test('link cũ dạng ?task= chuyển sang trang chi tiết việc', async ({ page }) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/me/tasks?task=t-poster&taskClub=c-guitar&layout=list')
    await detailPage(page, 'Thiết kế poster Đêm nhạc Mùa đông')
    await expect(page).toHaveURL(/\/clubs\/c-guitar\/tasks\/t-poster$/)
    await goBack(page)
    await expect(page).toHaveURL(/\/me\/tasks\?layout=list$/)
  })

  test('chuyển trạng thái bằng menu thao tác (không cần kéo thả)', async ({ page }, testInfo) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/me/tasks')
    if (testInfo.project.name === 'mobile360') {
      // Màn hẹp chỉ hiện một cột, mặc định Đang làm, còn việc này ở cột Mới giao.
      await page.getByRole('group', { name: 'Chọn cột trạng thái' }).getByRole('button', { name: /^Mới giao/ }).click()
    }
    await page.getByRole('button', { name: 'Thao tác với “Viết bài giới thiệu thành viên mới”' }).click()
    await page.getByRole('menuitem', { name: 'Bắt đầu làm' }).click()
    await expect(page.getByText('Đã chuyển việc sang Đang làm.')).toBeVisible()
    if (testInfo.project.name === 'desktop1440') {
      await expect(column(page, 'Đang làm').getByText('Viết bài giới thiệu thành viên mới')).toBeVisible()
    }
  })

  test('kéo thả sang Chờ nghiệm thu mở hộp thoại nộp kết quả', async ({ page }, testInfo) => {
    test.skip(testInfo.project.name !== 'desktop1440', 'Kéo thả chỉ có ở màn rộng; màn hẹp dùng menu thao tác')
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/me/tasks')
    const card = column(page, 'Đang làm').getByText('Thiết kế poster Đêm nhạc Mùa đông')
    const target = column(page, 'Chờ nghiệm thu')
    const from = await card.boundingBox()
    const to = await target.boundingBox()
    if (!from || !to) throw new Error('Không tìm thấy vị trí thẻ hoặc cột')
    await page.mouse.move(from.x + from.width / 2, from.y + from.height / 2)
    await page.mouse.down()
    await page.mouse.move(from.x + from.width / 2 + 30, from.y + from.height / 2, { steps: 5 })
    await page.mouse.move(to.x + to.width / 2, to.y + 120, { steps: 15 })
    await snap(page, testInfo, 'taskDragging', { fullPage: false })
    await page.mouse.up()

    const dialog = page.getByRole('dialog', { name: 'Nộp kết quả' })
    await expect(dialog).toBeVisible()
    await dialog.getByRole('button', { name: 'Nộp kết quả' }).click()
    await expect(dialog.getByText('Nhập ghi chú hoặc đính kèm ít nhất một tệp kết quả.')).toBeVisible()
    await dialog.getByRole('textbox', { name: 'Ghi chú kết quả' }).fill('Đã xong bản A3 và bản đăng fanpage.')
    await dialog.getByRole('button', { name: 'Nộp kết quả' }).click()
    await expect(page.getByText('Đã nộp kết quả, chờ người giao nghiệm thu.')).toBeVisible()
    await expect(column(page, 'Chờ nghiệm thu').getByText('Thiết kế poster Đêm nhạc Mùa đông')).toBeVisible()
  })

  test('giao việc có việc tiền đề; người chính được nhắc khi bắt đầu lúc việc tiền đề chưa xong (FR-TASK-01, BR-TASK-04)', async ({ page }, testInfo) => {
    const title = 'Đăng bài giới thiệu Đêm nhạc Mùa đông'
    const poster = 'Thiết kế poster Đêm nhạc Mùa đông'
    await loginAs(page, 'linh.dang@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await page.getByRole('button', { name: 'Giao việc' }).click()
    const sheet = page.getByRole('dialog', { name: 'Giao việc' })
    await sheet.getByRole('textbox', { name: 'Tên việc' }).fill(title)
    await sheet.getByRole('combobox', { name: 'Thuộc ban / tiểu ban' }).selectOption({ label: 'Ban Truyền thông' })
    await sheet.getByRole('combobox', { name: 'Người chính' }).selectOption({ label: 'Lê Thu Hà' })
    await expect(sheet.getByRole('textbox', { name: 'Bắt đầu', exact: true })).not.toHaveValue('')
    await sheet.getByRole('button', { name: '1 tuần' }).click()
    await sheet.getByRole('button', { name: 'Chọn việc tiền đề' }).click()
    const picker = page.getByRole('dialog', { name: 'Chọn việc tiền đề' })
    await picker.getByRole('textbox', { name: 'Tìm việc tiền đề' }).fill('poster')
    await picker.getByRole('button', { name: new RegExp(poster) }).click()
    await expect(picker.getByRole('button', { name: new RegExp(poster) })).toHaveAttribute('aria-pressed', 'true')
    await snap(page, testInfo, 'taskPrerequisitePicker', { fullPage: false })
    await picker.getByRole('button', { name: 'Xong' }).click()
    await expect(sheet.getByRole('list', { name: 'Việc tiền đề đã chọn' }).getByText(poster)).toBeVisible()
    await snap(page, testInfo, 'assignTaskPrerequisite')
    await sheet.getByRole('button', { name: 'Giao việc' }).click()
    await expect(page.getByText(`Đã giao “${title}” cho Lê Thu Hà.`)).toBeVisible()

    await switchUser(page, 'Đặng Khánh Linh', 'ha.le@demo.test')
    await openNavLink(page, 'Công việc của tôi')
    if (testInfo.project.name === 'mobile360') {
      await page.getByRole('group', { name: 'Chọn cột trạng thái' }).getByRole('button', { name: /^Mới giao/ }).click()
    }
    await expect(page.getByText('Còn 1 việc tiền đề chưa xong').first()).toBeAttached()
    await page.getByRole('button', { name: title, exact: true }).click()
    const detail = await detailPage(page, title)
    await expect(detail.getByRole('list', { name: 'Việc tiền đề', exact: true }).getByText(poster)).toBeVisible()
    await snap(page, testInfo, 'taskPrerequisites')
    await detail.getByRole('button', { name: 'Bắt đầu làm' }).click()
    const confirm = page.getByRole('dialog', { name: 'Bắt đầu làm?' })
    await expect(confirm.getByText('Còn 1 việc tiền đề chưa xong. Bạn vẫn bắt đầu được, nhưng nên xem lại các việc đó trước.')).toBeVisible()
    await snap(page, testInfo, 'taskStartWithPrerequisites', { fullPage: false })
    await confirm.getByRole('button', { name: 'Vẫn bắt đầu' }).click()
    await settleToast(page, 'Đã chuyển việc sang Đang làm.')

    await detail.getByRole('list', { name: 'Việc tiền đề', exact: true }).getByRole('button', { name: poster }).click()
    const posterDetail = await detailPage(page, poster)
    await expect(posterDetail.getByRole('list', { name: 'Việc đang chờ việc này' }).getByText(title)).toBeVisible()
  })

  test('trưởng ban giao việc trong phạm vi của mình', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await page.getByRole('button', { name: 'Giao việc' }).click()
    const sheet = page.getByRole('dialog', { name: 'Giao việc' })
    await expect(sheet.getByText('CLB hiện hành: CLB Guitar Sinh viên')).toBeVisible()
    await sheet.getByRole('textbox', { name: 'Tên việc' }).fill('Chuẩn bị bảng tên cho BTC')
    await sheet.getByRole('combobox', { name: 'Thuộc ban / tiểu ban' }).selectOption({ label: 'Ban Hậu cần' })
    await sheet.getByRole('combobox', { name: 'Người chính' }).selectOption({ label: 'Võ Ngọc Mai' })
    await sheet.getByRole('button', { name: 'Bùi Đức Long' }).click()
    await sheet.getByRole('button', { name: '1 tuần' }).click()
    await snap(page, testInfo, 'assignTask')
    await sheet.getByRole('button', { name: 'Giao việc' }).click()
    await expect(page.getByText('Đã giao “Chuẩn bị bảng tên cho BTC” cho Võ Ngọc Mai.')).toBeVisible()
    await expect(page.getByText('Chuẩn bị bảng tên cho BTC').first()).toBeVisible()
  })

  test('người giao đổi thời gian, đổi người chính, hủy việc; người mới thấy việc của mình', async ({ page }, testInfo) => {
    const narrow = testInfo.project.name === 'mobile360'
    const showColumn = async (label: string) => {
      if (narrow) await page.getByRole('group', { name: 'Chọn cột trạng thái' }).getByRole('button', { name: new RegExp(`^${label}`) }).click()
    }
    const openTask = async (title: string) => {
      await page.getByRole('button', { name: title, exact: true }).click()
      return detailPage(page, title)
    }
    const nextDue = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', day: '2-digit', month: '2-digit', year: 'numeric' }).format(
      new Date(Date.now() + 10 * 24 * 60 * 60 * 1000),
    )

    await loginAs(page, 'linh.dang@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await showColumn('Mới giao')
    let detail = await openTask('Quay video teaser 30 giây')
    await detail.getByRole('button', { name: 'Thao tác khác' }).click()
    await page.getByRole('menuitem', { name: 'Đổi thời gian' }).click()
    const due = page.getByRole('dialog', { name: 'Đổi thời gian' })
    await due.getByRole('textbox', { name: 'Hạn mới', exact: true }).fill(nextDue)
    await due.getByRole('textbox', { name: 'Lý do' }).fill('Phòng tập bận tuần này.')
    await snap(page, testInfo, 'taskChangeDue', { fullPage: false })
    await due.getByRole('button', { name: 'Lưu thời gian' }).click()
    await settleToast(page, 'Đã đổi thời gian công việc.')
    await expect(detail.getByText(new RegExp(`đổi hạn từ .+ thành \\d{2}:\\d{2} ${nextDue}`))).toBeVisible()
    await goBack(page)

    detail = await openTask('Viết bài giới thiệu thành viên mới')
    await detail.getByRole('button', { name: 'Thao tác khác' }).click()
    await page.getByRole('menuitem', { name: 'Đổi người làm' }).click()
    const reassign = page.getByRole('dialog', { name: 'Đổi người làm' })
    await reassign.getByRole('combobox', { name: 'Người chính' }).selectOption({ label: 'Hoàng Thảo Vy' })
    await reassign.getByRole('textbox', { name: 'Lý do' }).fill('Hà đang làm poster.')
    await snap(page, testInfo, 'taskReassign', { fullPage: false })
    await reassign.getByRole('button', { name: 'Lưu người làm' }).click()
    await settleToast(page, 'Đã đổi người làm công việc.')
    await expect(detail.getByText('đổi người chính từ Lê Thu Hà thành Hoàng Thảo Vy', { exact: false })).toBeVisible()
    await snap(page, testInfo, 'taskChangeHistory')
    await goBack(page)

    await showColumn('Chờ nghiệm thu')
    detail = await openTask('Cập nhật ảnh bìa fanpage')
    await detail.getByRole('button', { name: 'Thao tác khác' }).click()
    await page.getByRole('menuitem', { name: 'Hủy việc' }).click()
    const cancel = page.getByRole('dialog', { name: 'Hủy việc' })
    await cancel.getByRole('textbox', { name: 'Lý do hủy' }).fill('Đổi chủ đề ảnh bìa sang năm mới.')
    await cancel.getByRole('button', { name: 'Hủy việc' }).click()
    await settleToast(page, 'Đã hủy việc.')
    await expect(detail.getByRole('heading', { name: 'Lý do hủy' })).toBeVisible()
    await goBack(page)

    await switchUser(page, 'Đặng Khánh Linh', 'vy.hoang@demo.test')
    await openNavLink(page, 'Công việc của tôi')
    await page.getByRole('button', { name: 'Danh sách' }).click()
    await expect(page.getByText('Viết bài giới thiệu thành viên mới').first()).toBeVisible()
  })

  test('việc quá hạn có cờ, chi tiết ghi các mốc quá hạn', async ({ page }, testInfo) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/me/tasks')
    await page.getByRole('button', { name: 'Dịch phụ đề clip biểu diễn', exact: true }).click()
    const detail = await detailPage(page, 'Dịch phụ đề clip biểu diễn')
    await expect(detail.getByText('(quá hạn)')).toBeAttached()
    await expect(detail.getByText('Từng quá hạn 1 lần; đổi hạn không xóa các mốc này.')).toBeVisible()
    await expect(detail.getByText(/^Hệ thống ghi nhận quá hạn \(hạn 21:00 \d{2}\/\d{2}\/\d{4}\)$/)).toBeVisible()
    await snap(page, testInfo, 'taskOverdueHistory')
    await goBack(page)

    // Việc hạn ngày mai nằm trong khoảng nhắc 1 ngày của CLB.
    await page.getByRole('button', { name: 'Danh sách' }).click()
    await expect(page.getByText('Sắp đến hạn', { exact: true }).first()).toBeVisible()
  })

  test('thành viên thường không thấy nút giao việc', async ({ page }) => {
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await expect(page.getByRole('heading', { name: 'Công việc' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Giao việc' })).toHaveCount(0)
  })

  test('giao diện tối', async ({ page }, testInfo) => {
    await useDarkTheme(page)
    await loginAs(page, 'bao.tran@demo.test')
    await page.goto('/me/tasks')
    await expect(page.getByText('Soạn hợp âm bài mở màn').first()).toBeVisible()
    await snap(page, testInfo, 'myTasksDark')
  })

  test('khối lượng việc theo người: chủ nhiệm xem toàn CLB và từng ban, trưởng ban chỉ thấy ban mình (FR-TASK-08)', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await page.getByRole('tab', { name: 'Khối lượng theo người' }).click()
    const club = page.getByRole('region', { name: 'Khối lượng việc: Toàn CLB' })
    await expect(club).toBeVisible()
    await expect(club.getByText('Đặng Khánh Linh').filter({ visible: true }).first()).toBeVisible()
    await snap(page, testInfo, 'workloadClub')
    const filters = await openFilters(page)
    await filters.getByRole('combobox', { name: 'Phạm vi' }).selectOption({ label: 'Ban Truyền thông' })
    await expect(page.getByRole('region', { name: 'Khối lượng việc: Ban Truyền thông' })).toBeVisible()
    await filters.getByRole('combobox', { name: 'Phạm vi' }).selectOption({ label: 'Sự kiện Đêm nhạc Mùa đông' })
    await closeFilters(page)
    const winter = page.getByRole('region', { name: 'Khối lượng việc: Sự kiện Đêm nhạc Mùa đông' })
    await expect(winter.getByText('Trưởng BTC').filter({ visible: true }).first()).toBeVisible()
    await snap(page, testInfo, 'workloadEvent')

    await switchUser(page, 'Nguyễn Minh Anh', 'linh.dang@demo.test')
    await openNavLink(page, 'Công việc')
    await page.getByRole('tab', { name: 'Khối lượng theo người' }).click()
    await expect(page.getByRole('region', { name: 'Khối lượng việc: Ban Truyền thông' })).toBeVisible()
    await expect(page.getByRole('button', { name: /^Bộ lọc/ })).toHaveCount(0)

    await switchUser(page, 'Đặng Khánh Linh', 'ha.le@demo.test')
    await openNavLink(page, 'Công việc')
    await expect(page.getByRole('heading', { name: 'Công việc', level: 1 })).toBeVisible()
    await expect(page.getByRole('tab', { name: 'Khối lượng theo người' })).toHaveCount(0)
  })

  test('timeline tiến độ: thanh việc, mũi tên việc tiền đề, bấm thanh mở chi tiết (FR-TASK-10)', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await page.getByRole('tab', { name: 'Timeline' }).click()
    const chart = page.getByRole('region', { name: 'Timeline: Toàn CLB' })
    await expect(chart).toBeVisible()
    const poster = chart.getByRole('button', { name: /^Thiết kế poster Đêm nhạc Mùa đông: Đang làm/ })
    await expect(poster).toBeVisible()
    await expect(chart.locator('[data-arrow="t-poster->t-invite"]')).toHaveCount(1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth)).toBe(true)
    await snap(page, testInfo, 'taskTimeline')

    await poster.click()
    const detail = await detailPage(page, 'Thiết kế poster Đêm nhạc Mùa đông')
    await expect(detail.getByText('Việc đang chờ việc này')).toBeVisible()
    await goBack(page)
    await expect(page.getByRole('region', { name: 'Timeline: Toàn CLB' })).toBeVisible()

    await page.getByRole('group', { name: 'Khoảng thời gian' }).getByRole('button', { name: 'Tháng' }).click()
    await expect(page.getByRole('button', { name: 'Tháng', exact: true })).toHaveAttribute('aria-pressed', 'true')
    await expect(chart.getByRole('button', { name: /^Thiết kế poster Đêm nhạc Mùa đông:/ })).toBeVisible()
    const rangeLabel = page.getByText(/^\d{2}\/\d{2}\/\d{4} – \d{2}\/\d{2}\/\d{4}$/)
    for (let step = 0; step < 2; step += 1) {
      const previousRange = await rangeLabel.textContent()
      await page.getByRole('button', { name: 'Khoảng sau' }).click()
      await expect(rangeLabel).not.toHaveText(previousRange ?? '')
    }
    await expect(page.getByText('Không có việc nào trong khoảng này')).toBeVisible()
    await page.getByRole('button', { name: 'Hôm nay', exact: true }).click()
    await expect(chart.getByRole('button', { name: /^Thiết kế poster Đêm nhạc Mùa đông:/ })).toBeVisible()

    await switchUser(page, 'Nguyễn Minh Anh', 'ha.le@demo.test')
    await openNavLink(page, 'Công việc')
    await expect(page.getByRole('heading', { name: 'Công việc', level: 1 })).toBeVisible()
    await expect(page.getByRole('tab', { name: 'Timeline' })).toHaveCount(0)
  })

  test('xuất timeline ra Excel và ảnh PNG theo khoảng, bộ lọc đang xem (FR-TASK-10, FR-RPT-07)', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await page.getByRole('tab', { name: 'Timeline' }).click()
    await expect(page.getByRole('region', { name: 'Timeline: Toàn CLB' })).toBeVisible()

    await page.getByRole('button', { name: 'Xuất' }).click()
    const excel = page.waitForEvent('download')
    await page.getByRole('menuitem', { name: 'Excel (.xlsx)' }).click()
    expect((await excel).suggestedFilename()).toMatch(/^timeline-cong-viec-.*\.xlsx$/)

    await page.getByRole('button', { name: 'Xuất' }).click()
    const image = page.waitForEvent('download')
    await page.getByRole('menuitem', { name: 'Ảnh (.png)' }).click()
    const png = await image
    expect(png.suggestedFilename()).toMatch(/^timeline-cong-viec-\d{4}-\d{2}-\d{2}-\d{4}-\d{2}-\d{2}\.png$/)
    expect(statSync(await png.path()).size).toBeGreaterThan(10_000)
  })

  test('người giao kéo đầu cuối thanh timeline để lùi hạn, nhập lý do rồi lưu (FR-TASK-05, FR-TASK-10)', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar/tasks')
    await page.getByRole('tab', { name: 'Timeline' }).click()
    const chart = page.getByRole('region', { name: 'Timeline: Toàn CLB' })
    const bar = chart.getByRole('button', { name: /^Soạn hợp âm bài mở màn:/ })
    await expect(bar).toBeVisible()
    const handle = chart.locator('[data-drag-handle="t-chords:end"]')
    if (testInfo.project.name === 'mobile360') {
      await expect(chart.locator('[data-drag-handle]')).toHaveCount(0)
      return
    }
    await expect(chart.locator('[data-drag-handle^="t-sponsor:"]')).toHaveCount(0)

    const label = (await bar.getAttribute('aria-label')) ?? ''
    const [, time, day, month, year] = /hạn (\d{2}:\d{2}) (\d{2})\/(\d{2})\/(\d{4})/.exec(label) ?? []
    const shifted = new Date(Date.UTC(Number(year), Number(month) - 1, Number(day) + 2))
    const expected = `hạn ${time} ${String(shifted.getUTCDate()).padStart(2, '0')}/${String(shifted.getUTCMonth() + 1).padStart(2, '0')}/${shifted.getUTCFullYear()}`

    const column = await chart.locator('[data-day]').first().boundingBox()
    const box = await handle.boundingBox()
    if (!column || !box) throw new Error('Không đo được timeline')
    await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2)
    await page.mouse.down()
    await page.mouse.move(box.x + box.width / 2 + column.width, box.y + box.height / 2, { steps: 4 })
    await page.mouse.move(box.x + box.width / 2 + column.width * 2, box.y + box.height / 2, { steps: 4 })
    await page.mouse.up()

    const dialog = page.getByRole('dialog', { name: 'Đổi thời gian' })
    await expect(dialog).toBeVisible()
    await expect(dialog.getByText('Soạn hợp âm bài mở màn')).toBeVisible()
    await dialog.getByRole('button', { name: 'Lưu thời gian' }).click()
    await expect(dialog.getByText(/Vui lòng nhập ít nhất/)).toBeVisible()
    await dialog.getByRole('textbox', { name: /Lý do/ }).fill('Chờ bản phối của trưởng ban nên lùi 2 ngày.')
    await snap(page, testInfo, 'timelineReschedule', { fullPage: false })
    await dialog.getByRole('button', { name: 'Lưu thời gian' }).click()
    await expect(dialog).toHaveCount(0)
    await expect(page.getByText('Đã đổi thời gian công việc.')).toBeVisible()
    await expect(chart.getByRole('button', { name: new RegExp(`^Soạn hợp âm bài mở màn:.*${expected}`) })).toBeVisible()

    await page.mouse.move(1, 1)
    await expect(page.getByText('Đã đổi thời gian công việc.')).toBeHidden({ timeout: 10_000 })
    await handle.scrollIntoViewIfNeeded()
    const moved = await handle.boundingBox()
    if (!moved) throw new Error('Không thấy tay nắm')
    await page.mouse.move(moved.x + moved.width / 2, moved.y + moved.height / 2)
    await page.mouse.down()
    const lastDay = await chart.locator('[data-day]').last().boundingBox()
    if (!lastDay) throw new Error('Không đo được ngày cuối')
    await page.mouse.move(lastDay.x + lastDay.width * 1.5, moved.y + moved.height / 2, { steps: 8 })
    await expect(handle).toHaveCount(1)
    await page.mouse.up()
    await expect(dialog).toBeVisible()
    await expect(dialog.getByText(/Hạn/)).toBeVisible()
    await dialog.getByRole('button', { name: 'Hủy bỏ' }).click()
    await expect(dialog).toHaveCount(0)
    await expect(chart.getByRole('button', { name: new RegExp(`^Soạn hợp âm bài mở màn:.*${expected}`) })).toBeVisible()
    await expect(handle).toBeVisible()
  })

  test('hạ ngưỡng quá tải rồi giao thêm việc: thấy cảnh báo, vẫn giao được (FR-TASK-09)', async ({ page }, testInfo) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.goto('/clubs/c-guitar')
    await page.getByRole('button', { name: 'Quản lý CLB' }).click()
    await page.getByRole('menuitem', { name: 'Tham số CLB' }).click()
    const settings = page.getByRole('dialog', { name: 'Tham số CLB' })
    await expect(settings.getByRole('textbox', { name: 'Ngưỡng quá tải' })).toHaveValue('5')
    await settings.getByRole('textbox', { name: 'Ngưỡng quá tải' }).fill('1')
    await settings.getByRole('button', { name: 'Lưu tham số' }).click()
    await settleToast(page, 'Đã lưu tham số CLB.')

    await openNavLink(page, 'Công việc')
    const assign = async (title: string) => {
      await page.getByRole('button', { name: 'Giao việc' }).click()
      const sheet = page.getByRole('dialog', { name: 'Giao việc' })
      await sheet.getByRole('textbox', { name: 'Tên việc' }).fill(title)
      await sheet.getByRole('combobox', { name: 'Thuộc ban / tiểu ban' }).selectOption({ label: 'Ban Hậu cần' })
      await sheet.getByRole('combobox', { name: 'Người chính' }).selectOption({ label: 'Võ Ngọc Mai' })
      await sheet.getByRole('button', { name: '1 tuần' }).click()
      return sheet
    }
    const first = await assign('Mượn loa cho buổi tập')
    await first.getByRole('button', { name: 'Giao việc' }).click()
    await settleToast(page, 'Đã giao “Mượn loa cho buổi tập” cho Võ Ngọc Mai.')

    const second = await assign('Kiểm kê dây đàn dự phòng')
    await expect(second.getByText(/Võ Ngọc Mai đang làm \d+ việc; giao thêm sẽ vượt ngưỡng 1 việc của CLB/)).toBeVisible()
    await snap(page, testInfo, 'taskOverloadWarning', { fullPage: false })
    await second.getByRole('button', { name: 'Giao việc' }).click()
    await expect(page.getByText('Đã giao “Kiểm kê dây đàn dự phòng” cho Võ Ngọc Mai.')).toBeVisible()
  })

  test('người chính bình luận kèm tệp; người giao tải tệp rồi ẩn bình luận (FR-TASK-07)', async ({ page }, testInfo) => {
    const goTo = (path: string) =>
      page.evaluate((target) => {
        window.history.pushState({}, '', target)
        window.dispatchEvent(new PopStateEvent('popstate'))
      }, path)
    await loginAs(page, 'ha.le@demo.test')
    await page.goto('/me/tasks')
    await page.getByRole('button', { name: 'Thiết kế poster Đêm nhạc Mùa đông', exact: true }).click()
    const detail = await detailPage(page, 'Thiết kế poster Đêm nhạc Mùa đông')
    const comments = detail.getByRole('region', { name: /^Bình luận/ })
    await comments.getByRole('button', { name: 'Gửi bình luận' }).click()
    await expect(comments.getByText('Nhập nội dung bình luận.')).toBeVisible()
    await comments.getByRole('textbox', { name: 'Viết bình luận' }).fill('Gửi bản phác thảo đầu tiên, mọi người góp ý nhé.')
    await comments.locator('input[type="file"]').setInputFiles({ name: 'phac-thao.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 phac thao') })
    await comments.getByRole('button', { name: 'Gửi bình luận' }).click()
    await expect(comments.getByRole('list', { name: 'Danh sách bình luận' }).getByText('Gửi bản phác thảo đầu tiên', { exact: false })).toBeVisible()
    await expect(comments.getByRole('heading', { name: 'Bình luận (1)' })).toBeVisible()
    await snap(page, testInfo, 'taskComments', { fullPage: false })
    // switchUser chờ quay về /clubs sau khi đăng nhập lại.
    await goTo('/clubs')

    await switchUser(page, 'Lê Thu Hà', 'linh.dang@demo.test')
    await goTo('/clubs/c-guitar/tasks')
    await page.getByRole('button', { name: 'Thiết kế poster Đêm nhạc Mùa đông', exact: true }).click()
    const download = page.waitForEvent('download')
    await comments.getByRole('button', { name: 'Tải phac-thao.pdf' }).click()
    expect((await download).suggestedFilename()).toBe('phac-thao.pdf')
    await comments.getByRole('button', { name: 'Ẩn bình luận của Lê Thu Hà' }).click()
    await page.getByRole('dialog', { name: 'Ẩn bình luận?' }).getByRole('button', { name: 'Ẩn bình luận' }).click()
    await settleToast(page, 'Đã ẩn bình luận.')
    await expect(comments.getByText(/Bình luận đã được Đặng Khánh Linh ẩn lúc/)).toBeVisible()
    await expect(comments.getByText('Gửi bản phác thảo đầu tiên', { exact: false })).toHaveCount(0)
  })
})
