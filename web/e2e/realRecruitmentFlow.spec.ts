import { apiWrite, expect, test } from './realFixtures.ts'
import { expandNavGroups, expectNoHorizontalScroll, openNavLink, settleToast, snap, switchUser } from './helpers.ts'

test.describe('Tuyển thành viên với API thật', () => {
  test('phân công và gỡ Giám khảo được giữ sau khi tải lại dữ liệu đợt', async ({ page, club, member }) => {
    const now = Date.now()
    const recruitment = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/recruitments`, {
      name: 'Đợt tuyển kiểm thử giám khảo', description: 'Đợt tuyển chuẩn bị dữ liệu.',
      opensAt: new Date(now + 7 * 86_400_000).toISOString(), closesAt: new Date(now + 14 * 86_400_000).toISOString(),
      quotas: [{ departmentId: member.departmentId, quota: 4 }], rounds: [{ name: 'Lọc hồ sơ' }],
      questions: [], judgeIds: [], criteria: [], version: null,
    })
    await page.goto(`/clubs/${club.id}/recruitments/${recruitment.id}`)
    await page.getByRole('button', { name: 'Sửa đợt tuyển' }).click()
    const sheet = page.getByRole('dialog', { name: /^Sửa / })
    const judge = sheet.getByRole('list', { name: 'Chọn giám khảo' }).getByRole('checkbox', { name: new RegExp(member.fullName) })
    await judge.check()
    await sheet.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(sheet).not.toBeVisible()
    await expect(page.getByRole('list', { name: 'Giám khảo', exact: true })).toContainText(member.fullName)
    await page.reload()
    await page.getByRole('button', { name: 'Sửa đợt tuyển' }).click()
    await expect(judge).toBeChecked()
    await judge.uncheck()
    await expectNoHorizontalScroll(page)
    await sheet.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(sheet).not.toBeVisible()
    await expect(page.getByRole('list', { name: 'Giám khảo', exact: true })).not.toContainText(member.fullName)
    await page.getByRole('button', { name: 'Sửa đợt tuyển' }).click()
    await expect(judge).not.toBeChecked()
    await judge.check()
    await sheet.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await expect(sheet).not.toBeVisible()
    await expect(page.getByRole('list', { name: 'Giám khảo', exact: true })).toContainText(member.fullName)
    await expectNoHorizontalScroll(page)
  })

  test('đợt đang nhận đơn khóa vòng và câu hỏi, vẫn sửa được tên', async ({ page, club, member }) => {
    const now = Date.now()
    const recruitment = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/recruitments`, {
      name: 'Đợt tuyển kiểm thử đang mở', description: 'Đợt tuyển chuẩn bị dữ liệu.',
      opensAt: new Date(now + 2_000).toISOString(), closesAt: new Date(now + 7 * 86_400_000).toISOString(),
      quotas: [{ departmentId: member.departmentId, quota: 4 }], rounds: [{ name: 'Lọc hồ sơ' }],
      questions: [], judgeIds: [], criteria: [], version: null,
    })
    await expect.poll(async () => {
      const response = await page.request.get(`/api/v1/clubs/${club.id}/recruitments/${recruitment.id}`)
      if (!response.ok()) return ''
      return ((await response.json()) as { status: string }).status
    }, { timeout: 15_000 }).toBe('OPEN')
    await page.goto(`/clubs/${club.id}/recruitments/${recruitment.id}`)
    await page.getByRole('button', { name: 'Sửa đợt tuyển' }).click()
    const sheet = page.getByRole('dialog', { name: /^Sửa / })
    await expect(sheet.getByRole('textbox', { name: 'Vòng 1' })).toBeDisabled()
    await expect(sheet.getByRole('button', { name: 'Thêm vòng' })).toHaveCount(0)
    await sheet.getByRole('textbox', { name: 'Tên đợt tuyển' }).fill('Tuyển thành viên K1')
    await sheet.getByRole('button', { name: 'Lưu thay đổi' }).click()
    await settleToast(page, 'Đã lưu Tuyển thành viên K1.')
    await expect(page.getByRole('heading', { name: 'Tuyển thành viên K1' })).toBeVisible()
  })
  test('ban chủ nhiệm mở đợt tuyển với chỉ tiêu, vòng, câu hỏi và giám khảo', async ({ page, club, member }, testInfo) => {
    const now = Date.now()
    const existing = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/recruitments`, {
      name: 'Đợt tuyển kiểm thử đang mở', description: 'Đợt tuyển chuẩn bị dữ liệu.',
      opensAt: new Date(now + 2_000).toISOString(), closesAt: new Date(now + 7 * 86_400_000).toISOString(),
      quotas: [{ departmentId: member.departmentId, quota: 4 }], rounds: [{ name: 'Lọc hồ sơ' }],
      questions: [], judgeIds: [], criteria: [], version: null,
    })
    await expect.poll(async () => {
      const response = await page.request.get(`/api/v1/clubs/${club.id}/recruitments/${existing.id}`)
      if (!response.ok()) return ''
      return ((await response.json()) as { status: string }).status
    }, { timeout: 15_000 }).toBe('OPEN')
    await page.goto(`/clubs/${club.id}`)
    await openNavLink(page, 'Tuyển thành viên')
    const list = page.getByRole('list', { name: 'Đợt tuyển' })
    await expect(list.getByRole('link', { name: /Đợt tuyển kiểm thử đang mở/ })).toContainText('Đang nhận đơn', { timeout: 15_000 })
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'recruitmentList')
    await page.getByRole('button', { name: 'Mở đợt tuyển' }).click()
    const sheet = page.getByRole('dialog', { name: 'Mở đợt tuyển' })
    const year = new Date().getFullYear() + 1
    await sheet.getByRole('textbox', { name: 'Tên đợt tuyển' }).fill('Tuyển thành viên học kỳ 2')
    await sheet.getByRole('textbox', { name: 'Mở', exact: true }).fill(`01/02/${year}`)
    await sheet.getByRole('textbox', { name: 'Đóng', exact: true }).fill(`15/02/${year}`)
    await sheet.getByRole('combobox', { name: 'Ban 1' }).selectOption({ label: 'Kiểm thử' })
    await sheet.getByRole('textbox', { name: 'Chỉ tiêu' }).fill('0')
    await sheet.getByRole('button', { name: 'Mở đợt tuyển' }).click()
    await expect(sheet.getByText('Từ 1 đến 500.')).toBeVisible()
    await sheet.getByRole('textbox', { name: 'Chỉ tiêu' }).fill('4')
    await sheet.getByRole('button', { name: 'Thêm vòng' }).click()
    await sheet.getByRole('textbox', { name: 'Vòng 2' }).fill('Phỏng vấn trực tiếp cùng trưởng ban và một thành viên ban chủ nhiệm')
    await sheet.getByRole('button', { name: 'Thêm câu hỏi' }).click()
    await sheet.getByRole('textbox', { name: 'Câu 1' }).fill('Vì sao bạn muốn vào ban Kiểm thử?')
    await sheet.getByRole('list', { name: 'Chọn giám khảo' }).getByRole('checkbox', { name: new RegExp(member.fullName) }).check()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'recruitmentForm')
    await sheet.getByRole('button', { name: 'Mở đợt tuyển' }).click()
    await settleToast(page, 'Đã mở đợt tuyển Tuyển thành viên học kỳ 2.')
    await expect(page.getByRole('heading', { name: 'Tuyển thành viên học kỳ 2' })).toBeVisible()
    await expect(page.getByText('Sắp mở')).toBeVisible()
    await expect(page.getByRole('list', { name: 'Các vòng' })).toContainText('Phỏng vấn')
    await expect(page.getByRole('list', { name: 'Giám khảo' })).toContainText(member.fullName)
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'recruitmentDetail')
    await page.getByRole('tab', { name: 'Lọc theo vòng' }).click()
    await expect(page.getByRole('group', { name: 'Chọn vòng' }).getByRole('button')).toHaveCount(2)
    await expectNoHorizontalScroll(page)
  })

  test('thành viên thường không thấy mục Tuyển thành viên', async ({ page, club, account, member }) => {
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/clubs/${club.id}`)
    if ((page.viewportSize()?.width ?? 1440) < 1024) await page.getByRole('button', { name: 'Mở menu' }).click()
    await expandNavGroups(page)
    const nav = page.getByRole('navigation', { name: 'Điều hướng chính' }).filter({ visible: true }).first()
    await expect(nav.getByRole('link', { name: 'Tài chính', exact: true })).toBeVisible()
    await expect(nav.getByRole('link', { name: 'Tuyển thành viên', exact: true })).toHaveCount(0)
  })

  test('thành viên CLB thấy lý do không nộp đơn được', async ({ page, club, account, member }) => {
    const now = Date.now()
    const recruitment = await apiWrite<{ id: string }>(page, `/clubs/${club.id}/recruitments`, {
      name: 'Đợt tuyển kiểm thử thành viên', description: 'Đợt tuyển kiểm thử.',
      opensAt: new Date(now + 2_000).toISOString(), closesAt: new Date(now + 7 * 86_400_000).toISOString(),
      quotas: [{ departmentId: member.departmentId, quota: 4 }], rounds: [{ name: 'Lọc hồ sơ' }],
      questions: [], judgeIds: [], criteria: [], version: null,
    })
    await expect.poll(async () => {
      const response = await page.request.get(`/api/v1/clubs/${club.id}/recruitments/${recruitment.id}`)
      if (!response.ok()) return ''
      return ((await response.json()) as { status: string }).status
    }, { timeout: 15_000 }).toBe('OPEN')
    await switchUser(page, account.fullName, member.email, member.password)
    await page.goto(`/recruitments/${recruitment.id}`)
    await expect(page.getByText('Bạn đang là thành viên hoặc đang chờ duyệt vào CLB này nên không nộp đơn được.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Nộp đơn' })).toHaveCount(0)
  })
})
