import { useLocation, useNavigate } from 'react-router'

export interface ReturnState {
  returnTo: string
  returnDepth?: number
}

export function readReturnState(state: unknown): ReturnState | null {
  if (typeof state !== 'object' || state === null) return null
  const { returnTo, returnDepth } = state as Record<string, unknown>
  if (typeof returnTo !== 'string' || !returnTo.startsWith('/') || returnTo.startsWith('//')) return null
  const depth = typeof returnDepth === 'number' && Number.isInteger(returnDepth) && returnDepth > 0 ? returnDepth : undefined
  return depth === undefined ? { returnTo } : { returnTo, returnDepth: depth }
}

export function chainReturnState(current: ReturnState | null, here: string): ReturnState {
  if (!current) return { returnTo: here, returnDepth: 1 }
  return current.returnDepth === undefined ? { returnTo: current.returnTo } : { returnTo: current.returnTo, returnDepth: current.returnDepth + 1 }
}

export function useReturnState(): ReturnState {
  const location = useLocation()
  return { returnTo: `${location.pathname}${location.search}`, returnDepth: 1 }
}

export function useChainedReturnState(): ReturnState {
  const location = useLocation()
  return chainReturnState(readReturnState(location.state), `${location.pathname}${location.search}`)
}

export function useGoBack(fallback: string) {
  const location = useLocation()
  const navigate = useNavigate()
  const target = readReturnState(location.state)
  return () => {
    if (target?.returnDepth) void navigate(-target.returnDepth)
    else void navigate(target?.returnTo ?? fallback)
  }
}
