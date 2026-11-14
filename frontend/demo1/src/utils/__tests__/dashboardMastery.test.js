import { describe, expect, it } from 'vitest'
import { summarizeKnowledgeMastery } from '../dashboardMastery'

const record = (overrides = {}) => ({
  knowledgeId: 'KG_VOCAB_PLURAL',
  masteryLevel: 0,
  attemptCount: 1,
  correctCount: 0,
  ...overrides
})
const nodes = [{ knowledgeId: 'KG_VOCAB_PLURAL', knowledgeName: '名词复数' }]

describe('首页知识点掌握度', () => {
  it('使用实际接口的名称字段，保留一次答错的真实记录并标记样本较少', () => {
    const summary = summarizeKnowledgeMastery([record()], nodes)
    expect(summary.weakPoints).toEqual([{
      knowledgeId: 'KG_VOCAB_PLURAL', name: '名词复数', masteryLevel: 0,
      attemptCount: 1, correctCount: 0, isPreliminary: true
    }])
    expect(summary.averageMastery).toBe(0)
    expect(summarizeKnowledgeMastery([record({ attemptCount: 5 })], nodes)
      .weakPoints[0].isPreliminary).toBe(false)
  })

  it('不把缺失、无效或没有答题依据的数据当成 0% 或参与平均值', () => {
    const invalid = [
      null, record({ knowledgeId: '' }), record({ masteryLevel: null }),
      record({ masteryLevel: NaN }), record({ masteryLevel: Infinity }),
      record({ masteryLevel: -1 }), record({ masteryLevel: 101 }),
      record({ masteryLevel: '0' }), record({ attemptCount: 0 }),
      record({ attemptCount: null }), record({ attemptCount: 1.5 })
    ]
    expect(summarizeKnowledgeMastery(invalid, nodes)).toEqual({
      assessedCount: 0, averageMastery: null, weakPoints: []
    })
    expect(summarizeKnowledgeMastery([...invalid, record({ masteryLevel: 80 })], nodes))
      .toEqual({ assessedCount: 1, averageMastery: 80, weakPoints: [] })
  })

  it('只取低于 60% 的最低三项，不将其他项目强行列为薄弱项或改动原始顺序', () => {
    const records = [60, 59, 80, 10, 40, 0].map((masteryLevel, index) =>
      record({ knowledgeId: `KG_${index}`, masteryLevel })
    )
    const original = structuredClone(records)
    const summary = summarizeKnowledgeMastery(records, [])
    expect(summary.weakPoints.map((point) => point.masteryLevel)).toEqual([0, 10, 40])
    expect(summary.assessedCount).toBe(6)
    expect(summary.averageMastery).toBe(42)
    expect(records).toEqual(original)
    expect(summarizeKnowledgeMastery([record({ masteryLevel: 60 })], nodes).weakPoints)
      .toEqual([])
  })

  it('名称和答对数缺失时如实提示，不暴露编号或编造答对数', () => {
    for (const correctCount of [null, undefined, -1, 2, 0.5]) {
      const point = summarizeKnowledgeMastery([record({ correctCount })], []).weakPoints[0]
      expect(point.name).toBe('知识点名称待补充')
      expect(point.correctCount).toBeNull()
    }
  })
})
