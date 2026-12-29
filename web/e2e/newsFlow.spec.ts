import { expect, test } from './realFixtures.ts'
import { openNavLink, settleToast, snap, switchUser } from './helpers.ts'

const PNG_1PX = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==', 'base64')
const TITLE = 'Tuyển ca sĩ cho Đêm nhạc Mùa đông'

test.describe('Tin tức CLB (FR-CLB-06)', () => {
  test('chủ nhiệm viết tin kèm ảnh, xuất bản; thành viên đọc được; ẩn thì thành viên không còn thấy', async ({ page, account, club, member }, testInfo) => {
    await openNavLink(page, 'Tin tức')
    const list = page.getByRole('list', { name: 'Danh sách tin' })
    await expect(list.getByRole('listitem')).toHaveCount(0)
    await snap(page, testInfo, 'newsBoardList')

    await page.getByRole('button', { name: 'Viết tin' }).click()
    const editor = page.getByRole('dialog', { name: 'Viết tin' })
    await editor.getByRole('button', { name: 'Lưu nháp' }).click()
    await expect(editor.getByText('Tiêu đề cần ít nhất 5 ký tự.')).toBeVisible()
    await editor.getByLabel('Chọn ảnh bìa').setInputFiles({ name: 'bia.png', mimeType: 'image/png', buffer: PNG_1PX })
    await editor.getByRole('textbox', { name: 'Tiêu đề' }).fill(TITLE)
    await editor.getByRole('textbox', { name: 'Nội dung' }).fill('CLB tìm 2 bạn hát chính.\nTập vào tối thứ Năm hằng tuần tại phòng B2.04.')
    await snap(page, testInfo, 'newsEditor', { fullPage: false })
    await editor.getByRole('button', { name: 'Lưu nháp' }).click()
    await settleToast(page, 'Đã lưu tin nháp.')

    const detail = page.getByRole('dialog', { name: TITLE })
    await expect(detail.getByText('Nháp', { exact: true })).toBeVisible()
    await detail.getByRole('button', { name: 'Xuất bản' }).click()
    await settleToast(page, 'Đã xuất bản tin.')
    await expect(detail.getByText('Đã xuất bản', { exact: true })).toBeVisible()
    await detail.getByRole('button', { name: 'Đóng' }).click()

    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Tin tức')
    await expect(page.getByRole('button', { name: 'Viết tin' })).toHaveCount(0)
    await expect(list.getByRole('listitem')).toHaveCount(1)
    await list.getByRole('button', { name: new RegExp(TITLE) }).click()
    await expect(page.getByRole('dialog', { name: TITLE }).getByText('Tập vào tối thứ Năm hằng tuần', { exact: false })).toBeVisible()
    await snap(page, testInfo, 'newsMemberDetail', { fullPage: false })
    await page.getByRole('dialog', { name: TITLE }).getByRole('button', { name: 'Đóng' }).click()

    await switchUser(page, member.fullName, account.email, account.password)
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Tin tức')
    await list.getByRole('button', { name: new RegExp(TITLE) }).click()
    await detail.getByRole('button', { name: 'Ẩn tin' }).click()
    await page.getByRole('dialog', { name: 'Ẩn tin này?' }).getByRole('button', { name: 'Ẩn tin' }).click()
    await settleToast(page, 'Đã ẩn tin.')
    await expect(detail.getByText(/đã ẩn tin lúc/)).toBeVisible()
    await detail.getByRole('button', { name: 'Đóng' }).click()

    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Tin tức')
    await expect(list.getByRole('listitem')).toHaveCount(0)
    await expect(list.getByText(TITLE)).toHaveCount(0)
  })
})
