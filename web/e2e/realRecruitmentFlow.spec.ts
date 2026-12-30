import { apiWrite, createVerifiedAccount, expect, test } from './realFixtures.ts'
import { closeFilters, expandNavGroups, expectNoHorizontalScroll, loginAs, openFilters, openNavLink, settleToast, snap, switchUser } from './helpers.ts'

test.describe('Tuyển thành viên với API thật', () => {
  test('người ngoài CLB nộp đơn, xem ở Đơn của tôi rồi rút; ban chủ nhiệm xem đơn', async ({ page, browser, baseURL, playwright, club, member }, testInfo) => {
    const applicant = await createVerifiedAccount(browser, baseURL, playwright)
    const now = Date.now()
    const recruitment = await apiWrite<{ id: string }>(page, '/clubs/' + club.id + '/recruitments', {
      name: 'Đợt tuyển rút đơn kiểm thử', description: 'Kiểm tra rút đơn.',
      opensAt: new Date(now + 2_000).toISOString(), closesAt: new Date(now + 3_600_000).toISOString(),
      quotas: [{ departmentId: member.departmentId, quota: 2 }], rounds: [{ name: 'Lọc đơn' }],
      questions: [], judgeIds: [], criteria: [], version: null,
    })
    await expect.poll(async () => {
      const response = await page.request.get('/api/v1/clubs/' + club.id + '/recruitments/' + recruitment.id)
      return response.ok() ? (await response.json() as { status: string }).status : ''
    }, { timeout: 15_000 }).toBe('OPEN')
    const context = await browser.newContext({ baseURL })
    try {
      const other = await context.newPage()
      await loginAs(other, applicant.email, applicant.password)
      await other.goto('/recruitments/' + recruitment.id)
      await other.getByRole('combobox', { name: 'Nguyện vọng 1' }).selectOption(member.departmentId)
      await other.getByRole('button', { name: 'Nộp đơn' }).click()
      await expect(other.getByRole('region', { name: 'Đơn của bạn' })).toContainText('Đã nộp')
      await openNavLink(other, 'Tìm CLB')
      await other.getByRole('tab', { name: 'Đơn của tôi' }).click()
      const mine = other.getByRole('list', { name: 'Đơn của tôi' })
      await expect(mine).toContainText('Đợt tuyển rút đơn kiểm thử')
      await mine.getByRole('button', { name: /^Rút đơn/ }).click()
      await other.getByRole('dialog', { name: 'Rút đơn ứng tuyển' }).getByRole('button', { name: 'Rút đơn' }).click()
      await expect(mine).toContainText('Đã rút')
      await snap(other, testInfo, 'recruitmentMyApplications')
    } finally {
      await context.close()
    }
    await page.goto('/clubs/' + club.id + '/recruitments/' + recruitment.id)
    await page.getByRole('tab', { name: /Đơn ứng tuyển/ }).click()
    const applications = page.getByRole('list', { name: 'Đơn ứng tuyển' })
    await expect(applications).toContainText(applicant.fullName)
    await applications.getByRole('button', { name: new RegExp(applicant.fullName) }).click()
    await expect(page.getByRole('dialog')).toContainText(applicant.fullName)
  })

  test('ban chủ nhiệm thấy lịch sử ứng viên cũ và lý do bị loại', async ({ page }) => {
    await loginAs(page, 'anh.nguyen@demo.test')
    await page.getByRole('button', { name: /^CLB Guitar Sinh viên/ }).click()
    const clubPath = new URL(page.url()).pathname
    await page.goto(clubPath)
    await openNavLink(page, 'Tuyển thành viên')
    await page.getByRole('list', { name: 'Đợt tuyển' }).getByRole('link', { name: /Tuyển thành viên học kỳ 1 năm học 2026–2027/ }).click()
    await page.getByRole('tab', { name: /Đơn ứng tuyển/ }).click()
    const applications = page.getByRole('list', { name: 'Đơn ứng tuyển' })
    await expect(applications.getByRole('listitem').filter({ hasText: 'Hồ Tấn Đạt' })).toContainText('Ứng viên cũ')
    await applications.getByRole('button', { name: /Hồ Tấn Đạt/ }).click()
    const history = page.getByRole('dialog').getByRole('region', { name: 'Lịch sử ở CLB' })
    await expect(history).toContainText('Tuyển thành viên học kỳ 1 năm học 2025–2026')
    await expect(history).toContainText('70 điểm')
    await expect(history).toContainText('Chưa sắp xếp được lịch sinh hoạt cố định.')
  })

  test('xét đơn theo vòng và chốt kết quả sau giờ đóng', async ({ page, browser, baseURL, playwright, club, member }, testInfo) => {
    test.slow()
    const applicants = [
      await createVerifiedAccount(browser, baseURL, playwright),
      await createVerifiedAccount(browser, baseURL, playwright),
    ]
    const now = Date.now()
    const closes = now + 60_000
    const recruitment = await apiWrite<{ id: string; rounds: { id: string }[]; version: number }>(page, '/clubs/' + club.id + '/recruitments', {
      name: 'Đợt tuyển xét vòng kiểm thử', description: 'Kiểm tra xét và chốt.',
      opensAt: new Date(now + 2_000).toISOString(), closesAt: new Date(closes).toISOString(),
      quotas: [{ departmentId: member.departmentId, quota: 1 }], rounds: [{ name: 'Lọc đơn' }, { name: 'Phỏng vấn' }],
      questions: [], judgeIds: [], criteria: [], version: null,
    })
    await expect.poll(async () => {
      const response = await page.request.get('/api/v1/clubs/' + club.id + '/recruitments/' + recruitment.id)
      return response.ok() ? (await response.json() as { status: string }).status : ''
    }, { timeout: 15_000 }).toBe('OPEN')
    for (const applicant of applicants) {
      const context = await browser.newContext({ baseURL })
      try {
        const other = await context.newPage()
        await loginAs(other, applicant.email, applicant.password)
        await apiWrite(other, '/recruitments/' + recruitment.id + '/applications', { choices: [member.departmentId], answers: [] })
      } finally {
        await context.close()
      }
    }
    await page.goto('/clubs/' + club.id + '/recruitments/' + recruitment.id + '?tab=rounds')
    const list = page.getByRole('list', { name: 'Đơn theo vòng' })
    const first = applicants[0]!.fullName
    const second = applicants[1]!.fullName
    await list.getByRole('button', { name: 'Đạt: ' + first }).click()
    let dialog = page.getByRole('dialog', { name: 'Xét vòng: ' + first })
    await dialog.getByRole('textbox', { name: /^Điểm/ }).fill('101')
    await dialog.getByRole('button', { name: 'Ghi Đạt' }).click()
    await expect(dialog.getByText('Nhập điểm nguyên từ 0 đến 100.')).toBeVisible()
    await dialog.getByRole('textbox', { name: /^Điểm/ }).fill('75')
    await dialog.getByRole('button', { name: 'Ghi Đạt' }).click()
    await expect(dialog).not.toBeVisible()
    await list.getByRole('button', { name: 'Đạt: ' + second }).click()
    dialog = page.getByRole('dialog', { name: 'Xét vòng: ' + second })
    await dialog.getByRole('textbox', { name: /^Điểm/ }).fill('80')
    await dialog.getByRole('button', { name: 'Ghi Đạt' }).click()
    await expect(dialog).not.toBeVisible()
    await page.getByRole('group', { name: 'Chọn vòng' }).getByRole('button', { name: /Vòng 2/ }).click()
    await list.getByRole('button', { name: 'Loại: ' + second }).click()
    dialog = page.getByRole('dialog', { name: 'Xét vòng: ' + second })
    await dialog.getByRole('textbox', { name: 'Nhận xét' }).fill('Chưa sắp xếp được lịch cố định.')
    await dialog.getByRole('button', { name: 'Ghi Loại' }).click()
    await expect(dialog).not.toBeVisible()
    await (await openFilters(page)).getByRole('button', { name: /^Loại/ }).click()
    await closeFilters(page)
    await expect(list.getByRole('listitem').filter({ hasText: second })).toContainText('Chưa sắp xếp được lịch cố định.')
    await page.getByRole('group', { name: 'Chọn vòng' }).getByRole('button', { name: /Vòng 2/ }).click()
    await (await openFilters(page)).getByRole('button', { name: /^Chờ/ }).click()
    await closeFilters(page)
    await list.getByRole('button', { name: 'Đạt: ' + first }).click()
    dialog = page.getByRole('dialog', { name: 'Xét vòng: ' + first })
    await dialog.getByRole('textbox', { name: /^Điểm/ }).fill('85')
    await dialog.getByRole('button', { name: 'Ghi Đạt' }).click()
    await expect(dialog).not.toBeVisible()
    await expect.poll(() => Date.now(), { timeout: 90_000 }).toBeGreaterThan(closes)
    await page.reload()
    await page.getByRole('tab', { name: 'Kết quả' }).click()
    await expect(page.getByRole('region', { name: /Đề xuất/ })).toContainText(first)
    await page.getByRole('button', { name: 'Chốt kết quả' }).click()
    const sheet = page.getByRole('dialog', { name: 'Chốt kết quả' })
    await expect(sheet.getByRole('list', { name: 'Chỉ tiêu theo ban' })).toContainText('Kiểm thử: 1/1')
    await snap(page, testInfo, 'recruitmentFinalizeSheet')
    await sheet.getByRole('button', { name: 'Chốt kết quả' }).click()
    await expect(sheet).not.toBeVisible()
    await expect(page.getByText('Đã có kết quả', { exact: true })).toBeVisible()
    await expect(page.getByRole('region', { name: 'Trúng tuyển' })).toContainText(first)
    const context = await browser.newContext({ baseURL })
    try {
      const other = await context.newPage()
      await loginAs(other, applicants[0]!.email, applicants[0]!.password)
      await openNavLink(other, 'Tìm CLB')
      await other.getByRole('tab', { name: 'Đơn của tôi' }).click()
      await expect(other.getByRole('list', { name: 'Đơn của tôi' })).toContainText('Trúng tuyển')
      await other.getByRole('button', { name: 'Nhận kết quả' }).click()
      await other.getByRole('dialog', { name: 'Nhận kết quả' }).getByRole('button', { name: 'Nhận kết quả' }).click()
      await expect(other.getByRole('list', { name: 'Đơn của tôi' })).toContainText('Đã nhận')
    } finally {
      await context.close()
    }
  })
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
      questions: [{ text: 'Bạn muốn đóng góp gì?', required: true }], judgeIds: [], criteria: [], version: null,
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
    await expect(sheet.getByRole('textbox', { name: 'Câu 1' })).toBeDisabled()
    await expect(sheet.getByRole('button', { name: 'Thêm câu hỏi' })).toHaveCount(0)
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
