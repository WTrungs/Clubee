import { useState } from 'react'
import { matchPath } from 'react-router'
import type { NavSection } from '../navigation'

const NAV_GROUPS_KEY = 'clubee.navGroups'

export function readOpenGroups(): string[] {
  try {
    const parsed: unknown = JSON.parse(localStorage.getItem(NAV_GROUPS_KEY) ?? '[]')
    return Array.isArray(parsed) ? parsed.filter((item): item is string => typeof item === 'string') : []
  } catch {
    return []
  }
}

export function rememberOpenGroups(groups: readonly string[]): boolean {
  try {
    localStorage.setItem(NAV_GROUPS_KEY, JSON.stringify(groups))
    return true
  } catch {
    return false
  }
}

export function activeGroupOf(sections: readonly NavSection[], pathname: string): string | null {
  const group = sections.find((section) => section.collapsible && section.items.some((item) => matchPath({ path: item.to, end: item.end ?? false }, pathname)))
  return group?.title ?? null
}

const withGroup = (groups: string[], group: string | null) => (group && !groups.includes(group) ? [...groups, group] : groups)

export interface NavGroupsViewModel {
  isOpen: (title: string) => boolean
  toggle: (title: string) => void
}

export function useNavGroups(sections: readonly NavSection[], pathname: string): NavGroupsViewModel {
  const active = activeGroupOf(sections, pathname)
  const [open, setOpen] = useState(() => withGroup(readOpenGroups(), active))
  const place = `${pathname}|${active ?? ''}`
  const [seenPlace, setSeenPlace] = useState(place)
  if (place !== seenPlace) {
    setSeenPlace(place)
    setOpen(withGroup(open, active))
  }
  const toggle = (title: string) => {
    const next = open.includes(title) ? open.filter((item) => item !== title) : [...open, title]
    setOpen(next)
    rememberOpenGroups(next)
  }
  return { isOpen: (title) => open.includes(title), toggle }
}
