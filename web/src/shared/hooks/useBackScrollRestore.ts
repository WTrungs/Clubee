import { useLayoutEffect } from 'react'
import { useLocation, useNavigationType } from 'react-router'

const savedPositions = new Map<string, number>()

export function useBackScrollRestore(): number | undefined {
  const location = useLocation()
  const navigationType = useNavigationType()
  useLayoutEffect(() => {
    const key = location.key
    return () => {
      savedPositions.set(key, window.scrollY)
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
