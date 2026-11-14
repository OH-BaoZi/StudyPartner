// @vitest-environment jsdom
import { createApp, h, nextTick, ref } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import PersonalAbilityGraph from '../PersonalAbilityGraph.vue'
import { personalAbilityKnowledge } from '@/utils/abilityKnowledge'
import { graphWorldPoint } from '@/utils/abilityGraph'

let app, host, branches, select, selectPoint
const sceneView = () => {
  const values = host
    .querySelector('.graph-scene')
    .getAttribute('transform')
    .match(/-?\d+(?:\.\d+)?(?:e[+-]?\d+)?/gi)
    .map(Number)
  return { tx: values[0], ty: values[1], scale: values[2] }
}
const position = (selector) => {
  const values = host
    .querySelector(selector)
    .getAttribute('transform')
    .match(/-?\d+(?:\.\d+)?(?:e[+-]?\d+)?/gi)
    .map(Number)
  return { x: values[0], y: values[1] }
}
const pointer = async (target, type, x, y, id = 1, pointerType = 'mouse') => {
  const event = new MouseEvent(type, { bubbles: true, clientX: x, clientY: y, button: 0 })
  Object.defineProperties(event, { pointerId: { value: id }, pointerType: { value: pointerType } })
  target.dispatchEvent(event)
  await nextTick()
}
const click = (target) => target.dispatchEvent(new MouseEvent('click', { bubbles: true }))

beforeEach(async () => {
  vi.stubGlobal(
    'matchMedia',
    vi.fn(() => ({ matches: true }))
  )
  vi.spyOn(SVGElement.prototype, 'getBoundingClientRect').mockReturnValue({
    left: 100,
    top: 60,
    width: 760,
    height: 620,
    right: 860,
    bottom: 680,
    x: 100,
    y: 60,
    toJSON() {}
  })
  branches = ref(personalAbilityKnowledge({ studentId: 'synthetic', writingScore: 60 }))
  select = vi.fn()
  selectPoint = vi.fn()
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp({
    render: () =>
      h(PersonalAbilityGraph, {
        branches: branches.value,
        selectedKey: 'vocabularyScore',
        onSelect: select,
        onSelectPoint: selectPoint
      })
  })
  app.mount(host)
  await nextTick()
})
afterEach(() => {
  app.unmount()
  host.remove()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('interactive personal graph', () => {
  it('places all subpoints inside the SVG with their actual parent links and allows keyboard selection', () => {
    expect(host.querySelectorAll('svg [data-knowledge-point]')).toHaveLength(26)
    const target = host.querySelector('[data-knowledge-point="readingScore:sentence"]')
    const edge = host.querySelector('[data-edge-target="readingScore:sentence"]')
    expect(edge.getAttribute('data-edge-source')).toBe('readingScore')
    target.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }))
    expect(selectPoint).toHaveBeenCalledWith({
      dimensionKey: 'readingScore',
      pointId: 'readingScore:sentence'
    })
  })

  it('pans the canvas in viewport coordinates and stops moving after release or cancellation', async () => {
    const svg = host.querySelector('svg')
    const before = sceneView()
    await pointer(svg, 'pointerdown', 180, 150)
    await pointer(svg, 'pointermove', 260, 190)
    await pointer(svg, 'pointerup', 260, 190)
    const after = sceneView()
    expect(after.tx - before.tx).toBeCloseTo(80)
    expect(after.ty - before.ty).toBeCloseTo(40)
    await pointer(svg, 'pointermove', 400, 300)
    expect(sceneView()).toEqual(after)
    await pointer(svg, 'pointerdown', 260, 190)
    await pointer(svg, 'pointercancel', 260, 190)
    await pointer(svg, 'pointermove', 500, 300)
    expect(sceneView()).toEqual(after)
    expect(host.querySelector('.graph-viewport.interacting')).toBeNull()
  })

  it('moves a dimension together with its children and does not open details after a drag', async () => {
    const parent = host.querySelector('[data-ability="writingScore"]')
    const svg = host.querySelector('svg')
    const beforeParent = position('[data-ability="writingScore"]')
    const beforeChild = position('[data-knowledge-point="writingScore:sentence"]')
    await pointer(parent, 'pointerdown', 200, 300)
    await pointer(svg, 'pointermove', 250, 340)
    await pointer(svg, 'pointerup', 250, 340)
    const afterParent = position('[data-ability="writingScore"]')
    const afterChild = position('[data-knowledge-point="writingScore:sentence"]')
    expect(afterParent.x - beforeParent.x).toBeCloseTo(afterChild.x - beforeChild.x)
    expect(afterParent.y - beforeParent.y).toBeCloseTo(afterChild.y - beforeChild.y)
    expect(afterParent.x).not.toBe(beforeParent.x)
    click(parent)
    expect(select).not.toHaveBeenCalled()
    await pointer(parent, 'pointerdown', 250, 340)
    await pointer(svg, 'pointerup', 250, 340)
    click(parent)
    expect(select).toHaveBeenCalledTimes(1)
  })

  it('drags a small point independently and keeps its edge attached', async () => {
    const selector = '[data-knowledge-point="readingScore:sentence"]'
    const point = host.querySelector(selector)
    const parent = position('[data-ability="readingScore"]')
    const before = position(selector)
    const svg = host.querySelector('svg')
    await pointer(point, 'pointerdown', 400, 250)
    await pointer(svg, 'pointermove', 440, 280)
    await pointer(svg, 'pointerup', 440, 280)
    expect(position(selector).x).not.toBe(before.x)
    expect(position('[data-ability="readingScore"]')).toEqual(parent)
    expect(
      Number(host.querySelector('[data-edge-target="readingScore:sentence"]').getAttribute('x2'))
    ).toBeCloseTo(position(selector).x)
    click(point)
    expect(selectPoint).not.toHaveBeenCalled()
  })

  it('zooms at the wheel cursor instead of moving the point under it', async () => {
    const svg = host.querySelector('svg')
    const before = sceneView()
    const world = graphWorldPoint({ x: 300, y: 200 }, before)
    svg.dispatchEvent(
      new WheelEvent('wheel', {
        bubbles: true,
        cancelable: true,
        clientX: 400,
        clientY: 260,
        deltaY: -100
      })
    )
    await nextTick()
    const after = sceneView()
    expect(after.scale).toBeGreaterThan(before.scale)
    expect(graphWorldPoint({ x: 300, y: 200 }, after).x).toBeCloseTo(world.x, 8)
    expect(graphWorldPoint({ x: 300, y: 200 }, after).y).toBeCloseTo(world.y, 8)
  })

  it('supports two-finger zoom and ends the gesture cleanly', async () => {
    const svg = host.querySelector('svg')
    const before = sceneView()
    const world = graphWorldPoint({ x: 300, y: 190 }, before)
    await pointer(svg, 'pointerdown', 300, 250, 1, 'touch')
    await pointer(svg, 'pointerdown', 500, 250, 2, 'touch')
    await pointer(svg, 'pointermove', 250, 250, 1, 'touch')
    await pointer(svg, 'pointermove', 550, 250, 2, 'touch')
    const after = sceneView()
    expect(after.scale).toBeCloseTo(before.scale * 1.5)
    expect(graphWorldPoint({ x: 300, y: 190 }, after).x).toBeCloseTo(world.x, 8)
    await pointer(svg, 'pointerup', 250, 250, 1, 'touch')
    await pointer(svg, 'pointercancel', 550, 250, 2, 'touch')
    expect(host.querySelector('.graph-viewport.interacting')).toBeNull()
  })

  it('keeps manual positions and view across data updates, and can reset the layout', async () => {
    const svg = host.querySelector('svg')
    const point = host.querySelector('[data-knowledge-point="readingScore:sentence"]')
    await pointer(point, 'pointerdown', 350, 250)
    await pointer(svg, 'pointermove', 400, 300)
    await pointer(svg, 'pointerup', 400, 300)
    const manual = position('[data-knowledge-point="readingScore:sentence"]')
    const view = sceneView()
    branches.value = personalAbilityKnowledge({ studentId: 'synthetic', writingScore: 90 })
    await nextTick()
    expect(position('[data-knowledge-point="readingScore:sentence"]')).toEqual(manual)
    expect(sceneView()).toEqual(view)
    host.querySelector('[aria-label="重置图谱布局"]').click()
    await nextTick()
    expect(position('[data-knowledge-point="readingScore:sentence"]')).not.toEqual(manual)
  })
})
