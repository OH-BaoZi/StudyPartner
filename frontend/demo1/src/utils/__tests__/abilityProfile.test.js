import { describe, expect, it } from 'vitest'
import {
  ABILITY_DIMENSIONS,
  abilityNodeColor,
  abilityPercent,
  profileAbilities
} from '../abilityProfile'

describe('personal ability scores', () => {
  it('keeps zero distinct from missing scores and clamps the percentage to the score range', () => {
    expect(abilityPercent(0)).toBe(0)
    for (const value of [null, undefined, '', ' ', false, {}, NaN, Infinity]) {
      expect(abilityPercent(value)).toBeNull()
    }
    expect(abilityPercent(-5)).toBe(0)
    expect(abilityPercent(120)).toBe(100)
    expect(abilityPercent('72')).toBe(72)
  })

  it('always maps exactly the six profile dimensions without inventing scores', () => {
    const nodes = profileAbilities({ vocabularyScore: 0, grammarScore: 60, readingScore: 100 })
    expect(nodes.map((node) => node.label)).toEqual([
      '词汇',
      '语法',
      '阅读',
      '听力',
      '写作',
      '口语'
    ])
    expect(nodes.map((node) => node.score)).toEqual([0, 60, 100, null, null, null])
    expect(profileAbilities(null).every((node) => node.score === null)).toBe(true)
  })

  it('uses a continuously darker color for a higher score, with a separate unknown state', () => {
    for (const dimension of ABILITY_DIMENSIONS) {
      const rgb = (score) => abilityNodeColor(score, dimension).match(/\d+/g).map(Number)
      for (let score = 1; score <= 100; score++) {
        const before = rgb(score - 1)
        const after = rgb(score)
        expect(after.every((channel, i) => channel <= before[i])).toBe(true)
        expect(after.some((channel, i) => channel < before[i])).toBe(true)
      }
      expect(abilityNodeColor(null, dimension)).not.toBe(abilityNodeColor(0, dimension))
      expect(abilityNodeColor(120, dimension)).toBe(abilityNodeColor(100, dimension))
    }
  })
})
