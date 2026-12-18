import { describe, expect, it } from 'vitest'
import { editBoundaryIndex, groupRolesByLevel } from './roleTiers'

const roles = [
  { id: 'treasurer', level: 2 },
  { id: 'member', level: 4 },
  { id: 'president', level: 1 },
  { id: 'vice', level: 2 },
  { id: 'head', level: 3 },
]

describe('groupRolesByLevel', () => {
  it('xếp cấp 1 lên trên và giữ thứ tự máy chủ trong cùng cấp', () => {
    const tiers = groupRolesByLevel(roles)
    expect(tiers.map((tier) => tier.level)).toEqual([1, 2, 3, 4])
    expect(tiers[1]?.roles.map((role) => role.id)).toEqual(['treasurer', 'vice'])
  })

  it('danh sách rỗng thì không có cấp nào', () => {
    expect(groupRolesByLevel([])).toEqual([])
  })
})

describe('editBoundaryIndex', () => {
  const tiers = groupRolesByLevel(roles)

  it('vạch ngăn đặt trước cấp đầu tiên thấp hơn thẩm quyền sửa', () => {
    expect(editBoundaryIndex(tiers, 1)).toBe(1)
    expect(editBoundaryIndex(tiers, 2)).toBe(2)
  })

  it('không có thẩm quyền, sửa được mọi cấp hoặc không cấp nào sửa được thì không kẻ vạch', () => {
    expect(editBoundaryIndex(tiers, null)).toBeNull()
    expect(editBoundaryIndex(tiers, 0)).toBeNull()
    expect(editBoundaryIndex(tiers, 4)).toBeNull()
  })
})
