import { Badge } from '@/shared/ui/Badge'
import type { AssetQuantities } from '../model/assetTypes'
import { conditionParts } from '../viewModel/assetDisplay'

/** Số chiếc theo tình trạng, ví dụ "Tốt 5 · Hỏng 1"; có chữ đi kèm nên không chỉ dựa vào màu. */
export function ConditionBadges({ quantities }: { quantities: AssetQuantities }) {
  return (
    <span className="flex flex-wrap gap-1.5" aria-label="Tình trạng">
      {conditionParts(quantities).map((part) => (
        <Badge key={part.key} tone={part.tone} dot>
          {part.label} {part.count}
        </Badge>
      ))}
    </span>
  )
}
