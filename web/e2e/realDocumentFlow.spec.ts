import type { Page } from '@playwright/test'
import { apiWrite, expect, test, type Account, type Club, type Member } from './realFixtures.ts'
import { closeFilters, expectNoHorizontalScroll, openFilters, settleToast, snap, switchUser } from './helpers.ts'

const PDF_NAME = 'Bien_ban_hop_ban_chu_nhiem_thang_11_2026_ban_cuoi_cung_da_duyet.pdf'

async function prepareEvent(page: Page, club: Club, account: Account, lead: Member): Promise<string> {
  const start = Date.now() + 7 * 86_400_000
  const event = await apiWrite<{ id: string; version: number }>(page, `/clubs/${club.id}/events`, {
    name: 'Sự kiện tài liệu kiểm thử', description: 'Sự kiện dành cho kiểm thử tài liệu.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 20,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: lead.id,
  })
  await apiWrite(page, `/clubs/${club.id}/events/${event.id}/transitions`, { action: 'OPEN_REGISTRATION', version: event.version })
  await switchUser(page, account.fullName, lead.email, lead.password)
  await page.goto(`/clubs/${club.id}/documents`)
  return event.id
}

async function uploadDocument(page: Page, club: Club, eventId: string, title: string, visibility: 'CLUB' | 'OWNER') {
  await page.getByRole('button', { name: 'Tải lên' }).click()
  const sheet = page.getByRole('dialog', { name: 'Tải tài liệu lên' })
  await sheet.locator('input[type="file"]').setInputFiles({ name: PDF_NAME, mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4\nTài liệu kiểm thử') })
  await expect(sheet.getByText(PDF_NAME)).toBeVisible()
  await sheet.getByRole('textbox', { name: 'Tên tài liệu' }).fill(title)
  await sheet.getByRole('combobox', { name: 'Nơi sở hữu' }).selectOption(`EVENT:${eventId}`)
  await sheet.getByRole('textbox', { name: 'Nhãn' }).fill('biên bản, kiểm thử')
  await sheet.getByRole('radio', { name: visibility === 'OWNER' ? /Nơi sở hữu/ : /Toàn CLB/ }).check()
  const saved = page.waitForResponse((response) => response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/v1/clubs/${club.id}/documents`)
  await sheet.getByRole('button', { name: 'Tải lên' }).click()
  const response = await saved
  expect(response.status()).toBe(201)
  const document = await response.json() as { id: string; owner: { id: string }; visibility: string }
  expect(document).toMatchObject({ owner: { id: eventId }, visibility })
  await settleToast(page, `Đã tải lên “${title}”.`)
  return document.id
}

test.describe('Tài liệu với API thật', () => {
  test('trưởng BTC tải lên và tải xuống, người ngoài BTC chỉ thấy tài liệu toàn CLB', async ({ page, club, account, member, otherDepartmentMember }, testInfo) => {
    test.slow()
    const eventId = await prepareEvent(page, club, account, member)
    const title = 'Biên bản của BTC'
    const id = await uploadDocument(page, club, eventId, title, 'OWNER')
    const download = page.waitForEvent('download')
    await page.getByRole('button', { name: `Tải xuống ${title}` }).filter({ visible: true }).click()
    expect((await download).suggestedFilename()).toBe(PDF_NAME)
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'realRestrictedDocuments')
    await uploadDocument(page, club, eventId, 'Thông báo toàn CLB', 'CLUB')

    await switchUser(page, member.fullName, otherDepartmentMember.email, otherDepartmentMember.password)
    await page.goto(`/clubs/${club.id}/documents`)
    await expect(page.getByRole('button', { name: 'Thông báo toàn CLB', exact: true }).filter({ visible: true })).toBeVisible()
    await expect(page.getByRole('button', { name: title, exact: true })).toHaveCount(0)
    await expect(page.getByRole('button', { name: 'Tải lên' })).toHaveCount(0)
    expect((await page.request.get(`/api/v1/clubs/${club.id}/documents/${id}/file`)).status()).toBe(403)
  })

  test('tải phiên bản mới, tải lại bản cũ và thành viên xem lịch sử', async ({ page, club, account, member, secondMember }, testInfo) => {
    test.slow()
    const eventId = await prepareEvent(page, club, account, member)
    const title = 'Kế hoạch truyền thông kiểm thử'
    await uploadDocument(page, club, eventId, title, 'CLUB')
    await page.getByRole('button', { name: title, exact: true }).filter({ visible: true }).click()
    const detail = page.getByRole('dialog', { name: title })
    await expect(detail.getByRole('heading', { name: 'Phiên bản (1)' })).toBeVisible()
    await detail.getByRole('button', { name: 'Tải phiên bản mới' }).click()
    const dialog = page.getByRole('dialog', { name: 'Tải bản 2' })
    await dialog.locator('input[type="file"]').setInputFiles({
      name: 'ke-hoach-v2.docx', mimeType: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
      buffer: Buffer.from('PK\x03\x04ban 2'),
    })
    await dialog.getByRole('textbox', { name: 'Ghi chú thay đổi' }).fill('Thêm lịch đăng bài tuần cuối.')
    await dialog.getByRole('button', { name: 'Tải lên' }).click()
    await settleToast(page, `Đã tải lên bản 2 của “${title}”.`)
    const versions = detail.getByRole('list', { name: 'Các phiên bản' })
    await expect(versions.getByRole('listitem')).toHaveCount(2)
    await expect(versions.getByRole('listitem').first()).toContainText('Hiện hành')
    await expect(versions.getByRole('listitem').first()).toContainText('Thêm lịch đăng bài tuần cuối.')
    const download = page.waitForEvent('download')
    await detail.getByRole('button', { name: `Tải xuống bản 1 của ${title}` }).click()
    expect((await download).suggestedFilename()).toBe(PDF_NAME)
    await snap(page, testInfo, 'realDocumentVersions', { fullPage: false })
    await page.keyboard.press('Escape')
    await switchUser(page, member.fullName, secondMember.email, secondMember.password)
    await page.goto(`/clubs/${club.id}/documents`)
    await page.getByRole('button', { name: title, exact: true }).filter({ visible: true }).click()
    await expect(detail.getByRole('heading', { name: 'Phiên bản (2)' })).toBeVisible()
    await expect(detail.getByRole('button', { name: 'Tải phiên bản mới' })).toHaveCount(0)
  })

  test('trưởng BTC ẩn tài liệu, thành viên mất quyền xem và ban chủ nhiệm khôi phục', async ({ page, club, account, member, otherDepartmentMember }, testInfo) => {
    test.slow()
    const eventId = await prepareEvent(page, club, account, member)
    const title = 'Kế hoạch cần ẩn'
    const id = await uploadDocument(page, club, eventId, title, 'CLUB')
    await page.getByRole('button', { name: title, exact: true }).filter({ visible: true }).click()
    await page.getByRole('dialog', { name: title }).getByRole('button', { name: 'Ẩn tài liệu' }).click()
    const reason = page.getByRole('dialog', { name: 'Ẩn tài liệu' })
    await reason.getByRole('textbox', { name: 'Lý do ẩn' }).fill('Đã thay bằng kế hoạch mới.')
    await reason.getByRole('button', { name: 'Ẩn tài liệu' }).click()
    await settleToast(page, `Đã ẩn “${title}”. Ban chủ nhiệm khôi phục được khi cần.`)
    await expect(page.getByRole('button', { name: title, exact: true })).toHaveCount(0)
    await switchUser(page, member.fullName, otherDepartmentMember.email, otherDepartmentMember.password)
    await page.goto(`/clubs/${club.id}/documents`)
    await expect(page.getByRole('heading', { name: 'Tài liệu', level: 1 })).toBeVisible()
    await expect(page.getByRole('button', { name: title, exact: true })).toHaveCount(0)
    expect((await page.request.get(`/api/v1/clubs/${club.id}/documents/${id}/file`)).status()).toBe(403)
    await switchUser(page, otherDepartmentMember.fullName, account.email, account.password)
    await page.goto(`/clubs/${club.id}/documents`)
    await (await openFilters(page)).getByRole('button', { name: 'Tài liệu đã ẩn' }).click()
    await closeFilters(page)
    await expect(page.getByText(`Đã ẩn bởi ${member.fullName}`, { exact: false }).filter({ visible: true }).first()).toContainText('Đã thay bằng kế hoạch mới.')
    await snap(page, testInfo, 'realHiddenDocuments')
    await page.getByRole('button', { name: `Khôi phục ${title}` }).filter({ visible: true }).click()
    await page.getByRole('dialog', { name: 'Khôi phục tài liệu' }).getByRole('button', { name: 'Khôi phục' }).click()
    await settleToast(page, `Đã khôi phục “${title}”.`)
    await expect(page.getByText('Không có tài liệu nào đang ẩn')).toBeVisible()
    await page.getByRole('button', { name: 'Bỏ lọc Tài liệu đã ẩn' }).click()
    await expect(page.getByRole('button', { name: title, exact: true }).filter({ visible: true })).toBeVisible()
  })
})
