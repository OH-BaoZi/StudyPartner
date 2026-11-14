import { describe, expect, it } from 'vitest'
import { personalAbilityKnowledge } from '../abilityKnowledge'
import {
  createAbilityGraph,
  fitGraphView,
  graphBounds,
  graphWorldPoint,
  zoomGraphView,
  MIN_GRAPH_SCALE,
  MAX_GRAPH_SCALE,
  stepAbilityGraph
} from '../abilityGraph'

const graph = () => createAbilityGraph(personalAbilityKnowledge({ studentId: 'a' }))

describe('personal ability graph geometry', () => {
  it('connects every small point to its own dimension and each dimension to the profile', () => {
    const { nodes, edges } = graph()
    expect(nodes).toHaveLength(33)
    expect(edges).toHaveLength(32)
    expect(new Set(nodes.map((node) => node.id)).size).toBe(nodes.length)
    for (const node of nodes.filter((item) => item.kind !== 'profile')) {
      const parents = edges.filter((edge) => edge.target === node.id)
      expect(parents).toHaveLength(1)
      expect(parents[0].source).toBe(node.kind === 'ability' ? 'profile' : node.dimensionKey)
      expect(parents[0].length).toBeGreaterThan(0)
    }
  })

  it('fits all nodes including their labels into the viewport', () => {
    const { nodes } = graph()
    const box = graphBounds(nodes)
    for (const size of [
      { width: 760, height: 620 },
      { width: 320, height: 500 }
    ]) {
      const view = fitGraphView(nodes, size)
      expect(box.left * view.scale + view.tx).toBeGreaterThanOrEqual(23)
      expect(box.right * view.scale + view.tx).toBeLessThanOrEqual(size.width - 23)
      expect(box.top * view.scale + view.ty).toBeGreaterThanOrEqual(23)
      expect(box.bottom * view.scale + view.ty).toBeLessThanOrEqual(size.height - 23)
    }
  })

  it('keeps the graph position under the mouse fixed while zooming, including at scale limits', () => {
    const view = { tx: 130, ty: -60, scale: 0.6 }
    const cursor = { x: 400, y: 250 }
    const before = graphWorldPoint(cursor, view)
    for (const factor of [1.25, 0.8, 1000, 0.0001]) {
      const next = zoomGraphView(view, cursor, factor)
      expect(next.scale).toBeGreaterThanOrEqual(MIN_GRAPH_SCALE)
      expect(next.scale).toBeLessThanOrEqual(MAX_GRAPH_SCALE)
      expect(graphWorldPoint(cursor, next).x).toBeCloseTo(before.x, 8)
      expect(graphWorldPoint(cursor, next).y).toBeCloseTo(before.y, 8)
    }
  })

  it('converts pointer movement consistently after panning and scaling', () => {
    const view = { tx: -200, ty: 150, scale: 1.5 }
    const start = graphWorldPoint({ x: 300, y: 400 }, view)
    const end = graphWorldPoint({ x: 360, y: 370 }, view)
    expect(end.x - start.x).toBeCloseTo(40)
    expect(end.y - start.y).toBeCloseTo(-20)
  })

  it('settles the animated layout without invalid positions and leaves a dragged node fixed', () => {
    const { nodes, edges } = graph()
    const fixed = nodes.find((node) => node.id === 'writingScore:sentence')
    fixed.x -= 30
    const before = { x: fixed.x, y: fixed.y }
    for (let i = 0; i < 180; i++) stepAbilityGraph(nodes, edges, fixed.id)
    expect({ x: fixed.x, y: fixed.y }).toEqual(before)
    expect(nodes.every((node) => Number.isFinite(node.x) && Number.isFinite(node.y))).toBe(true)
    expect(stepAbilityGraph(nodes, edges, fixed.id)).toBeLessThan(0.05)
    expect(nodes.find((node) => node.kind === 'profile').x).toBe(0)
  })
})
