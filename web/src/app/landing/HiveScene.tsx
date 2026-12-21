import { useEffect, useRef } from 'react'
import {
  AmbientLight,
  CylinderGeometry,
  DirectionalLight,
  EdgesGeometry,
  Group,
  LineBasicMaterial,
  LineSegments,
  Mesh,
  MeshStandardMaterial,
  PerspectiveCamera,
  Raycaster,
  Scene,
  Vector2,
  WebGLRenderer,
} from 'three'
import { buildHive, damp, introProgress, introTotal, isSettled, pointerTilt, scrollProgress } from './hiveLayout'
import { useSceneColors, type SceneColors } from './useSceneColors'

const CELL_RADIUS = 1
const SPACING = 1.08
const CELL_HEIGHT = 0.5
const heightOf = (ring: number) => (ring === 0 ? 1.6 : ring === 1 ? 1.1 : 0.7)
const INTRO_DROP = 1.2
const HOVER_LIFT = 0.35
const SCROLL_SPREAD = 0.3
const SCROLL_TURN = 0.9
const SCROLL_TILT = 0.35
const FIT_RADIUS = 5.3
const CAMERA_FOV = 32
const MAX_PIXEL_RATIO = 1.75
const LAMBDA = 7

type Motion = { scroll: number; tiltX: number; tiltY: number }
const MOTION_KEYS: readonly (keyof Motion)[] = ['scroll', 'tiltX', 'tiltY']

interface HiveHandle {
  setColors(colors: SceneColors): void
}

export default function HiveScene({ onFail }: { onFail: () => void }) {
  const containerRef = useRef<HTMLDivElement>(null)
  const handleRef = useRef<HiveHandle | null>(null)
  const colors = useSceneColors()
  const colorsRef = useRef(colors)
  const onFailRef = useRef(onFail)

  useEffect(() => {
    onFailRef.current = onFail
  }, [onFail])

  useEffect(() => {
    colorsRef.current = colors
    if (colors) handleRef.current?.setColors(colors)
  }, [colors])

  useEffect(() => {
    const container = containerRef.current
    if (!container) return

    let renderer: WebGLRenderer
    try {
      renderer = new WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'low-power' })
    } catch {
      onFailRef.current()
      return
    }
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, MAX_PIXEL_RATIO))
    renderer.setClearColor(0x000000, 0)
    renderer.domElement.className = 'block size-full'
    container.appendChild(renderer.domElement)

    const scene = new Scene()
    const camera = new PerspectiveCamera(CAMERA_FOV, 1, 0.1, 100)
    scene.add(new AmbientLight(undefined, 1.5))
    const sun = new DirectionalLight(undefined, 2.2)
    sun.position.set(-4, 10, 6)
    scene.add(sun)

    const geometry = new CylinderGeometry(CELL_RADIUS, CELL_RADIUS, CELL_HEIGHT, 6)
    geometry.translate(0, CELL_HEIGHT / 2, 0)
    const edges = new EdgesGeometry(geometry)
    const materials = {
      brand: new MeshStandardMaterial({ flatShading: true, roughness: 0.85, metalness: 0 }),
      primary: new MeshStandardMaterial({ flatShading: true, roughness: 0.85, metalness: 0 }),
      muted: new MeshStandardMaterial({ flatShading: true, roughness: 0.9, metalness: 0 }),
    }
    const lineMaterial = new LineBasicMaterial()

    const hive = new Group()
    scene.add(hive)
    const cells = buildHive(2, SPACING)
    const items = cells.map((cell) => {
      const material = cell.ring === 0 ? materials.brand : cell.ring === 1 ? materials.primary : materials.muted
      const mesh = new Mesh(geometry, material)
      mesh.add(new LineSegments(edges, lineMaterial))
      hive.add(mesh)
      return { cell, mesh, lift: 0 }
    })
    const meshes = items.map((item) => item.mesh)

    const reduceQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
    const hoverQuery = window.matchMedia('(hover: hover) and (pointer: fine)')
    let reduced = reduceQuery.matches
    const introLength = introTotal(cells)
    let introStart = performance.now()
    let introDone = reduced
    const target: Motion = { scroll: 0, tiltX: 0, tiltY: 0 }
    const current: Motion = { scroll: 0, tiltX: 0, tiltY: 0 }
    let hovered = -1
    let frame = 0
    let lastTime = 0
    let visible = true
    const raycaster = new Raycaster()
    const pointer = new Vector2()

    const render = (now: number) => {
      frame = 0
      const dt = lastTime ? Math.min((now - lastTime) / 1000, 0.05) : 1 / 60
      lastTime = now
      let moving = false

      const elapsed = (now - introStart) / 1000
      if (!introDone) {
        introDone = elapsed >= introLength
        moving = !introDone
      }

      for (const key of MOTION_KEYS) {
        current[key] = reduced ? target[key] : damp(current[key], target[key], LAMBDA, dt)
        if (isSettled(current[key], target[key])) current[key] = target[key]
        else moving = true
      }

      hive.rotation.set(current.tiltX + current.scroll * SCROLL_TILT, current.scroll * SCROLL_TURN, -current.tiltY)
      const spread = 1 + current.scroll * SCROLL_SPREAD

      items.forEach((item, index) => {
        const { cell, mesh } = item
        const rise = introDone ? 1 : introProgress(cell, elapsed)
        const liftTarget = index === hovered ? HOVER_LIFT : 0
        item.lift = reduced ? liftTarget : damp(item.lift, liftTarget, LAMBDA * 1.5, dt)
        if (isSettled(item.lift, liftTarget)) item.lift = liftTarget
        else moving = true
        const size = Math.max(rise, 0.001)
        mesh.scale.set(size, heightOf(cell.ring) * size, size)
        mesh.position.set(cell.x * spread, (1 - rise) * INTRO_DROP + item.lift, cell.z * spread)
      })

      renderer.render(scene, camera)
      if (moving && visible) frame = requestAnimationFrame(render)
      else lastTime = 0
    }

    const requestRender = () => {
      if (!frame && visible) frame = requestAnimationFrame(render)
    }

    const resize = () => {
      const width = container.clientWidth
      const height = container.clientHeight
      if (width === 0 || height === 0) return
      renderer.setSize(width, height, false)
      camera.aspect = width / height
      const distance = FIT_RADIUS / (Math.tan(((CAMERA_FOV / 2) * Math.PI) / 180) * Math.min(1, camera.aspect))
      camera.position.set(0, distance * 0.68, distance * 0.73)
      camera.lookAt(0, 0.4, 0)
      camera.updateProjectionMatrix()
      requestRender()
    }

    const setColors = (next: SceneColors) => {
      materials.brand.color.setHex(next.brand)
      materials.primary.color.setHex(next.primary)
      materials.muted.color.setHex(next.muted)
      lineMaterial.color.setHex(next.border)
      requestRender()
    }
    handleRef.current = { setColors }
    if (colorsRef.current) setColors(colorsRef.current)

    const onScroll = () => {
      target.scroll = reduced ? 0 : scrollProgress(-window.scrollY, window.innerHeight)
      requestRender()
    }

    const onPointerMove = (event: PointerEvent) => {
      if (reduced || !hoverQuery.matches || event.pointerType !== 'mouse') return
      const rect = container.getBoundingClientRect()
      const tilt = pointerTilt(event.clientX, event.clientY, rect)
      target.tiltX = tilt.x
      target.tiltY = tilt.y
      const inside = event.clientX >= rect.left && event.clientX <= rect.right && event.clientY >= rect.top && event.clientY <= rect.bottom
      hovered = -1
      if (inside) {
        pointer.set(((event.clientX - rect.left) / rect.width) * 2 - 1, -((event.clientY - rect.top) / rect.height) * 2 + 1)
        raycaster.setFromCamera(pointer, camera)
        const [hit] = raycaster.intersectObjects(meshes, false)
        if (hit) hovered = items.findIndex((item) => item.mesh === hit.object)
      }
      requestRender()
    }

    const onPointerLeave = () => {
      target.tiltX = 0
      target.tiltY = 0
      hovered = -1
      requestRender()
    }

    const onReduceChange = (event: MediaQueryListEvent) => {
      reduced = event.matches
      if (reduced) {
        introDone = true
        target.scroll = 0
        onPointerLeave()
      } else {
        onScroll()
      }
    }

    const onContextLost = (event: Event) => {
      event.preventDefault()
      onFailRef.current()
    }

    const resizeObserver = new ResizeObserver(resize)
    resizeObserver.observe(container)
    const visibilityObserver = new IntersectionObserver((entries) => {
      const entry = entries[entries.length - 1]
      if (!entry) return
      visible = entry.isIntersecting
      if (!visible && frame) {
        cancelAnimationFrame(frame)
        frame = 0
        lastTime = 0
      }
      if (visible) {
        if (!introDone) introStart = performance.now()
        requestRender()
      }
    })
    visibilityObserver.observe(container)
    window.addEventListener('scroll', onScroll, { passive: true })
    window.addEventListener('pointermove', onPointerMove, { passive: true })
    document.documentElement.addEventListener('pointerleave', onPointerLeave)
    reduceQuery.addEventListener('change', onReduceChange)
    renderer.domElement.addEventListener('webglcontextlost', onContextLost)
    resize()
    onScroll()

    return () => {
      if (frame) cancelAnimationFrame(frame)
      handleRef.current = null
      resizeObserver.disconnect()
      visibilityObserver.disconnect()
      window.removeEventListener('scroll', onScroll)
      window.removeEventListener('pointermove', onPointerMove)
      document.documentElement.removeEventListener('pointerleave', onPointerLeave)
      reduceQuery.removeEventListener('change', onReduceChange)
      renderer.domElement.removeEventListener('webglcontextlost', onContextLost)
      geometry.dispose()
      edges.dispose()
      Object.values(materials).forEach((material) => material.dispose())
      lineMaterial.dispose()
      renderer.forceContextLoss()
      renderer.dispose()
      renderer.domElement.remove()
    }
  }, [])

  return <div ref={containerRef} aria-hidden className="size-full" />
}
