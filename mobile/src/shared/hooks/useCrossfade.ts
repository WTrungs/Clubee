import { useEffect, useRef, useState } from 'react'
import { Animated, Easing, Platform } from 'react-native'
import { useReducedMotion } from 'react-native-reanimated'

export function useCrossfade(count: number, { active, holdMs, fadeMs }: { active: boolean; holdMs: number; fadeMs: number }) {
  const [opacities] = useState(() => Array.from({ length: count }, (_, index) => new Animated.Value(index === 0 ? 1 : 0)))
  const currentRef = useRef(0)
  const reduceMotion = useReducedMotion()

  useEffect(() => {
    if (!active || opacities.length < 2) return
    const timer = setInterval(() => {
      const from = currentRef.current
      const to = (from + 1) % opacities.length
      const outgoing = opacities[from]!
      const incoming = opacities[to]!
      const incomingOnTop = to > from
      currentRef.current = to
      incoming.setValue(incomingOnTop ? 0 : 1)
      Animated.timing(incomingOnTop ? incoming : outgoing, {
        toValue: incomingOnTop ? 1 : 0,
        duration: reduceMotion ? 0 : fadeMs,
        easing: Easing.inOut(Easing.ease),
        useNativeDriver: Platform.OS !== 'web',
      }).start(() => outgoing.setValue(0))
    }, holdMs)
    return () => clearInterval(timer)
  }, [active, holdMs, fadeMs, opacities, reduceMotion])

  return opacities
}
