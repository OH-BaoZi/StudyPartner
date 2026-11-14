import type { KnowledgeMastery, WeakPoint } from '@/types/learning'

interface KnowledgeName {
  knowledgeId: string
  knowledgeName?: string | null
}

export function summarizeKnowledgeMastery(records: KnowledgeMastery[], nodes: KnowledgeName[]) {
  const names = new Map(
    nodes.flatMap((node) =>
      typeof node?.knowledgeName === 'string'
        ? [[node.knowledgeId, node.knowledgeName.trim()] as const]
        : []
    )
  )
  const assessed: WeakPoint[] = records.flatMap((record) => {
    if (
      typeof record?.knowledgeId !== 'string' ||
      !record.knowledgeId.trim() ||
      typeof record.masteryLevel !== 'number' ||
      !Number.isFinite(record.masteryLevel) ||
      record.masteryLevel < 0 ||
      record.masteryLevel > 100 ||
      typeof record.attemptCount !== 'number' ||
      !Number.isInteger(record.attemptCount) ||
      record.attemptCount <= 0
    ) return []

    const correctCount =
      typeof record.correctCount === 'number' &&
      Number.isInteger(record.correctCount) &&
      record.correctCount >= 0 &&
      record.correctCount <= record.attemptCount
        ? record.correctCount
        : null
    return [{
      knowledgeId: record.knowledgeId,
      name: names.get(record.knowledgeId) || '知识点名称待补充',
      masteryLevel: record.masteryLevel,
      attemptCount: record.attemptCount,
      correctCount,
      // 仅用于提示练习量较少，不改变服务端掌握度或薄弱项阈值。
      isPreliminary: record.attemptCount < 5
    }]
  })

  return {
    assessedCount: assessed.length,
    averageMastery: assessed.length
      ? Math.round(assessed.reduce((sum, point) => sum + point.masteryLevel, 0) / assessed.length)
      : null,
    weakPoints: assessed
      .filter((point) => point.masteryLevel < 60)
      .sort((a, b) => a.masteryLevel - b.masteryLevel)
      .slice(0, 3)
  }
}
