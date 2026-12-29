import { render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ThemeProvider } from '@/shared/theme/ThemeProvider'
import { TooltipProvider } from '@/shared/ui/Tooltip'
import { createTestWrapper } from '@/testUtils'
import { activities, features } from './landingContent'
import { LandingPage } from './LandingPage'

class IdleObserver {
  observe() {}
  unobserve() {}
  disconnect() {}
}

beforeEach(() => vi.stubGlobal('IntersectionObserver', IdleObserver))
afterEach(() => vi.unstubAllGlobals())

function renderLanding() {
  const { wrapper: Wrapper } = createTestWrapper('/')
  render(
    <ThemeProvider>
      <TooltipProvider>
        <Wrapper>
          <LandingPage />
        </Wrapper>
      </TooltipProvider>
    </ThemeProvider>,
  )
}

describe('LandingPage', () => {
  it('introduces Clubee with one main heading and sends guests to sign up or sign in', () => {
    renderLanding()
    expect(screen.getByRole('heading', { level: 1, name: 'Mọi hoạt động của CLB trên cùng một nền tảng' })).toBeInTheDocument()
    const account = screen.getByRole('navigation', { name: 'Tài khoản' })
    expect(within(account).getByRole('link', { name: 'Đăng nhập' })).toHaveAttribute('href', '/login')
    expect(within(account).getByRole('link', { name: 'Đăng ký' })).toHaveAttribute('href', '/register')
    const starts = screen.getAllByRole('link', { name: 'Bắt đầu' })
    expect(starts).toHaveLength(2)
    for (const link of starts) expect(link).toHaveAttribute('href', '/register')
  })

  it('lists the main features', () => {
    renderLanding()
    const featureList = screen.getByRole('region', { name: 'Từ thành viên tới quỹ, việc nào cũng được theo dõi rõ ràng' })
    for (const feature of features) expect(within(featureList).getByRole('heading', { name: feature.title })).toBeInTheDocument()
  })

  it('shows one described photo for every club activity', () => {
    renderLanding()
    const gallery = screen.getByRole('region', { name: /^Xem các CLB đang làm\sgì trước khi tham gia$/ })
    expect(within(gallery).getAllByRole('img')).toHaveLength(activities.length)
    for (const activity of activities) {
      const card = within(gallery).getByRole('heading', { name: activity.title }).closest('li')
      if (!card) throw new Error(`Thiếu thẻ ${activity.title}`)
      expect(within(card).getByRole('img', { name: activity.image.alt })).toBeInTheDocument()
      expect(within(card).getByText(activity.club)).toBeInTheDocument()
    }
  })

  it('links the top bar to every section of the page and marks the first one as current', () => {
    renderLanding()
    const bar = screen.getByRole('navigation', { name: 'Các phần của trang' })
    const links = within(bar).getAllByRole('link')
    expect(links.map((link) => link.textContent)).toEqual(['Giới thiệu', 'Tính năng', 'Hoạt động'])
    for (const link of links) {
      const id = link.getAttribute('href')?.slice(1) ?? ''
      expect(document.getElementById(id)?.tagName).toBe('SECTION')
    }
    expect(within(bar).getByRole('link', { current: 'location' })).toHaveTextContent('Giới thiệu')
  })

  it('speaks to visitors: no requirement codes, no hive talk, no digits', () => {
    renderLanding()
    const text = document.body.textContent ?? ''
    expect(text).not.toMatch(/\b(FR|BR|NFR|IF)-/)
    expect(text.toLowerCase()).not.toContain('tổ ong')
    expect(text).not.toMatch(/\d/)
  })

  it('shows the still hive picture when the browser has no WebGL', () => {
    renderLanding()
    expect(screen.getByTestId('hive-fallback')).toBeInTheDocument()
  })
})
