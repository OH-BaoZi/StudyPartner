/**
 * 「能力成长对比」SVG 折线图的几何计算（纯函数，可单测）。
 * 与 Report.vue 配合：所有坐标都以 viewBox 像素为单位。
 */

/** 图表内边距（左留 y 轴刻度，下留 x 轴标签） */
export interface ChartPad {
  l: number
  r: number
  t: number
  b: number
}
export const CHART_PAD = { l: 34, r: 16, t: 14, b: 30 }

/** 限幅到 [0,100] 并取整（脏数据兜底） */
export function clampScore(value: unknown): number {
  const n = Number(value)
  const safe = Number.isFinite(n) ? n : 0
  return Math.max(0, Math.min(100, Math.round(safe)))
}

/**
 * 第 index 个快照的 x 坐标（n 个点均匀分布；单点居中）。
 */
export function lineX(index: number, count: number, width: number, pad: ChartPad = CHART_PAD): number {
  const inner = width - pad.l - pad.r
  if (count <= 1) {
    return pad.l + inner / 2
  }
  return pad.l + (index * inner) / (count - 1)
}

/** 分数 → y 坐标（0 分贴底轴，100 分贴顶） */
export function scaleY(score: unknown, height: number, pad: ChartPad = CHART_PAD): number {
  return pad.t + ((100 - clampScore(score)) / 100) * (height - pad.t - pad.b)
}

/**
 * x 轴标签抽稀：点多时隔点显示，首末必显示。
 * @returns {number[]} 需要显示标签的下标集合
 */
export function pickLabelIndexes(count: number, maxTicks = 6): number[] {
  if (count <= 0) return []
  if (count <= maxTicks) {
    return Array.from({ length: count }, (_, i) => i)
  }
  const step = Math.max(1, Math.ceil(count / maxTicks))
  const indexes: number[] = []
  for (let i = 0; i < count; i += step) {
    indexes.push(i)
  }
  const last = count - 1
  if (!indexes.includes(last)) {
    indexes.push(last)
  }
  return indexes
}
