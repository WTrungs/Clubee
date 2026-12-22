import { useId } from 'react'
import { Link } from 'react-router'
import { MemberStatusBadge } from '@/features/member/view/MemberTable'
import { memberPath } from '@/features/member/viewModel/memberPaths'
import { Avatar } from '@/shared/ui/Avatar'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ErrorState } from '@/shared/ui/StateViews'
import type { DepartmentGroup } from '../viewModel/membersByDepartment'

interface MembersByDepartmentProps {
  clubId: string
  groups: DepartmentGroup[]
  loading: boolean
  error: unknown
  onRetry: () => void
  shown: number
  total: number
  membersPath: string
}

function Group({ clubId, group }: { clubId: string; group: DepartmentGroup }) {
  const headingId = useId()
  return (
    <section aria-labelledby={headingId}>
      <h3 id={headingId} className="flex items-baseline justify-between gap-2 text-sm font-semibold">
        <span className="truncate">{group.department ? `Ban ${group.department.name}` : 'Chưa thuộc ban'}</span>
        <span className="shrink-0 text-xs font-medium text-muted-foreground tabular-nums">{group.members.length} người</span>
      </h3>
      {group.members.length === 0 ? (
        <p className="mt-1.5 text-sm text-muted-foreground">Chưa có thành viên.</p>
      ) : (
        <ul className="mt-1 divide-y divide-border/60">
          {group.members.map((member) => {
            const title = member.positionTitles[0] ?? member.displayTitle
            return (
              <li key={member.membershipId}>
                <Link
                  to={memberPath(clubId, member.membershipId)}
                  className="-mx-2 flex items-center gap-2.5 rounded-lg px-2 py-2 text-sm transition-colors hover:bg-muted/60 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                >
                  <Avatar name={member.person.fullName} size="xs" />
                  <span className="min-w-0 flex-1">
                    <span className="block truncate font-medium">{member.person.fullName}</span>
                    {title && <span className="block truncate text-xs text-muted-foreground">{title}</span>}
                  </span>
                  {member.status !== 'ACTIVE' && <MemberStatusBadge status={member.status} />}
                </Link>
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )
}

export function MembersByDepartment({ clubId, groups, loading, error, onRetry, shown, total, membersPath }: MembersByDepartmentProps) {
  const headingId = useId()
  return (
    <section aria-labelledby={headingId} className="space-y-4">
      <div className="flex items-baseline justify-between gap-2">
        <h2 id={headingId} className="text-base font-bold">
          Thành viên theo ban
        </h2>
        <Link to={membersPath} className="shrink-0 text-sm font-semibold text-primary underline-offset-2 hover:underline">
          Trang Thành viên
        </Link>
      </div>
      {loading && <Skeleton role="status" aria-label="Đang tải thành viên theo ban" className="h-48 w-full rounded-xl" />}
      {Boolean(error) && <ErrorState error={error} onRetry={onRetry} />}
      {!loading && !error && (
        <>
          {total > shown && (
            <p className="text-xs text-muted-foreground">
              Hiện {shown}/{total} người; xem đủ ở{' '}
              <Link to={membersPath} className="font-semibold text-primary underline-offset-2 hover:underline">
                trang Thành viên
              </Link>
              .
            </p>
          )}
          <div className="space-y-5">
            {groups.map((group) => (
              <Group key={group.key} clubId={clubId} group={group} />
            ))}
          </div>
        </>
      )}
    </section>
  )
}
