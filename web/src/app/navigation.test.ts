import { describe, expect, it } from 'vitest'
import { buildNavigation } from './navigation'

const labels = (sections: ReturnType<typeof buildNavigation>) => sections.map((section) => [section.title, section.items.map((item) => item.label)])
const clubLabels = (sections: ReturnType<typeof buildNavigation>) => sections.slice(1).flatMap((section) => section.items.map((item) => item.label))

describe('buildNavigation', () => {
  it('gives an admin only the admin area, never personal or club items (SRS 3.4)', () => {
    expect(labels(buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'ADMIN'))).toEqual([['Quản trị hệ thống', ['Số liệu', 'Tài khoản', 'CLB', 'Chuyển quyền chủ nhiệm']]])
  })

  it('gives a member the personal items, plus the club items when a club is open', () => {
    expect(labels(buildNavigation(undefined, undefined))).toEqual([['Cá nhân', ['CLB của tôi', 'Tìm CLB', 'Công việc của tôi', 'Lịch của tôi', 'Hoạt động của tôi']]])
    const inClub = buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER')
    expect(inClub[1]?.title).toBe('CLB Guitar Sinh viên')
    expect(inClub[1]?.items).toHaveLength(1)
    expect(inClub[1]?.items[0]).toMatchObject({ to: '/clubs/c-guitar', label: 'Tổng quan' })
  })

  it('groups the club items into collapsible sections, everything except the overview', () => {
    const board = buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', ['MANAGE_RECRUITMENT', 'VIEW_PERMISSIONS', 'VIEW_CLUB_REPORT'])
    expect(labels(board).slice(2)).toEqual([
      ['Hoạt động', ['Sự kiện', 'Sinh hoạt', 'Công việc', 'Tin tức']],
      ['Nhân sự', ['Thành viên', 'Tuyển thành viên', 'Cơ cấu', 'Điểm đóng góp']],
      ['Nguồn lực', ['Tài chính', 'Tài sản', 'Tài liệu']],
      ['Quản trị', ['Nhiệm kỳ', 'Phân quyền', 'Báo cáo']],
    ])
    expect(board.map((section) => section.collapsible ?? false)).toEqual([false, false, true, true, true, true])
    const member = buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', [])
    expect(labels(member).at(-1)).toEqual(['Quản trị', ['Nhiệm kỳ']])
  })

  it('shows recruitment only to those the server lets manage it (FR-REC-01)', () => {
    expect(clubLabels(buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', []))).not.toContain('Tuyển thành viên')
    for (const action of ['MANAGE_RECRUITMENT', 'VIEW_JUDGING'] as const) {
      const items = buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', [action]).flatMap((section) => section.items)
      expect(items.find((item) => item.label === 'Tuyển thành viên')?.to).toBe('/clubs/c-guitar/recruitments')
    }
  })

  it('shows Reports with any one of the report permissions (FR-RPT-03, 04, 06)', () => {
    expect(clubLabels(buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', []))).not.toContain('Báo cáo')
    for (const action of ['VIEW_CLUB_REPORT', 'VIEW_DEPARTMENT_REPORTS', 'VIEW_AUDIT_LOG'] as const) {
      const items = buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'MEMBER', [action]).flatMap((section) => section.items)
      expect(items.find((item) => item.label === 'Báo cáo')?.to).toBe('/clubs/c-guitar/reports')
    }
  })

  it('gives an event guest only the Events item of the host club (FR-EVT-07, SRS 3.5)', () => {
    const guest = buildNavigation('c-guitar', 'CLB Guitar Sinh viên', 'USER', 'EVENT_GUEST')
    expect(labels(guest)).toHaveLength(2)
    expect(labels(guest)[1]).toEqual(['CLB Guitar Sinh viên', ['Sự kiện']])
    expect(guest[1]?.items[0]?.to).toBe('/clubs/c-guitar/events')
    expect(guest[1]?.collapsible).toBeUndefined()
  })
})
