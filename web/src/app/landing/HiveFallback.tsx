import { cn } from '@/shared/lib/cn'
import { buildHive } from './hiveLayout'

const SPACING = 1.08
const RADIUS = 1
const SQUASH = 0.6
const depthOf = (ring: number) => (ring === 0 ? 0.9 : ring === 1 ? 0.62 : 0.4)

const corner = (cx: number, cy: number, index: number) => {
  const angle = ((60 * index - 90) * Math.PI) / 180
  return `${(cx + RADIUS * Math.cos(angle)).toFixed(3)},${(cy + RADIUS * Math.sin(angle) * SQUASH).toFixed(3)}`
}

const topPoints = (cx: number, cy: number) => [0, 1, 2, 3, 4, 5].map((index) => corner(cx, cy, index)).join(' ')

const sidePoints = (cx: number, cy: number, depth: number) =>
  [...[1, 2, 3, 4, 5].map((index) => corner(cx, cy, index)), ...[5, 4, 3, 2, 1].map((index) => corner(cx, cy + depth, index))].join(' ')

const cells = [...buildHive(2, SPACING)].sort((a, b) => a.z - b.z || a.x - b.x)

const fillOf = (ring: number) => (ring === 0 ? 'fill-hive-core' : ring === 1 ? 'fill-hive-inner' : 'fill-hive-outer')

export function HiveFallback({ className }: { className?: string }) {
  return (
    <svg aria-hidden viewBox="-5.4 -4.4 10.8 9.2" className={cn('size-full', className)} data-testid="hive-fallback">
      {cells.map((cell) => {
        const depth = depthOf(cell.ring)
        const top = cell.z * SQUASH - depth
        return (
          <g key={`${cell.q}:${cell.r}`} className="stroke-hive-edge" strokeWidth={0.04} strokeLinejoin="round">
            <polygon points={sidePoints(cell.x, top, depth)} className={cn(fillOf(cell.ring), 'opacity-60')} />
            <polygon points={topPoints(cell.x, top)} className={fillOf(cell.ring)} />
          </g>
        )
      })}
    </svg>
  )
}
