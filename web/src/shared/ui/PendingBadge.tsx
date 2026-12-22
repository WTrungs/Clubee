import { Badge } from './Badge'

export function PendingBadge({ count }: { count: number }) {
  if (count <= 0) return null
  return <Badge tone="warning">{`${count} chờ bạn xử lý`}</Badge>
}
