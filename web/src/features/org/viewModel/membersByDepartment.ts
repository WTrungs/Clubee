import type { DepartmentRef, MemberSummary } from '@/features/member/model/memberTypes'

export interface DepartmentGroup {
  key: string
  department: DepartmentRef | null
  members: MemberSummary[]
}

const byName = (a: MemberSummary, b: MemberSummary) => a.person.fullName.localeCompare(b.person.fullName, 'vi')

export function groupMembersByDepartment(members: MemberSummary[], departments: DepartmentRef[]): DepartmentGroup[] {
  const groups = new Map<string, DepartmentGroup>(departments.map((department) => [department.id, { key: department.id, department, members: [] }]))
  const unassigned: MemberSummary[] = []
  for (const member of members) {
    if (!member.department) {
      unassigned.push(member)
      continue
    }
    const group = groups.get(member.department.id) ?? { key: member.department.id, department: member.department, members: [] }
    group.members.push(member)
    groups.set(member.department.id, group)
  }
  const sorted = [...groups.values()].map((group) => ({ ...group, members: group.members.toSorted(byName) }))
  return unassigned.length > 0 ? [...sorted, { key: 'none', department: null, members: unassigned.toSorted(byName) }] : sorted
}
