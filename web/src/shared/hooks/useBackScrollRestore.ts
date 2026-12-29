import { useEffect, useLayoutEffect, useRef } from 'react'
import { useLocation, useNavigationType } from 'react-router'

const savedPositions = new Map<string, number>()

export function useBackScrollRestore(): number | undefined {
  const location = useLocation()
  const navigationType = useNavigationType()
  const lastY = useRef(0)
  useEffect(() => {
    const track = () => {
      lastY.current = window.scrollY
    }
    track()
    window.addEventListener('scroll', track, { passive: true })
    return () => window.removeEventListener('scroll', track)
  }, [])
  useLayoutEffect(() => {
    const key = location.key
    return () => {
      savedPositions.set(key, lastY.current)
    }
  }, [location.key])
  return navigationType === 'POP' ? savedPositions.get(location.key) : undefined
}

export function ScrollToOnMount({ y }: { y: number | undefined }) {
  useLayoutEffect(() => {
    if (y !== undefined && y > 0) window.scrollTo(0, y)
  }, [y])
  return null
}
