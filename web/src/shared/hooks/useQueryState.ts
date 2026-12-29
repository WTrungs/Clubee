import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router'
import { readText, writeText } from '@/shared/lib/queryParams'
import { useQueryParams } from './useQueryParams'

export type QueryChange = (next: URLSearchParams) => void

export function useQueryUpdater() {
  const [searchParams, setQueryParams] = useQueryParams()
  const { state } = useLocation()
  const latest = useRef({ searchParams, state, setQueryParams })
  useLayoutEffect(() => {
    latest.current = { searchParams, state, setQueryParams }
  }, [searchParams, state, setQueryParams])
  const update = useCallback((change: QueryChange) => {
    const current = latest.current
    const next = new URLSearchParams(current.searchParams)
    change(next)
    current.searchParams = next
    current.setQueryParams(next, { replace: true, state: current.state })
  }, [])
  return [searchParams, update] as const
}

export const KEYWORD_DELAY_MS = 300

export function useUrlKeyword(searchParams: URLSearchParams, update: (change: QueryChange) => void, name: string, onCommit?: QueryChange) {
  const committed = readText(searchParams, name)
  const [keyword, setKeywordState] = useState(committed)
  const [seen, setSeen] = useState(committed)
  const [written, setWritten] = useState(committed)
  if (committed !== seen) {
    setSeen(committed)
    if (committed !== written) setKeywordState(committed)
  }
  const timer = useRef(0)
  useEffect(() => {
    const pending = timer
    return () => window.clearTimeout(pending.current)
  }, [])
  const setKeyword = (value: string) => {
    setKeywordState(value)
    window.clearTimeout(timer.current)
    timer.current = window.setTimeout(() => {
      const text = value.trim()
      setWritten(text)
      update((next) => {
        if (readText(next, name) === text) return
        writeText(next, name, text)
        onCommit?.(next)
      })
    }, KEYWORD_DELAY_MS)
  }
  return { keyword, setKeyword, committed }
}
