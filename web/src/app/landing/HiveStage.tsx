import { Pause, Play } from 'lucide-react'
import { lazy, Suspense, useCallback, useState } from 'react'
import { useMediaQuery } from '@/shared/hooks/useMediaQuery'
import { Button } from '@/shared/ui/Button'
import { Tooltip } from '@/shared/ui/Tooltip'
import { HiveFallback } from './HiveFallback'
import { SceneBoundary } from './SceneBoundary'
import { supportsWebGL } from './supportsWebGL'

const HiveScene = lazy(() => import('./HiveScene'))

function MotionToggle({ paused, onToggle }: { paused: boolean; onToggle: () => void }) {
  const reduced = useMediaQuery('(prefers-reduced-motion: reduce)')
  if (reduced) return null
  const label = paused ? 'Phát chuyển động' : 'Dừng chuyển động'
  const Icon = paused ? Play : Pause
  return (
    <Tooltip content={label}>
      <Button
        variant="ghost"
        size="iconSm"
        aria-label={label}
        onClick={onToggle}
        className="absolute right-0 bottom-0 text-muted-foreground hover:text-foreground"
      >
        <Icon aria-hidden />
      </Button>
    </Tooltip>
  )
}

export function HiveStage() {
  const [failed, setFailed] = useState(() => !supportsWebGL())
  const [paused, setPaused] = useState(false)
  const fail = useCallback(() => setFailed(true), [])
  const fallback = <HiveFallback />
  return (
    <div className="relative mx-auto aspect-square w-full max-w-lg">
      {failed ? (
        fallback
      ) : (
        <SceneBoundary fallback={fallback}>
          <Suspense fallback={fallback}>
            <HiveScene paused={paused} onFail={fail} />
            <MotionToggle paused={paused} onToggle={() => setPaused((value) => !value)} />
          </Suspense>
        </SceneBoundary>
      )}
    </div>
  )
}
