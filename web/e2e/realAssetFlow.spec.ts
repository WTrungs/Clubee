import type { Browser } from '@playwright/test'
import { apiWrite, expect, test, type Account } from './realFixtures.ts'
import { expectNoHorizontalScroll, loginAs, openNavLink, settleToast, snap, switchUser } from './helpers.ts'

const PNG_1PX = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==', 'base64')

async function requestLoan(browser: Browser, baseURL: string | undefined, account: Account, clubId: string, assetId: string, quantity: number) {
  const context = await browser.newContext({ baseURL })
  try {
    const page = await context.newPage()
    await loginAs(page, account.email, account.password)
    const today = Date.now() + 7 * 3600_000
    return await apiWrite<{ id: string; version: number }>(page, `/clubs/${clubId}/assets/${assetId}/loans`, {
      quantity, purpose: 'Mượn tài sản cho hoạt động kiểm thử.',
      borrowOn: new Date(today).toISOString().slice(0, 10),
      dueOn: new Date(today + 2 * 86_400_000).toISOString().slice(0, 10),
      programType: null, programId: null,
    })
  } finally {
    await context.close()
  }
}

test.describe('Tài sản với API thật', () => {
  test('chủ nhiệm nhập tài sản, đổi số chiếc hỏng kèm lý do, xem lịch sử; thành viên không thấy giá trị', async ({ page, account, club, member }, testInfo) => {
    await openNavLink(page, 'Tài sản')
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'assetCatalog')
    await page.getByRole('button', { name: 'Thêm tài sản' }).click()
    const form = page.getByRole('dialog', { name: 'Thêm tài sản' })
    await form.getByRole('textbox', { name: 'Tên tài sản' }).fill('Bộ đèn sân khấu')
    await form.getByRole('combobox', { name: 'Loại' }).selectOption('AUDIO_LIGHTING')
    await form.getByRole('textbox', { name: 'Giá trị mỗi chiếc' }).fill('800000')
    await form.getByRole('textbox', { name: 'Tốt' }).fill('4')
    await form.getByRole('combobox', { name: 'Vị trí lưu trữ' }).selectOption('Kho CLB, tầng trệt')
    await snap(page, testInfo, 'assetForm', { fullPage: false })
    await form.getByRole('button', { name: 'Thêm tài sản' }).click()
    await settleToast(page, 'Đã thêm tài sản.')

    const detail = page.getByRole('dialog', { name: 'Bộ đèn sân khấu' })
    await expect(detail.getByText('Tốt 4')).toBeVisible()
    await expect(detail.getByText('800.000 đ')).toBeVisible()
    await detail.getByRole('button', { name: 'Sửa' }).click()
    const edit = page.getByRole('dialog', { name: 'Sửa tài sản' })
    await edit.getByRole('textbox', { name: 'Tốt' }).fill('3')
    await edit.getByRole('textbox', { name: 'Hỏng' }).fill('1')
    await edit.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(edit.getByText(/Ghi lý do đổi số chiếc/)).toBeVisible()
    await edit.getByRole('textbox', { name: 'Lý do đổi số chiếc' }).fill('Một bộ bị chập dây khi tập.')
    await edit.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await settleToast(page, 'Đã lưu tài sản.')
    const history = detail.getByRole('list', { name: 'Lịch sử tài sản' })
    await expect(history.getByText('Tốt 4 → 3, Hỏng 0 → 1')).toBeVisible()
    await expect(history.getByText('Một bộ bị chập dây khi tập.')).toBeVisible()
    await snap(page, testInfo, 'assetDetailHistory', { fullPage: false })
    await detail.getByRole('button', { name: 'Đóng' }).click()

    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Tài sản')
    await expect(page.getByRole('button', { name: 'Thêm tài sản' })).toHaveCount(0)
    await page.getByRole('button', { name: 'Bộ đèn sân khấu' }).click()
    const memberView = page.getByRole('dialog', { name: 'Bộ đèn sân khấu' })
    await expect(memberView.getByText('Còn 3 chiếc mượn được')).toBeVisible()
    await expect(memberView.getByText('800.000 đ')).toHaveCount(0)
    await expect(memberView.getByRole('list', { name: 'Lịch sử tài sản' })).toHaveCount(0)
  })

  test('thành viên xin mượn, vượt số mượn được bị chặn; chủ nhiệm duyệt và giao, rồi nhận trả đủ', async ({ page, browser, baseURL, account, club, member, secondMember }, testInfo) => {
    test.slow()
    const asset = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/assets`, {
      name: 'Loa kéo di động', category: 'AUDIO_LIGHTING', unitValue: 800000,
      location: 'Kho CLB, tầng trệt', custodianId: null, note: '',
      quantities: { good: 2, damaged: 0, lost: 0, disposed: 0 },
    })
    await requestLoan(browser, baseURL, secondMember, club.id, asset.id, 1)
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Tài sản')
    await page.getByRole('button', { name: 'Loa kéo di động' }).click()
    await page.getByRole('dialog', { name: 'Loa kéo di động' }).getByRole('button', { name: 'Mượn' }).click()
    const request = page.getByRole('dialog', { name: 'Mượn Loa kéo di động' })
    await request.getByRole('textbox', { name: 'Số chiếc' }).fill('3')
    await request.getByRole('textbox', { name: 'Mục đích' }).fill('Biểu diễn ở ngày hội tân sinh viên.')
    await request.getByRole('button', { name: 'Gửi yêu cầu' }).click()
    await expect(request.getByText('CLB chỉ có 2 chiếc Tốt.')).toBeVisible()
    await request.getByRole('textbox', { name: 'Số chiếc' }).fill('1')
    await snap(page, testInfo, 'assetLoanRequest', { fullPage: false })
    await request.getByRole('button', { name: 'Gửi yêu cầu' }).click()
    await settleToast(page, 'Đã gửi yêu cầu mượn. Người quản lý tài sản sẽ duyệt và giao.')
    await page.getByRole('dialog', { name: 'Loa kéo di động' }).getByRole('button', { name: 'Đóng' }).click()
    await page.getByRole('tab', { name: 'Lượt mượn của tôi' }).click()
    const loanName = `1 Loa kéo di động của ${member.fullName}`
    const mine = page.getByRole('list', { name: 'Lượt mượn' }).getByRole('article', { name: loanName })
    await expect(mine.getByText('Chờ duyệt', { exact: true })).toBeVisible()
    await expect(mine.getByText('Việc riêng')).toBeVisible()
    await expect(mine.getByText(/Ưu tiên/)).toHaveCount(0)

    await switchUser(page, member.fullName, account.email, account.password)
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Tài sản')
    await page.getByRole('tab', { name: 'Lượt mượn' }).click()
    const card = page.getByRole('list', { name: 'Lượt mượn' }).getByRole('article', { name: loanName })
    await expect(card.getByText('Ưu tiên 2/2')).toBeVisible()
    await snap(page, testInfo, 'assetLoans')
    await card.getByRole('button', { name: 'Duyệt và giao' }).click()
    await settleToast(page, `Đã giao 1 Loa kéo di động cho ${member.fullName}.`)
    await expect(card.getByText('Đang mượn', { exact: true })).toBeVisible()
    await card.getByRole('button', { name: 'Nhận trả' }).click()
    const receive = page.getByRole('dialog', { name: 'Nhận trả tài sản' })
    await expect(receive.getByRole('textbox', { name: 'Tốt' })).toHaveValue('1')
    await receive.getByRole('button', { name: 'Nhận trả' }).click()
    await settleToast(page, 'Đã nhận trả tài sản.')
    await expect(card.getByText('Đã trả', { exact: true })).toBeVisible()
    await expect(card.getByText('Tốt 1')).toBeVisible()
  })

  test('danh mục và lượt mượn quá hạn từ dữ liệu nền', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    await openNavLink(page, 'Tài sản')
    await expect(page.getByRole('button', { name: 'Đàn Guitar Acoustic Yamaha F310' })).toBeVisible()
    await page.getByRole('tab', { name: 'Lượt mượn' }).click()
    const overdue = page.getByRole('article', { name: '1 Đàn Guitar Acoustic Yamaha F310 của Lý Tuấn Kiệt' })
    await expect(overdue.getByText('Quá hạn', { exact: true })).toBeVisible()
  })

  test('nhận trả có 1 chiếc hỏng kèm ảnh thành sự cố; số Hỏng tăng (FR-AST-04)', async ({ page, browser, baseURL, club, member }, testInfo) => {
    const asset = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/assets`, {
      name: 'Đàn guitar kiểm thử', category: 'INSTRUMENT', unitValue: 800000,
      location: 'Kho CLB, tầng trệt', custodianId: null, note: '',
      quantities: { good: 2, damaged: 1, lost: 0, disposed: 0 },
    })
    const loan = await requestLoan(browser, baseURL, member, club.id, asset.id, 2)
    await apiWrite(page, `/clubs/${club.id}/asset-loans/${loan.id}/approval`, { version: loan.version, acknowledgeConflicts: false })
    await page.goto(`/clubs/${club.id}/assets?tab=loans&loan=${loan.id}`)
    const detail = page.getByRole('article', { name: `2 Đàn guitar kiểm thử của ${member.fullName}` })
    await expect(detail).toHaveAttribute('aria-current', 'true')
    await detail.getByRole('button', { name: 'Nhận trả' }).click()
    const receive = page.getByRole('dialog', { name: 'Nhận trả tài sản' })
    await receive.getByRole('textbox', { name: 'Tốt' }).fill('1')
    await receive.getByRole('textbox', { name: 'Hỏng' }).fill('1')
    await receive.getByRole('textbox', { name: 'Mô tả chiếc hỏng, mất' }).fill('Gãy cần đàn khi vận chuyển.')
    await receive.getByRole('combobox', { name: 'Hướng xử lý' }).selectOption('COMPENSATE')
    await receive.getByLabel('Chọn ảnh sự cố').setInputFiles({ name: 'hong.png', mimeType: 'image/png', buffer: PNG_1PX })
    await expect(receive.getByRole('img', { name: 'hong.png' })).toBeVisible()
    await snap(page, testInfo, 'assetReturnIncident', { fullPage: false })
    await receive.getByRole('button', { name: 'Nhận trả' }).click()
    await settleToast(page, 'Đã nhận trả tài sản.')
    await detail.getByRole('link', { name: 'Xem 1 sự cố của lượt này' }).click()
    const incidents = page.getByRole('list', { name: 'Sự cố' })
    await expect(incidents.getByText('Gãy cần đàn khi vận chuyển.')).toBeVisible()
    await expect(incidents.getByText(/Hướng xử lý: Người mượn đền bù/)).toBeVisible()
    await expect(incidents.getByRole('img', { name: 'Ảnh 1 của sự cố' })).toBeVisible()
    await snap(page, testInfo, 'assetIncidents')
    await page.getByRole('tab', { name: 'Danh mục' }).click()
    await page.getByRole('button', { name: 'Đàn guitar kiểm thử' }).click()
    await expect(page.getByRole('dialog', { name: 'Đàn guitar kiểm thử' }).getByText('Hỏng 2')).toBeVisible()
  })

  test('mượn cho sự kiện tự điền ngày, rút yêu cầu và xử lý lượt thiếu tài sản', async ({ page, browser, baseURL, account, club, member, secondMember }, testInfo) => {
    test.slow()
    const start = Date.now() + 7 * 86_400_000
    await apiWrite(page, `/clubs/${club.id}/events`, {
      name: 'Sự kiện kiểm thử mượn tài sản', description: 'Sự kiện cho kiểm thử.',
      startAt: new Date(start).toISOString(), endAt: new Date(start + 3600_000).toISOString(),
      format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: null,
      registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: null,
    })
    const asset = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/assets`, {
      name: 'Loa kiểm thử', category: 'AUDIO_LIGHTING', unitValue: 800000,
      location: 'Kho CLB, tầng trệt', custodianId: null, note: '',
      quantities: { good: 2, damaged: 0, lost: 0, disposed: 0 },
    })
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Tài sản')
    await page.getByRole('button', { name: 'Loa kiểm thử' }).click()
    await page.getByRole('dialog', { name: 'Loa kiểm thử' }).getByRole('button', { name: 'Mượn' }).click()
    const request = page.getByRole('dialog', { name: 'Mượn Loa kiểm thử' })
    const program = request.getByRole('combobox', { name: 'Mượn cho' })
    const event = program.getByRole('option', { name: /^Sự kiện: Sự kiện kiểm thử mượn tài sản/ })
    await expect(event).toHaveCount(1)
    await program.selectOption({ label: (await event.textContent()) ?? '' })
    const day = await request.getByRole('textbox', { name: 'Hạn trả' }).inputValue()
    await expect(request.getByRole('textbox', { name: 'Ngày mượn' })).toHaveValue(day)
    await request.getByRole('textbox', { name: 'Mục đích' }).fill('Đệm nhịp cho tiết mục mở màn.')
    await snap(page, testInfo, 'assetLoanProgram', { fullPage: false })
    await request.getByRole('button', { name: 'Gửi yêu cầu' }).click()
    await settleToast(page, 'Đã gửi yêu cầu mượn. Người quản lý tài sản sẽ duyệt và giao.')
    await page.getByRole('dialog', { name: 'Loa kiểm thử' }).getByRole('button', { name: 'Đóng' }).click()
    await page.getByRole('tab', { name: 'Lượt mượn của tôi' }).click()
    const mine = page.getByRole('article', { name: `1 Loa kiểm thử của ${member.fullName}` })
    await expect(mine.getByText('Sự kiện: Sự kiện kiểm thử mượn tài sản')).toBeVisible()
    await mine.getByRole('button', { name: 'Rút yêu cầu' }).click()
    await page.getByRole('dialog', { name: 'Rút yêu cầu mượn' }).getByRole('button', { name: 'Rút yêu cầu' }).click()
    await settleToast(page, 'Đã rút yêu cầu mượn.')
    await expect(mine.getByText('Đã rút', { exact: true })).toBeVisible()

    await switchUser(page, member.fullName, account.email, account.password)
    await requestLoan(browser, baseURL, secondMember, club.id, asset.id, 2)
    const waiting = await requestLoan(browser, baseURL, member, club.id, asset.id, 1)
    await page.goto(`/clubs/${club.id}/assets?tab=loans&loan=${waiting.id}`)
    const later = page.getByRole('article', { name: `1 Loa kiểm thử của ${member.fullName}` }).filter({ hasText: 'Chờ duyệt' })
    await expect(later).toHaveAttribute('aria-current', 'true')
    await expect(later.getByText('Ưu tiên 2/2')).toBeVisible()
    await expect(later.getByText('Không đủ', { exact: true })).toBeVisible()
    await expect(later.getByRole('list', { name: 'Lượt đang giữ món' }).getByText(new RegExp(`${secondMember.fullName} - 2 chiếc`))).toBeVisible()
    await snap(page, testInfo, 'assetLoanNotEnough')
    await later.getByRole('button', { name: 'Duyệt, giữ món' }).click()
    const confirm = page.getByRole('dialog', { name: 'Duyệt trước lượt ưu tiên hơn?' })
    await expect(confirm.getByText(new RegExp(`${secondMember.fullName} - 2 chiếc`))).toBeVisible()
    await confirm.getByRole('button', { name: 'Hủy bỏ' }).click()
    await later.getByRole('button', { name: 'Từ chối' }).click()
    const reject = page.getByRole('dialog', { name: 'Từ chối yêu cầu mượn' })
    await expect(reject.getByRole('textbox', { name: 'Lý do' })).toHaveValue('Không đủ số lượng trong khoảng ngày này.')
    await reject.getByRole('button', { name: 'Từ chối' }).click()
    await settleToast(page, 'Đã từ chối yêu cầu mượn.')
    await expect(later.getByText('Bị từ chối', { exact: true })).toBeVisible()
    await expectNoHorizontalScroll(page)
  })
})
