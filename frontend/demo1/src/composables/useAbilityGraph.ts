import { onMounted, onUnmounted, ref, toValue, watch } from 'vue'
import type { MaybeRefOrGetter, Ref } from 'vue'
import type { AbilityKnowledgeBranch } from '@/types/ability'
import {
  createAbilityGraph,
  fitGraphView,
  graphWorldPoint,
  stepAbilityGraph,
  zoomGraphView
} from '@/utils/abilityGraph'
import type { GraphPosition, GraphView, PersonalGraphNode } from '@/utils/abilityGraph'

/** 图谱手势和短时力布局；屏幕坐标始终先转换为 SVG 视口坐标。 */
export function useAbilityGraph(
  svg: Ref<SVGSVGElement | null>,
  branches: MaybeRefOrGetter<AbilityKnowledgeBranch[]>,
  selectedKey: MaybeRefOrGetter<string>
) {
  const nodes = ref<PersonalGraphNode[]>([])
  const edges = ref<ReturnType<typeof createAbilityGraph>['edges']>([])
  const size = ref({ width: 760, height: 620 })
  const view = ref<GraphView>({ tx: 380, ty: 310, scale: 0.5 })
  const interacting = ref(false)
  const draggingNodeId = ref('')
  const pointers = new Map<number, GraphPosition>()
  const captures = new Map<number, Element>()
  let observer: ResizeObserver | undefined
  let animation: number | undefined
  let frameCount = 0
  let quietFrames = 0
  let mounted = false
  let reducedMotion = false
  let suppressClick = false
  let gesture: {
    id: number
    nodeId?: string
    start: GraphPosition
    last: GraphPosition
    moved: boolean
  } | null = null
  let pinch: { midpoint: GraphPosition; distance: number; view: GraphView } | null = null

  function stopAnimation() {
    if (animation != null) cancelAnimationFrame(animation)
    animation = undefined
  }
  function animate() {
    animation = undefined
    const movement = stepAbilityGraph(nodes.value, edges.value, draggingNodeId.value)
    quietFrames = movement < 0.025 ? quietFrames + 1 : 0
    frameCount++
    if (quietFrames < 10 && frameCount < 180) animation = requestAnimationFrame(animate)
  }
  function wake() {
    if (!mounted || reducedMotion || typeof requestAnimationFrame !== 'function') return
    frameCount = 0
    quietFrames = 0
    if (animation == null) animation = requestAnimationFrame(animate)
  }
  function rebuild(preserve = true) {
    const old = new Map(nodes.value.map((node) => [node.id, node]))
    const graph = createAbilityGraph(toValue(branches))
    nodes.value = graph.nodes.map((node) => {
      const previous = preserve ? old.get(node.id) : null
      return previous
        ? {
            ...node,
            x: previous.x,
            y: previous.y,
            anchorX: previous.anchorX,
            anchorY: previous.anchorY,
            vx: 0,
            vy: 0
          }
        : node
    })
    edges.value = graph.edges
    if (!old.size || !preserve) initialView()
    wake()
  }
  function fitAll() {
    view.value = fitGraphView(nodes.value, size.value, 1)
  }
  function focusBranch(key = toValue(selectedKey)) {
    const branch = nodes.value.filter((node) => node.dimensionKey === key)
    if (!branch.length) return
    const next = fitGraphView(branch, size.value, 1)
    if (size.value.width < 560 && next.scale < 0.65) {
      const center = graphWorldPoint({ x: size.value.width / 2, y: size.value.height / 2 }, next)
      next.scale = 0.65
      next.tx = size.value.width / 2 - center.x * next.scale
      next.ty = size.value.height / 2 - center.y * next.scale
    }
    view.value = next
  }
  function initialView() {
    if (size.value.width < 560) focusBranch()
    else fitAll()
  }
  function resetLayout() {
    stopAnimation()
    clearGestures()
    rebuild(false)
  }
  function resize() {
    const rect = svg.value?.getBoundingClientRect()
    if (!rect?.width || !rect.height) return
    const previous = size.value
    const center = graphWorldPoint({ x: previous.width / 2, y: previous.height / 2 }, view.value)
    size.value = { width: rect.width, height: rect.height }
    if (previous.width < 560 !== rect.width < 560) initialView()
    else
      view.value = {
        ...view.value,
        tx: rect.width / 2 - center.x * view.value.scale,
        ty: rect.height / 2 - center.y * view.value.scale
      }
  }
  function localPoint(event: Pick<PointerEvent, 'clientX' | 'clientY'>): GraphPosition {
    const rect = svg.value?.getBoundingClientRect()
    return rect?.width && rect.height
      ? {
          x: ((event.clientX - rect.left) * size.value.width) / rect.width,
          y: ((event.clientY - rect.top) * size.value.height) / rect.height
        }
      : { x: event.clientX, y: event.clientY }
  }
  function midpointAndDistance() {
    const [a, b] = [...pointers.values()]
    return {
      midpoint: { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 },
      distance: Math.max(1, Math.hypot(b.x - a.x, b.y - a.y))
    }
  }
  function onPointerDown(event: PointerEvent, nodeId?: string) {
    if (event.button !== 0 && event.pointerType !== 'touch') return
    const point = localPoint(event)
    if (!pointers.size) suppressClick = false
    pointers.set(event.pointerId, point)
    interacting.value = true
    const target = event.currentTarget as Element | null
    try {
      target?.setPointerCapture?.(event.pointerId)
      if (target) captures.set(event.pointerId, target)
    } catch {
      /* 合成事件无原生捕获句柄。 */
    }
    if (pointers.size > 1) {
      pinch = { ...midpointAndDistance(), view: { ...view.value } }
      gesture = null
      draggingNodeId.value = ''
      suppressClick = true
    } else {
      gesture = { id: event.pointerId, nodeId, start: point, last: point, moved: false }
      draggingNodeId.value = nodeId || ''
    }
  }
  function onPointerMove(event: PointerEvent) {
    if (!pointers.has(event.pointerId)) return
    const point = localPoint(event)
    pointers.set(event.pointerId, point)
    if (pinch && pointers.size > 1) {
      const current = midpointAndDistance()
      const next = zoomGraphView(pinch.view, pinch.midpoint, current.distance / pinch.distance)
      view.value = {
        ...next,
        tx: next.tx + current.midpoint.x - pinch.midpoint.x,
        ty: next.ty + current.midpoint.y - pinch.midpoint.y
      }
      return
    }
    if (!gesture || gesture.id !== event.pointerId) return
    if (!gesture.moved && Math.hypot(point.x - gesture.start.x, point.y - gesture.start.y) < 5)
      return
    gesture.moved = true
    const dx = point.x - gesture.last.x,
      dy = point.y - gesture.last.y
    gesture.last = point
    const node = nodes.value.find((item) => item.id === gesture?.nodeId)
    if (node) {
      const moving =
        node.kind === 'ability'
          ? nodes.value.filter((item) => item.dimensionKey === node.dimensionKey)
          : [node]
      for (const item of moving) {
        item.x += dx / view.value.scale
        item.y += dy / view.value.scale
        item.anchorX = item.x
        item.anchorY = item.y
        item.vx = 0
        item.vy = 0
      }
      wake()
    } else {
      view.value = { ...view.value, tx: view.value.tx + dx, ty: view.value.ty + dy }
    }
  }
  function onPointerUp(event: PointerEvent) {
    if (!pointers.has(event.pointerId)) return
    suppressClick ||= !!pinch || !!gesture?.moved || event.type === 'pointercancel'
    pointers.delete(event.pointerId)
    try {
      const target = captures.get(event.pointerId)
      if (target?.hasPointerCapture?.(event.pointerId))
        target.releasePointerCapture(event.pointerId)
    } catch {
      /* 浏览器可能已在取消时释放捕获。 */
    }
    captures.delete(event.pointerId)
    pinch = null
    draggingNodeId.value = ''
    gesture = null
    if (pointers.size) {
      const [id, point] = [...pointers.entries()][0]
      gesture = { id, start: point, last: point, moved: true }
    } else interacting.value = false
    wake()
  }
  function allowClick() {
    if (!suppressClick) return true
    suppressClick = false
    return false
  }
  function zoom(factor: number, point = { x: size.value.width / 2, y: size.value.height / 2 }) {
    view.value = zoomGraphView(view.value, point, factor)
  }
  function onWheel(event: WheelEvent) {
    const delta =
      event.deltaY * (event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? size.value.height : 1)
    zoom(Math.exp(-Math.max(-160, Math.min(160, delta)) * 0.003), localPoint(event))
  }
  function onKeydown(event: KeyboardEvent) {
    if (event.target !== svg.value) return
    const directions: Record<string, [number, number]> = {
      ArrowLeft: [40, 0],
      ArrowRight: [-40, 0],
      ArrowUp: [0, 40],
      ArrowDown: [0, -40]
    }
    if (directions[event.key]) {
      event.preventDefault()
      const [dx, dy] = directions[event.key]
      view.value = { ...view.value, tx: view.value.tx + dx, ty: view.value.ty + dy }
    } else if (['+', '=', '-', 'Home', '0'].includes(event.key)) {
      event.preventDefault()
      if (event.key === 'Home' || event.key === '0') fitAll()
      else zoom(event.key === '-' ? 1 / 1.2 : 1.2)
    }
  }
  function clearGestures() {
    for (const id of pointers.keys()) {
      const target = captures.get(id)
      try {
        if (target?.hasPointerCapture?.(id)) target.releasePointerCapture(id)
      } catch {
        /* 已释放。 */
      }
    }
    captures.clear()
    pointers.clear()
    gesture = null
    pinch = null
    interacting.value = false
    draggingNodeId.value = ''
  }

  watch(
    () => toValue(branches),
    () => rebuild(),
    { immediate: true }
  )
  onMounted(() => {
    mounted = true
    reducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches || false
    resize()
    initialView()
    if (typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver(resize)
      if (svg.value) observer.observe(svg.value)
    } else window.addEventListener('resize', resize)
    window.addEventListener('blur', clearGestures)
    wake()
  })
  onUnmounted(() => {
    mounted = false
    stopAnimation()
    clearGestures()
    observer?.disconnect()
    window.removeEventListener('resize', resize)
    window.removeEventListener('blur', clearGestures)
  })

  return {
    nodes,
    edges,
    size,
    view,
    interacting,
    draggingNodeId,
    fitAll,
    focusBranch,
    resetLayout,
    onPointerDown,
    onPointerMove,
    onPointerUp,
    onWheel,
    onKeydown,
    allowClick,
    zoom
  }
}
