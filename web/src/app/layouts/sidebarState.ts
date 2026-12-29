import { useState } from 'react'

const SIDEBAR_COLLAPSED_KEY = 'clubee.sidebarCollapsed'

/** Thanh bên có đang thu gọn không (chỉ màn từ 1024 px); không đọc được bộ nhớ thì coi như mở rộng. */
export function readSidebarCollapsed(): boolean {
  try {
    return localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === '1'
  } catch {
    return false
  }
}

export function rememberSidebarCollapsed(collapsed: boolean): void {
  try {
    if (collapsed) localStorage.setItem(SIDEBAR_COLLAPSED_KEY, '1')
    else localStorage.removeItem(SIDEBAR_COLLAPSED_KEY)
  } catch {
    // Storage may be blocked; the sidebar then only stays collapsed until reload.
  }
}

export function useSidebarCollapsed(): [boolean, () => void] {
  const [collapsed, setCollapsed] = useState(readSidebarCollapsed)
  const toggle = () =>
    setCollapsed((current) => {
      rememberSidebarCollapsed(!current)
      return !current
    })
  return [collapsed, toggle]
}
