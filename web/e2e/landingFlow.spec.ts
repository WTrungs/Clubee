import type { Page } from '@playwright/test'
import { expect, test } from './realFixtures.ts'
import { expectNoHorizontalScroll, loginAs, loginAsAdmin, snap, useDarkTheme } from './helpers.ts'

const title = 'Mọi hoạt động của CLB trên cùng một nền tảng'

function collectPageErrors(page: Page): string[] {
  const errors: string[] = []
  page.on('pageerror', (error) => errors.push(error.message))
  return errors
}

const sections = [
  { id: 'intro', label: 'Giới thiệu' },
  { id: 'features', label: 'Tính năng' },
  { id: 'activities', label: 'Hoạt động' },
]

const sectionBar = (page: Page) => page.getByRole('navigation', { name: 'Các phần của trang' })

async function expectCurrentSection(page: Page, label: string): Promise<void> {
  const current = sectionBar(page).locator('[aria-current="location"]')
  await expect(current).toHaveText(label)
  await expect(async () => {
    const link = await current.boundingBox()
    const indicator = await current.locator('span').first().boundingBox()
    if (!link || !indicator) throw new Error('Thiếu mục đang sáng')
    expect(Math.abs(link.x - indicator.x)).toBeLessThanOrEqual(1)
    expect(indicator.y).toBeGreaterThanOrEqual(link.y)
    expect(indicator.y + indicator.height).toBeLessThanOrEqual(link.y + link.height)
    expect(link.x).toBeGreaterThanOrEqual(0)
    expect(link.x + link.width).toBeLessThanOrEqual(page.viewportSize()?.width ?? 0)
  }).toPass({ timeout: 5000 })
}

async function hiveMoves(page: Page): Promise<boolean> {
  const first = await page.locator('canvas').screenshot()
  await page.waitForTimeout(700)
  const second = await page.locator('canvas').screenshot()
  return !first.equals(second)
}

test.describe('Landing page ở trang gốc', () => {
  test('khách xem giới thiệu rồi sang trang đăng ký', async ({ page }, testInfo) => {
    const errors = collectPageErrors(page)
    await page.goto('/')
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
    await expect(page.locator('canvas')).toBeVisible()
    await expectNoHorizontalScroll(page)
    await snap(page, testInfo, 'landing')

    await page.getByRole('navigation', { name: 'Tài khoản' }).getByRole('link', { name: 'Đăng ký' }).click()
    await page.waitForURL('**/register')
    await page.goBack()
    await page.getByRole('region', { name: title }).getByRole('link', { name: 'Bắt đầu' }).click()
    await page.waitForURL('**/register')
    expect(errors).toEqual([])
  })

  test('phần Hoạt động tải đủ ảnh khi cuộn tới', async ({ page }) => {
    await page.goto('/')
    const photos = page.locator('#activities').getByRole('img')
    await expect(photos).toHaveCount(6)
    for (const photo of await photos.all()) {
      await photo.scrollIntoViewIfNeeded()
      await expect(photo).toBeInViewport()
      await expect.poll(() => photo.evaluate((node) => (node as HTMLImageElement).naturalWidth)).toBeGreaterThan(0)
    }
    await expectNoHorizontalScroll(page)
  })

  test('thanh trên cùng nhảy theo phần đang xem khi cuộn', async ({ page }) => {
    await page.goto('/')
    await expectCurrentSection(page, 'Giới thiệu')
    for (const { id, label } of [...sections.slice(1), ...sections.slice(0, -1).reverse()]) {
      await page.evaluate((target) => {
        const top = document.getElementById(target)?.getBoundingClientRect().top ?? 0
        window.scrollBy({ top: top - 160, behavior: 'smooth' })
      }, id)
      await expectCurrentSection(page, label)
    }
    await page.evaluate(() => window.scrollTo(0, document.documentElement.scrollHeight))
    await expectCurrentSection(page, sections.at(-1)?.label ?? '')
  })

  test('bấm một mục thì tới đúng phần và tiêu đề không bị thanh che', async ({ page }) => {
    await page.goto('/')
    for (const { id, label } of [...sections].reverse()) {
      await sectionBar(page).getByRole('link', { name: label }).click()
      await expectCurrentSection(page, label)
      await expect(page.locator(`#${id}`)).toBeFocused()
      await expect(async () => {
        const header = await page.locator('header').boundingBox()
        const heading = await page.locator(`#${id}`).getByRole('heading').first().boundingBox()
        if (!header || !heading) throw new Error('Thiếu thanh trên hoặc tiêu đề')
        expect(heading.y).toBeGreaterThanOrEqual(header.y + header.height)
        expect(heading.y).toBeLessThan((page.viewportSize()?.height ?? 0) / 2)
      }).toPass({ timeout: 5000 })
    }
    await page.goto('/#features')
    await page.reload()
    await expectCurrentSection(page, 'Tính năng')
    await expect(async () => {
      const header = await page.locator('header').boundingBox()
      const section = await page.locator('#features').boundingBox()
      if (!header || !section) throw new Error('Thiếu thanh trên hoặc phần cần xem')
      expect(Math.abs(section.y - header.y - header.height)).toBeLessThanOrEqual(8)
    }).toPass({ timeout: 5000 })
  })

  test('hình 3D tự chuyển động, không có nút dừng', async ({ page }) => {
    await page.goto('/')
    await expect(page.locator('canvas')).toBeVisible()
    await page.waitForTimeout(1500)
    expect(await hiveMoves(page)).toBe(true)
    await expect(page.getByRole('main').getByRole('button')).toHaveCount(0)
  })

  test('người đã đăng nhập mở trang gốc thì vào thẳng CLB của tôi', async ({ page, account }) => {
    await loginAs(page, account.email, account.password)
    await page.goto('/')
    await page.waitForURL('**/clubs')
    await expect(page.getByRole('heading', { level: 1, name: title })).toHaveCount(0)
  })

  test('Admin mở trang gốc thì vào khu quản trị (NFR-SEC-06)', async ({ page }) => {
    await loginAsAdmin(page)
    await page.goto('/')
    await page.waitForURL('**/admin')
  })

  test('chế độ tối và giảm chuyển động vẫn hiện đủ trang', async ({ page }, testInfo) => {
    const errors = collectPageErrors(page)
    await useDarkTheme(page)
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await page.goto('/')
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
    await expect(page.locator('canvas')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Bắt đầu' }).first()).toBeVisible()
    await snap(page, testInfo, 'landingDarkReduced')
    expect(await hiveMoves(page)).toBe(false)
    expect(errors).toEqual([])
  })
})
