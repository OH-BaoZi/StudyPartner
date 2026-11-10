// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Speaking from '../Speaking.vue'

const mocks = vi.hoisted(() => ({
  evaluate: vi.fn(), topic: vi.fn(), complete: vi.fn(), push: vi.fn(),
  success: vi.fn(), warning: vi.fn(), error: vi.fn()
}))
vi.mock('vue-router', () => ({ useRoute: () => ({ query: { slot: 'morning', moduleId: 's1' } }), useRouter: () => ({ push: mocks.push }) }))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ getUserId: 'synthetic' }) }))
vi.mock('@/stores/modules/plan', () => ({ usePlanStore: () => ({ setItemComplete: mocks.complete }) }))
vi.mock('@/api/modules/learning', () => ({ learningAPI: { evaluateSpeaking: mocks.evaluate, getSpeakingTopic: mocks.topic } }))
vi.mock('element-plus', () => ({ ElMessage: { success: mocks.success, warning: mocks.warning, error: mocks.error } }))

let app, host
const settle = async () => { await Promise.resolve(); await Promise.resolve(); await nextTick() }
const button = text => [...host.querySelectorAll('button')].find(item => item.textContent.includes(text))
const answer = async () => {
  const textarea = host.querySelector('.text-fallback')
  textarea.value = 'I enjoy reading because books introduce new ideas.'
  textarea.dispatchEvent(new Event('input', { bubbles: true }))
  await nextTick()
  button('使用文字回答评测').click()
  await nextTick()
  button('AI 评测').click()
  await settle()
}

beforeEach(async () => {
  vi.clearAllMocks()
  vi.stubGlobal('SpeechRecognition', undefined)
  vi.stubGlobal('webkitSpeechRecognition', undefined)
  mocks.topic.mockResolvedValue({ topic: 'Describe your hobby.' })
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Speaking)
  app.config.globalProperties.$router = { push: mocks.push }
  app.mount(host)
  await settle()
})
afterEach(() => { app.unmount(); host.remove(); vi.unstubAllGlobals() })

describe('transcript practice without browser speech support', () => {
  it('submits text without inventing recording duration or pronunciation and completes only a saved result', async () => {
    mocks.evaluate.mockResolvedValue({ fluency: 75, grammar: 78, vocabulary: 76, overallScore: 76, recordSaved: true, suggestion: '补充例子' })
    expect(host.querySelector('.record-btn').disabled).toBe(true)
    await answer()
    expect(mocks.evaluate).toHaveBeenCalledWith(expect.objectContaining({ durationSeconds: null, transcript: expect.stringContaining('reading') }))
    expect(host.querySelector('.stats-section').textContent).toContain('未录音')
    expect(host.querySelector('.feedback-section').textContent).toContain('不包含发音或声学评测')
    expect([...host.querySelectorAll('.feedback-item .item-label')].map(item => item.textContent)).toEqual(['文本连贯性', '语法', '词汇'])
    button('完成任务').click()
    expect(mocks.complete).toHaveBeenCalledWith('morning', 's1', true)
  })

  it('keeps the answer and offers retry when evaluation or persistence fails', async () => {
    mocks.evaluate.mockResolvedValue({ degraded: true, recordSaved: false, suggestion: '评价暂不可用' })
    await answer()
    expect(host.querySelector('.overall-value').textContent).toBe('暂无')
    expect(button('完成任务')).toBeUndefined()
    expect(host.querySelector('.text-fallback').value).toContain('reading')
    mocks.evaluate.mockResolvedValue({ overallScore: 76, recordSaved: false, saveMessage: '学习记录未保存', suggestion: '补充例子' })
    button('重新评测').click()
    await settle()
    expect(host.querySelector('.feedback-section').textContent).toContain('学习记录未保存')
    expect(button('完成任务')).toBeUndefined()
    expect(mocks.complete).not.toHaveBeenCalled()
    expect(mocks.push).not.toHaveBeenCalled()
  })
})
