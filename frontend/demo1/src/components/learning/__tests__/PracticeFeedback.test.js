// @vitest-environment jsdom
import { createApp, h, nextTick, ref } from 'vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import PracticeFeedback from '../PracticeFeedback.vue'

const questions = [
  {
    questionId: 12,
    stem: 'If I _____ you, I would accept the offer.',
    options: ['A. am', 'B. were']
  },
  {
    questionId: 35,
    stem: 'She has been studying English _____ three years.',
    options: ['A. since', 'B. for']
  }
]
const results = [
  {
    questionId: '35',
    correct: true,
    userAnswer: 'B',
    correctAnswer: 'B',
    analysis: 'for 后接时间段。',
    knowledgePoint: '介词搭配'
  },
  {
    questionId: '12',
    correct: false,
    userAnswer: 'A',
    correctAnswer: 'B',
    analysis: '虚拟语气中使用 were。',
    evidenceQuote: 'If I were you'
  }
]

let app, host, details
const settle = async () => {
  for (let i = 0; i < 5; i++) await Promise.resolve()
  await nextTick()
}
const mount = async (props = {}) => {
  details = ref(props.details ?? results)
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp({
    render: () => h(PracticeFeedback, { questions, ...props, details: details.value })
  })
  app.mount(host)
  await settle()
}

afterEach(() => {
  app?.unmount()
  host?.remove()
})

describe('逐题反馈', () => {
  it('按题目 ID 匹配原题和选项，展示服务端判定的红绿答案与标准答案', async () => {
    await mount()
    const cards = host.querySelectorAll('.question-card')
    expect(cards[0].querySelector('.question-stem').textContent).toBe(questions[1].stem)
    expect(cards[1].querySelector('.question-stem').textContent).toBe(questions[0].stem)
    expect(cards[0].querySelectorAll('.question-option')).toHaveLength(2)
    expect(cards[0].querySelector('.answer-entry.is-correct dd').textContent).toContain('for')
    expect(cards[1].querySelector('.answer-entry.is-incorrect dd').textContent).toContain('am')
    expect(cards[1].querySelector('.standard-answer dd').textContent).toContain('were')
  })

  it('点击后只在抽屉展示所选题解析，关闭后可查看另一题', async () => {
    await mount()
    expect(document.querySelector('.analysis-content')).toBeNull()
    host.querySelectorAll('.analysis-button')[1].click()
    await settle()
    expect(document.querySelector('[role="dialog"]').getAttribute('aria-label')).toContain(
      '第 2 题'
    )
    expect(document.querySelector('.analysis-text').textContent).toBe(results[1].analysis)
    expect(document.querySelector('blockquote').textContent).toBe(results[1].evidenceQuote)
    expect(document.querySelector('.drawer-answers .is-incorrect').textContent).toContain('A · am')
    document.querySelector('.el-drawer__close-btn').click()
    await vi.waitFor(() => expect(document.querySelector('.el-overlay').style.display).toBe('none'))
    host.querySelector('.analysis-button').click()
    await settle()
    expect(document.querySelector('.analysis-text').textContent).toBe(results[0].analysis)
    expect(document.querySelector('.analysis-content').textContent).toContain('介词搭配')
    expect(document.querySelector('blockquote')).toBeNull()
  })

  it('新一轮结果会关闭旧解析，缺少题目或解析时给出明确提示', async () => {
    await mount()
    host.querySelector('.analysis-button').click()
    await settle()
    details.value = [{ questionId: 999, correct: false }]
    await settle()
    await vi.waitFor(() => expect(document.querySelector('.el-overlay').style.display).toBe('none'))
    expect(host.textContent).toContain('题目内容暂不可用')
    expect(host.textContent).toContain('未作答')
    host.querySelector('.analysis-button').click()
    await settle()
    expect(document.querySelector('.analysis-text').textContent).toBe('暂无解析')
  })

  it('题目和解析作为文本渲染，空反馈不占位', async () => {
    const unsafe = '<img src=x onerror="alert(1)">'
    await mount({
      questions: [{ questionId: 1, stem: unsafe }],
      details: [{ questionId: 1, correct: false, analysis: unsafe }]
    })
    expect(host.querySelector('img')).toBeNull()
    expect(host.querySelector('.question-stem').textContent).toBe(unsafe)
    host.querySelector('.analysis-button').click()
    await settle()
    expect(document.querySelector('.analysis-content img')).toBeNull()
    expect(document.querySelector('.analysis-text').textContent).toBe(unsafe)
    details.value = []
    await settle()
    expect(host.querySelector('.practice-feedback')).toBeNull()
  })
})
