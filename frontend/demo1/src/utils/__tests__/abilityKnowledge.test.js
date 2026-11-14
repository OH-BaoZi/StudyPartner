import { describe, expect, it } from 'vitest'
import { personalAbilityKnowledge, pointEvidence } from '../abilityKnowledge'

const profile = (overrides = {}) => ({ studentId: 'a', ...overrides })
const record = (overrides = {}) => ({
  id: 12,
  studentId: 'a',
  taskType: 'WRITING',
  createdAt: '2026-11-13T12:00:00',
  ...overrides
})
const branch = (branches, key) => branches.find((item) => item.key === key)
const point = (branches, key, id) =>
  branch(branches, key).points.find((item) => item.id === `${key}:${id}`)

describe('personal ability knowledge evidence', () => {
  it('expands all six teaching branches without guessing subpoint results from scores', () => {
    const branches = personalAbilityKnowledge(profile({ vocabularyScore: 100, writingScore: 0 }))
    expect(branches).toHaveLength(6)
    expect(branches.flatMap((item) => item.points)).toHaveLength(26)
    expect(branches.flatMap((item) => item.points).every((item) => item.state === 'unknown')).toBe(
      true
    )
    expect(branch(branches, 'readingScore').points.map((item) => item.label)).toEqual([
      '篇章理解',
      '长难句理解',
      '细节定位',
      '推理判断',
      '主旨概括'
    ])
  })

  it('maps explicit writing strengths and weaknesses to different subpoints with their source', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({
        aiFeedback: '优点：词汇量丰富。不足：句式单一。建议：多积累复合句。'
      })
    ])
    expect(point(branches, 'writingScore', 'vocabulary').state).toBe('strength')
    const sentence = point(branches, 'writingScore', 'sentence')
    expect(sentence.state).toBe('weakness')
    expect(sentence.evidence).toEqual([
      expect.objectContaining({
        text: '句式单一',
        source: '学习记录 #12',
        recordId: 12,
        recordedAt: '2026-11-13T12:00:00'
      })
    ])
    expect(
      branch(branches, 'vocabularyScore').points.every((item) => item.state === 'unknown')
    ).toBe(true)
  })

  it('uses structured feedback and weak point arrays only in the matching practice dimension', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({
        taskType: 'READING',
        weakPoints: '["长难句理解"]',
        aiFeedback: JSON.stringify({ strengths: ['篇章理解到位'], weaknesses: ['细节定位不准确'] })
      })
    ])
    expect(point(branches, 'readingScore', 'sentence').state).toBe('weakness')
    expect(point(branches, 'readingScore', 'detail').state).toBe('weakness')
    expect(point(branches, 'readingScore', 'comprehension').state).toBe('strength')
    expect(branch(branches, 'writingScore').points.every((item) => item.state === 'unknown')).toBe(
      true
    )
  })

  it('keeps explicit profile context and does not turn a general grammar label into writing performance', () => {
    const branches = personalAbilityKnowledge(
      profile({
        strengths: '["写作词汇量丰富", "阅读主旨概括准确"]',
        weaknesses: '["语法基础", "听力细节捕捉不足"]'
      })
    )
    expect(point(branches, 'writingScore', 'vocabulary').state).toBe('strength')
    expect(point(branches, 'readingScore', 'main-idea').state).toBe('strength')
    expect(point(branches, 'listeningScore', 'detail').state).toBe('weakness')
    expect(point(branches, 'grammarScore', 'other').evidence[0].text).toBe('语法基础')
    expect(point(branches, 'writingScore', 'grammar').state).toBe('unknown')
  })

  it('labels unscoped profile associations as related clues and avoids inventing oral or listening evidence', () => {
    const branches = personalAbilityKnowledge(profile({ strengths: '["词汇量丰富"]' }))
    expect(point(branches, 'vocabularyScore', 'breadth').evidence[0].source).toBe(
      '个人画像 · 相关线索'
    )
    expect(point(branches, 'writingScore', 'vocabulary').evidence[0].source).toBe(
      '个人画像 · 相关线索'
    )
    expect(branch(branches, 'speakingScore').points.every((item) => item.state === 'unknown')).toBe(
      true
    )
    expect(
      branch(branches, 'listeningScore').points.every((item) => item.state === 'unknown')
    ).toBe(true)
  })

  it('ignores placeholder results, suggestions and numerical feedback', () => {
    const branches = personalAbilityKnowledge(
      profile({
        strengths: '["暂无分析结果", "学习基础待提升"]',
        weaknesses: '["暂无明显薄弱项", "未评估"]'
      }),
      [
        record({ weakPoints: ['暂无明显薄弱项'], aiFeedback: '建议：多练习长难句。' }),
        record({ id: 13, aiFeedback: '{"score":90,"sentence":90}' })
      ]
    )
    expect(branches.flatMap((item) => item.points).every((item) => item.state === 'unknown')).toBe(
      true
    )
  })

  it('retains both positive and negative evidence as mixed performance instead of replacing either one', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({ aiFeedback: '优势：句式多样。' }),
      record({ id: 13, aiFeedback: '不足：句式单一。', createdAt: '2026-11-14T12:00:00' })
    ])
    const sentence = point(branches, 'writingScore', 'sentence')
    expect(sentence.state).toBe('mixed')
    expect(sentence.evidence.map((item) => item.recordId)).toEqual([13, 12])
    expect(pointEvidence([sentence], 'strength')).toEqual([
      expect.objectContaining({ pointLabel: '句式表达', text: '句式多样' })
    ])
  })

  it('preserves specific feedback that does not match the predefined teaching catalog', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({ weakPoints: ['书信称呼格式错误'] })
    ])
    expect(point(branches, 'writingScore', 'other').state).toBe('weakness')
    expect(point(branches, 'writingScore', 'other').evidence[0].text).toBe('书信称呼格式错误')
  })

  it('excludes another student, invalid records and unknown task types', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({ studentId: 'b', weakPoints: ['句式单一'] }),
      record({ id: 0, weakPoints: ['句式单一'] }),
      record({ taskType: 'UNKNOWN', weakPoints: ['句式单一'] })
    ])
    expect(branches.flatMap((item) => item.points).every((item) => item.state === 'unknown')).toBe(
      true
    )
  })

  it('can use the authenticated student records before a diagnosis profile exists', () => {
    const records = [record({ weakPoints: ['句式单一'] })]
    expect(
      point(personalAbilityKnowledge(null, records, 'a'), 'writingScore', 'sentence').state
    ).toBe('weakness')
    expect(point(personalAbilityKnowledge(null, records), 'writingScore', 'sentence').state).toBe(
      'unknown'
    )
  })

  it('recognizes clear observations in existing unstructured feedback without treating advice as a result', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({
        aiFeedback: '词汇量丰富，但句式单一，篇章结构不够清晰。建议：使用准确的词汇，确保内容完整。'
      })
    ])
    expect(point(branches, 'writingScore', 'vocabulary').state).toBe('strength')
    expect(point(branches, 'writingScore', 'sentence').state).toBe('weakness')
    expect(point(branches, 'writingScore', 'structure').state).toBe('weakness')
    expect(point(branches, 'writingScore', 'argument').state).toBe('unknown')
  })

  it('does not invert negated criticism or classify imperative wording as evidence', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({
        aiFeedback:
          '句式并不单一。未发现明显语法错误。用词错误较少。词汇量不太丰富。语法未能准确运用。确保篇章结构完整。'
      })
    ])
    expect(branches.flatMap((item) => item.points).every((item) => item.state === 'unknown')).toBe(
      true
    )
  })

  it('limits oral analysis to transcript content instead of accepting unsupported acoustic feedback', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({ taskType: 'SPEAKING', aiFeedback: '优点：发音清晰。', weakPoints: ['词汇表达单一'] })
    ])
    const speaking = branch(branches, 'speakingScore')
    expect(point(branches, 'speakingScore', 'vocabulary').state).toBe('weakness')
    expect(
      speaking.points.flatMap((item) => item.evidence).some((item) => item.text.includes('发音'))
    ).toBe(false)
  })

  it('recognizes markdown feedback headings and treats translation as written expression', () => {
    const branches = personalAbilityKnowledge(profile(), [
      record({
        taskType: 'TRANSLATION',
        aiFeedback: '**优势：** 词汇运用准确。\n**不足**：长难句翻译中语序不自然。'
      })
    ])
    expect(point(branches, 'writingScore', 'vocabulary').state).toBe('strength')
    expect(point(branches, 'writingScore', 'sentence').state).toBe('weakness')
    expect(branch(branches, 'readingScore').points.every((item) => item.state === 'unknown')).toBe(
      true
    )
  })
})
