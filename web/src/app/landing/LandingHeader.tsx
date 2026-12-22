import { motion } from 'motion/react'
import { useCallback, useEffect, useId, useRef, type MouseEvent } from 'react'
import { Link } from 'react-router'
import { cn } from '@/shared/lib/cn'
import { spring } from '@/shared/motion/presets'
import { Button } from '@/shared/ui/Button'
import { LogoMark } from '@/shared/ui/Logo'
import { ThemeMenu } from '../ThemeMenu'
import { landingSections } from './landingContent'
import { useActiveSection } from './useActiveSection'
import { Wordmark } from './Wordmark'

const sectionIds = landingSections.map((section) => section.id)
const firstSection = landingSections[0].id
const USER_INPUTS = ['wheel', 'touchstart', 'pointerdown', 'keydown'] as const

const opensElsewhere = (event: MouseEvent) => event.metaKey || event.ctrlKey || event.shiftKey || event.altKey

function goToSection(id: string, behavior: ScrollBehavior) {
  const section = document.getElementById(id)
  if (!section) return
  section.focus({ preventScroll: true })
  section.scrollIntoView({ behavior, block: 'start' })
}

const smoothUnlessReduced = (): ScrollBehavior => (window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth')

export function LandingHeader() {
  const headerRef = useRef<HTMLElement>(null)
  const listRef = useRef<HTMLUListElement>(null)
  const indicatorId = useId()
  const active = useActiveSection(sectionIds, headerRef)

  useEffect(() => {
    const id = window.location.hash.slice(1)
    if (!landingSections.some((section) => section.id === id)) return
    goToSection(id, 'auto')
    const untilTouched = new AbortController()
    const stop = () => untilTouched.abort()
    for (const type of USER_INPUTS) window.addEventListener(type, stop, { passive: true, signal: untilTouched.signal })
    void document.fonts.ready.then(() => {
      if (untilTouched.signal.aborted) return
      goToSection(id, 'auto')
      stop()
    })
    return stop
  }, [])

  useEffect(() => {
    const list = listRef.current
    const link = list?.querySelector<HTMLElement>('[aria-current]')
    if (!list || !link) return
    const target = link.offsetLeft - (list.clientWidth - link.offsetWidth) / 2
    list.scrollLeft = target
  }, [active])

  const follow = useCallback((event: MouseEvent, id: string) => {
    if (opensElsewhere(event)) return
    event.preventDefault()
    goToSection(id, smoothUnlessReduced())
  }, [])

  return (
    <header ref={headerRef} className="shell-surface sticky top-0 z-30 border-b bg-background">
      <div className="mx-auto flex w-full max-w-6xl flex-wrap items-center justify-between gap-x-2 px-4 sm:px-6">
        <Link
          to="/"
          className="inline-flex h-16 min-w-0 items-center gap-2.5"
          aria-label="Clubee: trang chủ"
          onClick={(event) => {
            if (!opensElsewhere(event)) goToSection(firstSection, smoothUnlessReduced())
          }}
        >
          <LogoMark />
          <span className="hidden sm:inline">
            <Wordmark />
          </span>
        </Link>
        <motion.nav layoutRoot aria-label="Các phần của trang" className="order-last w-full min-w-0 lg:order-none lg:w-auto">
          <motion.ul
            ref={listRef}
            layoutScroll
            className="relative -mx-4 flex gap-1 overflow-x-auto px-4 pb-1.5 [scrollbar-width:none] sm:-mx-6 sm:px-6 lg:mx-0 lg:px-0 lg:pb-0"
          >
            {landingSections.map((section) => {
              const current = section.id === active
              return (
                <li key={section.id} className="shrink-0">
                  <a
                    href={`#${section.id}`}
                    aria-current={current ? 'location' : undefined}
                    onClick={(event) => follow(event, section.id)}
                    className={cn(
                      'relative flex h-11 items-center rounded-lg px-3 text-sm font-semibold transition-colors focus-visible:-outline-offset-2',
                      current ? 'text-on-primary-soft' : 'text-muted-foreground hover:text-foreground',
                    )}
                  >
                    {current && (
                      <motion.span layoutId={indicatorId} transition={spring} className="absolute inset-x-0 inset-y-1 rounded-lg bg-primary-soft" />
                    )}
                    <span className="relative">{section.label}</span>
                  </a>
                </li>
              )
            })}
          </motion.ul>
        </motion.nav>
        <nav aria-label="Tài khoản" className="flex h-16 shrink-0 items-center gap-1.5">
          <ThemeMenu />
          <Button asChild variant="outline" size="sm">
            <Link to="/login">Đăng nhập</Link>
          </Button>
          <Button asChild size="sm">
            <Link to="/register">Đăng ký</Link>
          </Button>
        </nav>
      </div>
    </header>
  )
}
