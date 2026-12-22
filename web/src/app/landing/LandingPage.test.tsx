import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { ThemeProvider } from '@/shared/theme/ThemeProvider'
import { TooltipProvider } from '@/shared/ui/Tooltip'
import { createTestWrapper } from '@/testUtils'
import { features } from './landingContent'
import { LandingPage } from './LandingPage'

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
  it('introduces Clubee with one main heading and sends guests to sign up, sign in or the club directory', () => {
    renderLanding()
    expect(screen.getByRole('heading', { level: 1, name: 'Mọi hoạt động của CLB, gọn trong một tổ ong' })).toBeInTheDocument()
    const account = screen.getByRole('navigation', { name: 'Tài khoản' })
    expect(within(account).getByRole('link', { name: 'Đăng nhập' })).toHaveAttribute('href', '/login')
    expect(within(account).getByRole('link', { name: 'Đăng ký' })).toHaveAttribute('href', '/register')
    for (const link of screen.getAllByRole('link', { name: 'Tạo tài khoản' })) expect(link).toHaveAttribute('href', '/register')
    expect(screen.getByRole('link', { name: 'Xem danh sách CLB' })).toHaveAttribute('href', '/explore')
  })

  it('lists the six main features, the three steps and the three audiences', () => {
    renderLanding()
    const featureList = screen.getByRole('region', { name: 'Mỗi ô trong tổ ong là một việc của CLB' })
    for (const feature of features) expect(within(featureList).getByRole('heading', { name: feature.title })).toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: 'Ba bước để CLB chạy trên Clubee' })).getAllByRole('listitem')).toHaveLength(3)
    expect(within(screen.getByRole('region', { name: 'Mỗi người một góc nhìn' })).getAllByRole('listitem')).toHaveLength(3)
  })

  it('links the top bar to every section of the page and marks the first one as current', () => {
    renderLanding()
    const bar = screen.getByRole('navigation', { name: 'Các phần của trang' })
    const links = within(bar).getAllByRole('link')
    expect(links.map((link) => link.textContent)).toEqual(['Giới thiệu', 'Tính năng', 'Cách bắt đầu', 'Dành cho ai'])
    for (const link of links) {
      const id = link.getAttribute('href')?.slice(1) ?? ''
      expect(document.getElementById(id)?.tagName).toBe('SECTION')
    }
    expect(within(bar).getByRole('link', { current: 'location' })).toHaveTextContent('Giới thiệu')
  })

  it('shows the still hive picture when the browser has no WebGL', () => {
    renderLanding()
    expect(screen.getByTestId('hive-fallback')).toBeInTheDocument()
  })
})
