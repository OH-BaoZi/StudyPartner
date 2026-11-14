import type { AbilityDimension, AbilityNode } from '@/types/ability'
import type { StudentProfile } from '@/types/learning'

export const ABILITY_DIMENSIONS: readonly AbilityDimension[] = [
  {
    key: 'vocabularyScore',
    label: '词汇',
    color: '#15803d',
    softColor: '#f0fdf4',
    route: '/learning/vocabulary',
    taskTypes: ['VOCABULARY'],
    description: '词义理解、词汇积累与运用'
  },
  {
    key: 'grammarScore',
    label: '语法',
    color: '#b91c1c',
    softColor: '#fef2f2',
    route: '/learning/grammar',
    taskTypes: ['GRAMMAR'],
    description: '语法规则理解与句式运用'
  },
  {
    key: 'readingScore',
    label: '阅读',
    color: '#1d4ed8',
    softColor: '#eff6ff',
    route: '/learning/reading',
    taskTypes: ['READING'],
    description: '篇章理解、信息提取与推断'
  },
  {
    key: 'listeningScore',
    label: '听力',
    color: '#c2410c',
    softColor: '#fff7ed',
    route: '/learning/listening',
    taskTypes: ['LISTENING'],
    description: '听力信息理解与关键信息捕捉'
  },
  {
    key: 'writingScore',
    label: '写作',
    color: '#7e22ce',
    softColor: '#faf5ff',
    route: '/learning/writing',
    taskTypes: ['WRITING', 'TRANSLATION'],
    description: '书面表达、篇章组织与语言运用'
  },
  {
    key: 'speakingScore',
    label: '口语',
    color: '#be185d',
    softColor: '#fdf2f8',
    route: '/learning/speaking',
    taskTypes: ['SPEAKING'],
    description: '基于转写文本的表达与语言组织'
  }
]

/** 画像本身为百分制；空值保持未知，0 分也是一次有效评估。 */
export function abilityPercent(value: unknown): number | null {
  if (typeof value !== 'number' && (typeof value !== 'string' || !value.trim())) return null
  const score = Number(value)
  return Number.isFinite(score) ? Math.round(Math.max(0, Math.min(100, score))) : null
}

export function profileAbilities(profile: Partial<StudentProfile> | null): AbilityNode[] {
  return ABILITY_DIMENSIONS.map((dimension) => ({
    ...dimension,
    score: abilityPercent(profile?.[dimension.key])
  }))
}

/** 各维度沿用学习计划的分类色，在自己的色阶内按分数加深。 */
export function abilityNodeColor(
  value: unknown,
  dimension: Pick<AbilityDimension, 'color' | 'softColor'>
): string {
  const score = abilityPercent(value)
  if (score == null) return '#eef0f3'
  const channels = (hex: string) =>
    [1, 3, 5].map((offset) => parseInt(hex.slice(offset, offset + 2), 16))
  const light = channels(dimension.softColor)
  const dark = channels(dimension.color)
  return `rgb(${light.map((channel, i) => Math.round(channel + ((dark[i] - channel) * score) / 100)).join(', ')})`
}

export function profileTags(value: unknown): string[] {
  try {
    const tags = typeof value === 'string' ? JSON.parse(value) : value
    return Array.isArray(tags)
      ? tags.filter((tag): tag is string => typeof tag === 'string' && !!tag.trim())
      : []
  } catch {
    return []
  }
}
