import type { ComponentProps } from 'react'
import { Link } from 'react-router'
import { useReturnState } from '@/shared/hooks/useReturnNavigation'

export function ReturnLink(props: Omit<ComponentProps<typeof Link>, 'state'>) {
  const returnState = useReturnState()
  return <Link {...props} state={returnState} />
}
