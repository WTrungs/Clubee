import { useCallback } from 'react'
import { useSearchParams, type SetURLSearchParams } from 'react-router'

export function useQueryParams() {
  const [searchParams, setSearchParams] = useSearchParams()
  const setQueryParams = useCallback<SetURLSearchParams>(
    (nextInit, navigateOptions) => setSearchParams(nextInit, { preventScrollReset: true, ...navigateOptions }),
    [setSearchParams],
  )
  return [searchParams, setQueryParams] as const
}
