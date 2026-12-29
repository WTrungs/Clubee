import { describe, expect, it } from 'vitest'
import type { MemberSummary } from '@/features/member/model/memberTypes'
import { groupMembersByDepartment } from './membersByDepartment'

const member = (id: string, fullName: string, department: { id: string; name: string } | null): MemberSummary => ({
  membershipId: id,
  person: { id: `u-${id}`, fullName },
  status: 'ACTIVE',
  department,
  positionTitles: [],
  displayTitle: null,
  joinedOn: null,
  contact: null,
  studentId: null,
  facultyName: null,
  className: null,
  version: 1,
})

const media = { id: 'd-media', name: 'Truyền thông' }
const music = { id: 'd-music', name: 'Chuyên môn' }

describe('thành viên theo ban ở trang Cơ cấu (FR-ORG-06, FR-ORG-07)', () => {
  it('giữ thứ tự ban của máy chủ, xếp người theo tên, người chưa thuộc ban ở cuối', () => {
    const groups = groupMembersByDepartment(
      [member('1', 'Lê Thu Hà', media), member('2', 'Bùi Đức Long', null), member('3', 'Đặng Khánh Linh', media), member('4', 'Trần Quốc Bảo', music)],
      [music, media],
    )
    expect(groups.map((group) => group.department?.name ?? 'Chưa thuộc ban')).toEqual(['Chuyên môn', 'Truyền thông', 'Chưa thuộc ban'])
    expect(groups[1]?.members.map((item) => item.person.fullName)).toEqual(['Đặng Khánh Linh', 'Lê Thu Hà'])
    expect(groups[2]?.members.map((item) => item.person.fullName)).toEqual(['Bùi Đức Long'])
  })

  it('ban chưa có ai vẫn hiện; không có người chưa thuộc ban thì không có nhóm đó', () => {
    const groups = groupMembersByDepartment([member('1', 'Lê Thu Hà', media)], [music, media])
    expect(groups.map((group) => [group.key, group.members.length])).toEqual([
      ['d-music', 0],
      ['d-media', 1],
    ])
  })

  it('người thuộc ban không có trong danh sách ban vẫn được gom riêng', () => {
    const other = { id: 'd-old', name: 'Hậu cần' }
    const groups = groupMembersByDepartment([member('1', 'Lê Thu Hà', other)], [media])
    expect(groups.map((group) => group.department?.name)).toEqual(['Truyền thông', 'Hậu cần'])
  })
})
