import type { AbilityKnowledgeBranch, AbilityScoreKey, KnowledgeState } from '@/types/ability'

export interface GraphPosition {
  x: number
  y: number
}

export interface GraphView {
  tx: number
  ty: number
  scale: number
}

export interface GraphSize {
  width: number
  height: number
}

export interface PersonalGraphNode extends GraphPosition {
  id: string
  kind: 'profile' | 'ability' | 'knowledge'
  dimensionKey?: AbilityScoreKey
  label: string
  color: string
  softColor: string
  score: number | null
  state: KnowledgeState
  description: string
  radius: number
  labelX: number
  labelY: number
  textAnchor: 'start' | 'middle' | 'end'
  anchorX: number
  anchorY: number
  vx: number
  vy: number
}

export interface PersonalGraphEdge {
  id: string
  source: string
  target: string
  dimensionKey: AbilityScoreKey
  length: number
}

export const MIN_GRAPH_SCALE = 0.15
export const MAX_GRAPH_SCALE = 2.5

/** 稳定的扇形初始布局；连线只表达画像、能力与知识点的真实层级。 */
export function createAbilityGraph(branches: AbilityKnowledgeBranch[]) {
  const node = (
    values: Partial<PersonalGraphNode> & Pick<PersonalGraphNode, 'id' | 'kind' | 'label'>
  ): PersonalGraphNode => ({
    x: 0,
    y: 0,
    anchorX: 0,
    anchorY: 0,
    vx: 0,
    vy: 0,
    color: '#64748b',
    softColor: '#f8fafc',
    score: null,
    state: 'unknown',
    description: '',
    radius: 54,
    labelX: 0,
    labelY: 0,
    textAnchor: 'middle',
    ...values
  })
  const nodes: PersonalGraphNode[] = [
    node({ id: 'profile', kind: 'profile', label: '个人画像', radius: 66 })
  ]
  const edges: PersonalGraphEdge[] = []
  branches.forEach((branch, index) => {
    const angle = -Math.PI / 2 + (index * Math.PI) / 3
    const parent = node({
      ...branch,
      id: branch.key,
      kind: 'ability',
      dimensionKey: branch.key,
      x: Math.cos(angle) * 235,
      y: Math.sin(angle) * 235
    })
    nodes.push(parent)
    edges.push({
      id: `profile:${branch.key}`,
      source: 'profile',
      target: branch.key,
      dimensionKey: branch.key,
      length: 235
    })
    branch.points.forEach((point, pointIndex) => {
      const offset =
        branch.points.length === 1 ? 0 : (pointIndex / (branch.points.length - 1) - 0.5) * 0.78
      const pointAngle = angle + offset
      const distance = pointIndex % 2 ? 510 : 415
      const horizontal = Math.cos(pointAngle)
      const vertical = Math.sin(pointAngle)
      const textAnchor = Math.abs(horizontal) < 0.4 ? 'middle' : horizontal > 0 ? 'start' : 'end'
      const child = node({
        id: point.id,
        kind: 'knowledge',
        dimensionKey: branch.key,
        label: point.label,
        description: point.description,
        state: point.state,
        color: branch.color,
        softColor: branch.softColor,
        radius: 13,
        x: horizontal * distance,
        y: vertical * distance,
        labelX: textAnchor === 'middle' ? 0 : horizontal > 0 ? 25 : -25,
        labelY: textAnchor === 'middle' ? (vertical > 0 ? 36 : -38) : -4,
        textAnchor
      })
      nodes.push(child)
      edges.push({
        id: `${branch.key}:${point.id}`,
        source: branch.key,
        target: point.id,
        dimensionKey: branch.key,
        length: Math.hypot(child.x - parent.x, child.y - parent.y)
      })
    })
  })
  for (const item of nodes) {
    item.anchorX = item.x
    item.anchorY = item.y
  }
  return { nodes, edges }
}

/** 包含标签和状态文字的边界，避免“全图”裁切外层知识点。 */
export function graphBounds(nodes: PersonalGraphNode[]) {
  if (!nodes.length) return { left: -1, top: -1, right: 1, bottom: 1 }
  const boxes = nodes.map((node) => {
    const width = node.label.length * 22 + 10
    const labelLeft =
      node.x +
      node.labelX -
      (node.textAnchor === 'middle' ? width / 2 : node.textAnchor === 'end' ? width : 0)
    return {
      left: Math.min(
        node.x - node.radius - 12,
        node.kind === 'knowledge' ? labelLeft : node.x - node.radius - 12
      ),
      right: Math.max(
        node.x + node.radius + 12,
        node.kind === 'knowledge' ? labelLeft + width : node.x + node.radius + 12
      ),
      top: Math.min(node.y - node.radius - 12, node.y + node.labelY - 26),
      bottom: Math.max(node.y + node.radius + 12, node.y + node.labelY + 26)
    }
  })
  return {
    left: Math.min(...boxes.map((box) => box.left)),
    top: Math.min(...boxes.map((box) => box.top)),
    right: Math.max(...boxes.map((box) => box.right)),
    bottom: Math.max(...boxes.map((box) => box.bottom))
  }
}

export function fitGraphView(
  nodes: PersonalGraphNode[],
  size: GraphSize,
  maxScale = MAX_GRAPH_SCALE
): GraphView {
  const box = graphBounds(nodes)
  const scale = Math.max(
    MIN_GRAPH_SCALE,
    Math.min(
      maxScale,
      (size.width - 48) / (box.right - box.left),
      (size.height - 48) / (box.bottom - box.top)
    )
  )
  return {
    scale,
    tx: size.width / 2 - ((box.left + box.right) / 2) * scale,
    ty: size.height / 2 - ((box.top + box.bottom) / 2) * scale
  }
}

export function graphWorldPoint(point: GraphPosition, view: GraphView): GraphPosition {
  return { x: (point.x - view.tx) / view.scale, y: (point.y - view.ty) / view.scale }
}

/** 缩放以光标或双指中点为中心，该位置对应的图中坐标保持不动。 */
export function zoomGraphView(view: GraphView, point: GraphPosition, factor: number): GraphView {
  const world = graphWorldPoint(point, view)
  const scale = Math.max(MIN_GRAPH_SCALE, Math.min(MAX_GRAPH_SCALE, view.scale * factor))
  return { scale, tx: point.x - world.x * scale, ty: point.y - world.y * scale }
}

/** 有锚点的短时力布局；拖拽后逐渐稳定，不持续消耗动画帧。 */
export function stepAbilityGraph(
  nodes: PersonalGraphNode[],
  edges: PersonalGraphEdge[],
  fixedId?: string
): number {
  const byId = new Map(nodes.map((node) => [node.id, node]))
  for (let i = 0; i < nodes.length; i++) {
    for (let j = i + 1; j < nodes.length; j++) {
      const a = nodes[i],
        b = nodes[j]
      const dx = a.x - b.x || (i % 2 ? 0.1 : -0.1)
      const dy = a.y - b.y || 0.1
      const distance = Math.max(1, Math.hypot(dx, dy))
      const separation = a.radius + b.radius + 40
      const force = Math.min(
        3,
        320 / (distance * distance) + Math.max(0, separation - distance) * 0.025
      )
      a.vx += (dx / distance) * force
      a.vy += (dy / distance) * force
      b.vx -= (dx / distance) * force
      b.vy -= (dy / distance) * force
    }
  }
  for (const edge of edges) {
    const a = byId.get(edge.source),
      b = byId.get(edge.target)
    if (!a || !b) continue
    const dx = b.x - a.x,
      dy = b.y - a.y
    const distance = Math.max(1, Math.hypot(dx, dy))
    const force = (distance - edge.length) * 0.002
    a.vx += (dx / distance) * force
    a.vy += (dy / distance) * force
    b.vx -= (dx / distance) * force
    b.vy -= (dy / distance) * force
  }
  let movement = 0
  for (const node of nodes) {
    if (node.id === fixedId || node.kind === 'profile') {
      node.vx = 0
      node.vy = 0
      continue
    }
    node.vx = (node.vx + (node.anchorX - node.x) * 0.025) * 0.76
    node.vy = (node.vy + (node.anchorY - node.y) * 0.025) * 0.76
    const dx = Math.max(-8, Math.min(8, node.vx)),
      dy = Math.max(-8, Math.min(8, node.vy))
    node.x += dx
    node.y += dy
    movement = Math.max(movement, Math.abs(dx) + Math.abs(dy))
  }
  return movement
}
