import { describe, it, expect } from 'vitest'
import { CHART_PAD, lineX, scaleY, pickLabelIndexes, clampScore } from '../chartGeometry'

const W = 640
const H = 240

describe('lineX', () => {
  it('多点均匀分布：首点贴左内边距，末点贴右内边距', () => {
    expect(lineX(0, 5, W)).toBe(CHART_PAD.l)
    expect(lineX(4, 5, W)).toBe(W - CHART_PAD.r)
  })

  it('中间点等距', () => {
    const inner = W - CHART_PAD.l - CHART_PAD.r
    expect(lineX(2, 4, W)).toBeCloseTo(CHART_PAD.l + (inner * 2) / 3, 6)
  })

  it('单点居中', () => {
    const center = CHART_PAD.l + (W - CHART_PAD.l - CHART_PAD.r) / 2
    expect(lineX(0, 1, W)).toBe(center)
  })
})

describe('scaleY', () => {
  it('100 分贴顶部内边距，0 分贴底部', () => {
    expect(scaleY(100, H)).toBe(CHART_PAD.t)
    expect(scaleY(0, H)).toBe(H - CHART_PAD.b)
  })

  it('50 分位于垂直中点', () => {
    const mid = CHART_PAD.t + (H - CHART_PAD.t - CHART_PAD.b) / 2
    expect(scaleY(50, H)).toBeCloseTo(mid, 6)
  })

  it('脏数据限幅：负分与超 100 分都夹回 [0,100]', () => {
    expect(scaleY(-30, H)).toBe(H - CHART_PAD.b)
    expect(scaleY(160, H)).toBe(CHART_PAD.t)
    expect(scaleY('abc', H)).toBe(H - CHART_PAD.b)
  })
})

describe('pickLabelIndexes', () => {
  it('点数不超上限时全部显示', () => {
    expect(pickLabelIndexes(4, 6)).toEqual([0, 1, 2, 3])
    expect(pickLabelIndexes(6, 6)).toEqual([0, 1, 2, 3, 4, 5])
  })

  it('点多时隔点显示且末点必显示', () => {
    const idx = pickLabelIndexes(12, 6)
    expect(idx).toContain(0)
    expect(idx).toContain(11)
    expect(idx.length).toBeLessThanOrEqual(7)
    // 主体间隔 ≥2；末点补插允许与前一标签间隔 1
    for (let i = 1; i < idx.length - 1; i++) {
      expect(idx[i] - idx[i - 1]).toBeGreaterThanOrEqual(2)
    }
  })

  it('空数据返回空数组', () => {
    expect(pickLabelIndexes(0, 6)).toEqual([])
  })
})

describe('clampScore', () => {
  it('取整并限幅', () => {
    expect(clampScore('42.6')).toBe(43)
    expect(clampScore(-5)).toBe(0)
    expect(clampScore(101)).toBe(100)
    expect(clampScore(null)).toBe(0)
  })
})
