import type { Page } from '@playwright/test'
import { apiWrite, expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, loginAs, openNotification, settleToast, switchUser } from './helpers.ts'

type Scenario = 'election' | 'catalog' | 'complete' | 'version' | 'document' | 'substitute' | 'member'
type Term = { id: string; name: string; endOn: string; version: number }
type Handover = { id: string; version: number; status: string }
type Item = {
  id: string
  kind: string
  title: string
  status: string
  version: number
  event: { needsLeadDecision: boolean } | null
}
type Person = { id: string; fullName: string }

const ownerName = 'Nguyễn Minh Anh'
const incomingName = 'Đặng Khánh Linh'
const incomingEmail = 'linh.dang@demo.test'
const memberEmail = 'bao.tran@demo.test'

async function read<T>(page: Page, path: string): Promise<T> {
  const response = await page.request.get(`/api/v1${path}`)
  expect(response.ok(), `Không đọc được ${path}: HTTP ${response.status()}`).toBe(true)
  return await response.json() as T
}

async function csrfHeaders(page: Page): Promise<Record<string, string>> {
  const cookie = (await page.context().cookies()).find((entry) => entry.name === 'XSRF-TOKEN')
  if (!cookie) throw new Error('Thiếu cookie CSRF')
  return { 'X-XSRF-TOKEN': decodeURIComponent(cookie.value) }
}

async function uploadDocument(page: Page, clubId: string, termId: string) {
  const response = await page.request.post(`/api/v1/clubs/${clubId}/documents`, {
    headers: await csrfHeaders(page),
    multipart: {
      file: { name: 'ban-giao.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4\nBàn giao') },
      title: 'Biên bản bàn giao', description: 'Tài liệu kiểm thử bàn giao.',
      ownerType: 'CLUB', termId, visibility: 'CLUB',
    },
  })
  expect(response.status()).toBe(201)
  return await response.json() as { id: string; version: number }
}

async function createEvent(page: Page, clubId: string, leadId: string, name: string, offset: number) {
  const start = Date.now() + offset * 86_400_000
  const event = await apiWrite<{ id: string; version: number }>(page, `/clubs/${clubId}/events`, {
    name, description: 'Sự kiện kiểm thử bàn giao.',
    startAt: new Date(start).toISOString(), endAt: new Date(start + 3_600_000).toISOString(),
    format: 'OFFLINE', location: 'Phòng kiểm thử', onlineUrl: null, capacity: 20,
    registrationDeadline: null, openToGuests: false, publicActivity: false, leadUserId: leadId,
  })
  await apiWrite(page, `/clubs/${clubId}/events/${event.id}/transitions`, { action: 'OPEN_REGISTRATION', version: event.version })
  return event.id
}

async function prepare(page: Page, viewport: string, scenario: Scenario) {
  await loginAs(page, 'anh.nguyen@demo.test')
  const name = `CLB E2E Bàn giao ${viewport} ${scenario}`
  const clubs = await read<{ content: Array<{ id: string; name: string }> }>(page, `/clubs?q=${encodeURIComponent(name)}`)
  const club = clubs.content.find((entry) => entry.name === name)
  if (!club) throw new Error(`Thiếu CLB ${name}`)
  const detail = await read<{ currentTerm: Term | null }>(page, `/clubs/${club.id}`)
  if (!detail.currentTerm) throw new Error('Thiếu nhiệm kỳ hiện hành')
  const from = detail.currentTerm
  await read(page, `/clubs/${club.id}/funds`)
  const document = ['document', 'complete'].includes(scenario) ? await uploadDocument(page, club.id, from.id) : null
  if (['catalog', 'complete'].includes(scenario)) {
    const owner = await read<Person>(page, '/me')
    await createEvent(page, club.id, owner.id, 'Sự kiện giữ trưởng BTC', 7)
    await createEvent(page, club.id, owner.id, 'Sự kiện thay trưởng BTC', 8)
    await apiWrite(page, `/clubs/${club.id}/tasks`, {
      scopeType: 'CLUB', scopeId: null, title: 'Công việc bàn giao',
      description: 'Công việc chưa hoàn thành trong nhiệm kỳ cũ.',
      ownerId: owner.id, collaboratorIds: [], startAt: null,
      dueAt: new Date(Date.now() + 7 * 86_400_000).toISOString(), prerequisiteIds: [], priority: 'MEDIUM',
    })
  }
  const date = (days: number) => new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10)
  const to = await apiWrite<Term>(page, `/clubs/${club.id}/terms`, {
    name: 'Nhiệm kỳ kế tiếp', startOn: date(300), endOn: date(650),
  })
  if (scenario === 'complete') {
    await apiWrite(page, `/clubs/${club.id}/terms/${to.id}`, {
      version: to.version,
      departmentPlan: [{ departmentId: null, name: 'Ban kế nhiệm', description: 'Ban mới trong nhiệm kỳ kế tiếp.', dropped: false }],
    }, 'PATCH')
  }
  let handover: Handover
  if (scenario === 'election') {
    await page.goto(`/clubs/${club.id}/terms`)
    await page.getByRole('region', { name: to.name }).getByRole('button', { name: 'Bắt đầu bàn giao' }).click()
    const dialog = page.getByRole('dialog', { name: 'Bắt đầu bàn giao' })
    await expect(dialog.getByText('Không quay lại trạng thái Đang chạy được.')).toBeVisible()
    const saved = page.waitForResponse((response) => response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/v1/clubs/${club.id}/handovers`)
    await dialog.getByRole('button', { name: 'Bắt đầu bàn giao' }).click()
    const response = await saved
    expect(response.status()).toBe(201)
    handover = await response.json() as Handover
    await page.waitForURL(`**/handovers/${handover.id}`)
  } else {
    handover = await apiWrite<Handover>(page, `/clubs/${club.id}/handovers`, { fromTermId: from.id, toTermId: to.id })
  }
  const root = `/clubs/${club.id}/handovers/${handover.id}`
  const candidates = await read<{ content: Array<{ person: Person }> }>(page, `${root}/appointmentCandidates?size=200`)
  const incoming = candidates.content.find((entry) => entry.person.fullName === incomingName)?.person
  const replacement = candidates.content.find((entry) => entry.person.fullName === 'Trần Quốc Bảo')?.person
  if (!incoming || !replacement) throw new Error('Thiếu ứng viên bàn giao')
  return { clubId: club.id, handover, root, incoming, replacement, document, to }
}

async function elect(page: Page, state: Awaited<ReturnType<typeof prepare>>) {
  return apiWrite<Handover>(page, `${state.root}/appointments`, {
    version: state.handover.version,
    appointments: [{ role: 'PRESIDENT', departmentId: null, userId: state.incoming.id }],
  }, 'PUT')
}

async function items(page: Page, root: string): Promise<Item[]> {
  return (await read<{ content: Item[] }>(page, `${root}/items?size=200`)).content
}

async function openIncoming(page: Page, clubId: string, id: string) {
  await switchUser(page, ownerName, incomingEmail)
  await page.goto(`/clubs/${clubId}/handovers/${id}`)
  await expect(page.getByRole('heading', { name: 'Bàn giao nhiệm kỳ' })).toBeVisible()
}

async function confirmPage(page: Page) {
  const button = page.getByRole('button', { name: 'Xác nhận các mục đang hiện' })
  if (!(await button.isVisible())) return
  await button.click()
  const dialog = page.getByRole('dialog', { name: 'Xác nhận các mục đang hiện' })
  await dialog.getByRole('button', { name: /^Xác nhận \d+ mục$/ }).click()
  await expect(dialog).toBeHidden()
}

async function decideEvent(page: Page, title: string, replacement?: Person) {
  await page.getByRole('button', { name: `Giữ hoặc thay Trưởng BTC: ${title}` }).click()
  const dialog = page.getByRole('dialog', { name: 'Giữ hoặc thay Trưởng BTC' })
  if (replacement) {
    await dialog.getByRole('radio', { name: /Thay Trưởng BTC/ }).check()
    await dialog.getByRole('textbox', { name: 'Tìm người thay Trưởng BTC' }).fill(replacement.fullName)
    await dialog.getByRole('combobox', { name: 'Trưởng BTC mới' }).selectOption(replacement.id)
  } else {
    await expect(dialog.getByRole('radio', { name: /Giữ Trưởng BTC hiện tại/ })).toBeChecked()
  }
  await dialog.getByRole('button', { name: 'Xác nhận mục này' }).click()
  await expect(dialog).toBeHidden()
}

test.describe('Bàn giao nhiệm kỳ với API thật', () => {
  test('ban chủ nhiệm ghi kết quả bầu và người được bầu mở thông báo', async ({ page }, info) => {
    const state = await prepare(page, info.project.name, 'election')
    await page.goto(`/clubs/${state.clubId}/handovers/${state.handover.id}`)
    await expect(page.getByText('Chưa ghi kết quả bầu')).toBeVisible()
    await page.getByRole('button', { name: 'Sửa kết quả bầu' }).click()
    const sheet = page.getByRole('dialog', { name: 'Kết quả bầu' })
    await sheet.getByRole('textbox', { name: 'Tìm người được bầu' }).fill(incomingName)
    await sheet.getByRole('button', { name: 'Thêm người được bầu' }).click()
    await sheet.getByRole('combobox', { name: 'Chức vụ' }).selectOption('PRESIDENT')
    await sheet.getByRole('combobox', { name: 'Người được bầu' }).selectOption(state.incoming.id)
    await sheet.getByRole('button', { name: 'Lưu kết quả bầu' }).click()
    await expect(sheet).toBeHidden()
    await expect(page.getByRole('list', { name: 'Ban chủ nhiệm mới' })).toContainText(incomingName)
    await switchUser(page, ownerName, incomingEmail)
    await openNotification(page, /Bạn được bầu vào ban chủ nhiệm Nhiệm kỳ kế tiếp/)
    await page.waitForURL(`**/handovers/${state.handover.id}`)
    await expect(page.getByRole('button', { name: 'Sửa kết quả bầu' })).toHaveCount(0)
    await expectNoHorizontalScroll(page)
  })

  test('người được bầu xác nhận quỹ, giữ và thay trưởng BTC, xác nhận trang công việc', async ({ page }, info) => {
    test.slow()
    const state = await prepare(page, info.project.name, 'catalog')
    await elect(page, state)
    await openIncoming(page, state.clubId, state.handover.id)
    const catalog = page.getByRole('region', { name: 'Danh mục bàn giao' })
    await catalog.getByRole('button', { name: 'Xác nhận: Quỹ chung' }).click()
    await expect(catalog.getByText(/Xác nhận bởi Đặng Khánh Linh/)).toBeVisible()
    await catalog.getByRole('tab', { name: /Sự kiện/ }).click()
    await decideEvent(page, 'Sự kiện giữ trưởng BTC')
    await decideEvent(page, 'Sự kiện thay trưởng BTC', state.replacement)
    await expect(catalog.getByText('Thay Trưởng BTC bằng Trần Quốc Bảo')).toBeVisible()
    await catalog.getByRole('tab', { name: /Công việc/ }).click()
    await catalog.getByRole('button', { name: 'Xác nhận: Công việc bàn giao' }).click()
    await expect(catalog.getByRole('button', { name: 'Xác nhận: Công việc bàn giao' })).toHaveCount(0)
    await expectNoHorizontalScroll(page)
  })

  test('hoàn tất sau khi xác nhận danh mục và áp dụng cơ cấu mới', async ({ page }, info) => {
    test.slow()
    const state = await prepare(page, info.project.name, 'complete')
    await elect(page, state)
    await openIncoming(page, state.clubId, state.handover.id)
    const catalog = page.getByRole('region', { name: 'Danh mục bàn giao' })
    for (const kind of ['Quỹ', 'Sự kiện', 'Công việc', 'Tài liệu']) {
      await catalog.getByRole('tab', { name: new RegExp(kind) }).click()
      if (kind === 'Sự kiện') {
        await decideEvent(page, 'Sự kiện giữ trưởng BTC')
        await decideEvent(page, 'Sự kiện thay trưởng BTC', state.replacement)
      } else {
        await expect(catalog.getByRole('button', { name: 'Xác nhận các mục đang hiện' })).toBeVisible()
        await confirmPage(page)
      }
    }
    await expect.poll(async () => (await items(page, state.root)).filter((item) => item.status === 'PENDING').length).toBe(0)
    await expect(page.getByRole('button', { name: 'Hoàn tất bàn giao' })).toHaveCount(0)
    await switchUser(page, incomingName, 'anh.nguyen@demo.test')
    await page.goto(`/clubs/${state.clubId}/handovers/${state.handover.id}`)
    await page.getByRole('button', { name: 'Hoàn tất bàn giao' }).click()
    const dialog = page.getByRole('dialog', { name: 'Hoàn tất bàn giao' })
    await expect(dialog.getByText(/Tạo ban mới Ban kế nhiệm/)).toBeVisible()
    await dialog.getByRole('button', { name: 'Hoàn tất bàn giao' }).click()
    await page.waitForURL(`**/clubs/${state.clubId}/terms`)
    await expect(page.getByRole('region', { name: 'Nhiệm kỳ kế tiếp' }).getByText('Đang chạy').first()).toBeVisible()
    const terms = await read<Term[]>(page, `/clubs/${state.clubId}/terms`)
    expect(terms.find((term) => term.id === state.to.id)).toMatchObject({ status: 'RUNNING' })
    const overview = await read<unknown>(page, `/clubs/${state.clubId}/terms/${state.to.id}/overview`)
    expect(JSON.stringify(overview)).toContain('Ban kế nhiệm')
    expect(JSON.stringify(overview)).toContain(incomingName)
    await expectNoHorizontalScroll(page)
  })

  test('kết quả bầu cũ bị từ chối và phải tải lại', async ({ page, browser, baseURL }, info) => {
    const state = await prepare(page, info.project.name, 'version')
    await page.goto(`/clubs/${state.clubId}/handovers/${state.handover.id}`)
    await page.getByRole('button', { name: 'Sửa kết quả bầu' }).click()
    const sheet = page.getByRole('dialog', { name: 'Kết quả bầu' })
    await sheet.getByRole('button', { name: 'Thêm người được bầu' }).click()
    await sheet.getByRole('combobox', { name: 'Người được bầu' }).selectOption(state.incoming.id)
    const context = await browser.newContext({ baseURL })
    try {
      const other = await context.newPage()
      await loginAs(other, 'anh.nguyen@demo.test')
      await apiWrite(other, `${state.root}/appointments`, {
        version: state.handover.version,
        appointments: [{ role: 'PRESIDENT', departmentId: null, userId: state.replacement.id }],
      }, 'PUT')
      await sheet.getByRole('button', { name: 'Lưu kết quả bầu' }).click()
      await expect(sheet.getByRole('button', { name: 'Tải lại' })).toBeVisible()
      await expect(sheet.getByRole('button', { name: 'Lưu kết quả bầu' })).toBeDisabled()
      await sheet.getByRole('button', { name: 'Tải lại' }).click()
      await expect(sheet.getByRole('combobox', { name: 'Người được bầu' })).toHaveValue(state.replacement.id)
      await sheet.getByRole('button', { name: 'Lưu kết quả bầu' }).click()
      await expect(sheet).toBeHidden()
      await expectNoHorizontalScroll(page)
    } finally {
      await context.close()
    }
  })

  test('đổi phiên bản tài liệu làm mất xác nhận và batch cũ không ghi một phần', async ({ page, browser, baseURL }, info) => {
    test.slow()
    const state = await prepare(page, info.project.name, 'document')
    if (!state.document) throw new Error('Thiếu tài liệu kiểm thử')
    await elect(page, state)
    await openIncoming(page, state.clubId, state.handover.id)
    const before = await items(page, state.root)
    const document = before.find((item) => item.kind === 'DOCUMENTS')
    const fund = before.find((item) => item.kind === 'FUND')
    if (!document || !fund) throw new Error('Thiếu mục tài liệu hoặc quỹ')
    const catalog = page.getByRole('region', { name: 'Danh mục bàn giao' })
    await catalog.getByRole('tab', { name: /Tài liệu/ }).click()
    await catalog.getByRole('button', { name: /^Xác nhận:/ }).click()
    await expect(catalog.getByText('Đã xác nhận', { exact: true })).toBeVisible()
    const confirmed = (await items(page, state.root)).find((item) => item.id === document.id)
    if (!confirmed) throw new Error('Thiếu mục đã xác nhận')
    const context = await browser.newContext({ baseURL })
    try {
      const other = await context.newPage()
      await loginAs(other, 'anh.nguyen@demo.test')
      const response = await other.request.post(`/api/v1/clubs/${state.clubId}/documents/${state.document.id}/versions`, {
        headers: await csrfHeaders(other),
        multipart: {
          file: { name: 'ban-giao-moi.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4\nBản mới') },
          note: 'Cập nhật biên bản', version: String(state.document.version),
        },
      })
      expect(response.status()).toBe(201)
      const refreshed = await items(page, state.root)
      const changed = refreshed.find((item) => item.id === document.id)
      if (!changed) throw new Error('Thiếu mục tài liệu sau cập nhật')
      expect(changed.status).toBe('PENDING')
      expect(changed.version).toBeGreaterThan(confirmed.version)
      const batch = await page.request.post(`/api/v1${state.root}/confirmations`, {
        headers: await csrfHeaders(page),
        data: { items: [{ itemId: fund.id, version: fund.version }, { itemId: confirmed.id, version: confirmed.version }] },
      })
      expect(batch.status()).toBe(409)
      const after = await items(page, state.root)
      expect(after.find((item) => item.id === fund.id)?.status).toBe('PENDING')
      expect(after.find((item) => item.id === document.id)?.status).toBe('PENDING')
      await page.reload()
      await catalog.getByRole('tab', { name: /Tài liệu/ }).click()
      await expect(catalog.getByRole('button', { name: /^Xác nhận:/ })).toBeVisible()
    } finally {
      await context.close()
    }
  })

  test('ban chủ nhiệm cũ xác nhận thay có lý do và người mới nhận thông báo', async ({ page }, info) => {
    const state = await prepare(page, info.project.name, 'substitute')
    await elect(page, state)
    await page.goto(`/clubs/${state.clubId}/handovers/${state.handover.id}`)
    const catalog = page.getByRole('region', { name: 'Danh mục bàn giao' })
    await catalog.getByRole('button', { name: 'Xác nhận thay các mục đang chờ' }).click()
    await catalog.getByRole('checkbox', { name: 'Chọn tất cả đang hiện' }).check()
    await catalog.getByRole('button', { name: /^Xác nhận thay \d+ mục$/ }).click()
    const dialog = page.getByRole('dialog', { name: /^Xác nhận thay \d+ mục$/ })
    await dialog.getByRole('textbox', { name: 'Lý do xác nhận thay' }).fill('Người bàn giao cũ không thể liên lạc.')
    await dialog.getByRole('button', { name: 'Xác nhận thay', exact: true }).click()
    await expect(dialog).toBeHidden()
    await expect(catalog.getByText(/Xác nhận thay bởi Nguyễn Minh Anh/)).toBeVisible()
    await switchUser(page, ownerName, incomingEmail)
    await openNotification(page, /mục bàn giao được xác nhận thay/)
    await page.waitForURL(`**/handovers/${state.handover.id}`)
    await expect(page.getByText(/Xác nhận thay bởi Nguyễn Minh Anh/)).toBeVisible()
  })

  test('thành viên thường không mở được phiên bàn giao', async ({ page }, info) => {
    const state = await prepare(page, info.project.name, 'member')
    await elect(page, state)
    await switchUser(page, ownerName, memberEmail)
    await page.goto(`/clubs/${state.clubId}/terms`)
    await expect(page.getByText('Đang bàn giao').first()).toBeVisible()
    await expect(page.getByRole('link', { name: 'Mở phiên bàn giao' })).toHaveCount(0)
    const denied = await page.request.get(`/api/v1${state.root}`)
    expect(denied.status()).toBe(403)
    await page.goto(`/clubs/${state.clubId}/handovers/${state.handover.id}`)
    await expect(page.getByText('Bạn không có quyền thực hiện thao tác này.')).toBeVisible()
    await expectNoHorizontalScroll(page)
  })
})
