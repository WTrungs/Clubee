import { useEffect, useState, type RefObject } from 'react'

const READING_LINE = 0.3
const END_TOLERANCE = 2

interface Viewport {
  headerBottom: number
  height: number
  atEnd: boolean
}

export function pickActiveSection(tops: readonly number[], { headerBottom, height, atEnd }: Viewport): number {
  if (atEnd) return Math.max(0, tops.length - 1)
  const line = headerBottom + (height - headerBottom) * READING_LINE
  return Math.max(
    0,
    tops.findLastIndex((top) => top <= line),
  )
}

export function useActiveSection(ids: readonly string[], headerRef: RefObject<HTMLElement | null>): string | undefined {
  const [active, setActive] = useState(ids[0])

  useEffect(() => {
    let frame = 0
    const update = () => {
      frame = 0
      const tops = ids.map((id) => document.getElementById(id)?.getBoundingClientRect().top ?? Number.POSITIVE_INFINITY)
      const { scrollHeight, clientHeight } = document.documentElement
      const scrollable = scrollHeight - clientHeight
      setActive(
        ids[
          pickActiveSection(tops, {
            headerBottom: headerRef.current?.getBoundingClientRect().bottom ?? 0,
            height: clientHeight,
            atEnd: scrollable > END_TOLERANCE && window.scrollY >= scrollable - END_TOLERANCE,
          })
        ],
      )
    }
    const schedule = () => {
      if (!frame) frame = requestAnimationFrame(update)
    }
    schedule()
    window.addEventListener('scroll', schedule, { passive: true })
    window.addEventListener('resize', schedule)
    return () => {
      if (frame) cancelAnimationFrame(frame)
      window.removeEventListener('scroll', schedule)
      window.removeEventListener('resize', schedule)
    }
  }, [ids, headerRef])

  return active
}
