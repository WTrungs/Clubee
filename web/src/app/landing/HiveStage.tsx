import { lazy, Suspense, useCallback, useState } from 'react'
import { HiveFallback } from './HiveFallback'
import { SceneBoundary } from './SceneBoundary'
import { supportsWebGL } from './supportsWebGL'

const HiveScene = lazy(() => import('./HiveScene'))

export function HiveStage() {
  const [failed, setFailed] = useState(() => !supportsWebGL())
  const fail = useCallback(() => setFailed(true), [])
  const fallback = <HiveFallback />
  return (
    <div className="mx-auto aspect-square w-full max-w-lg">
      {failed ? (
        fallback
      ) : (
        <SceneBoundary fallback={fallback}>
          <Suspense fallback={fallback}>
            <HiveScene onFail={fail} />
          </Suspense>
        </SceneBoundary>
      )}
    </div>
  )
}
