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

let app, host, instances
class Recognition {
  constructor() { instances.push(this) }
  start = vi.fn()
  stop = vi.fn()
  abort = vi.fn()
}
const transcript = 'I enjoy reading because books introduce new ideas.'
const settle = async () => { await Promise.resolve(); await Promise.resolve(); await nextTick() }
const button = text => [...host.querySelectorAll('button')].find(item => item.textContent.includes(text))
const mount = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Speaking)
  app.config.globalProperties.$router = { push: mocks.push }
  app.mount(host)
  await settle()
}
const result = (recognition, text = transcript, isFinal = true) => {
  const alternative = [{ transcript: text }]
  alternative.isFinal = isFinal
  recognition.onresult({ resultIndex: 0, results: [alternative] })
}
const record = async () => {
  host.querySelector('.record-btn').click()
  await nextTick()
  vi.advanceTimersByTime(12000)
  const recognition = instances.at(-1)
  result(recognition)
  recognition.onend()
  await settle()
  return recognition
}
const answer = async () => {
  await record()
  button('AI 评测').click()
  await settle()
}

beforeEach(async () => {
  vi.useFakeTimers()
  vi.clearAllMocks()
  instances = []
  vi.stubGlobal('SpeechRecognition', Recognition)
  vi.stubGlobal('webkitSpeechRecognition', undefined)
  mocks.topic.mockResolvedValue({ topic: 'Describe your hobby.', practiceId: 'issued-practice' })
  await mount()
})
afterEach(() => { app.unmount(); host.remove(); vi.useRealTimers(); vi.unstubAllGlobals() })

describe('speaking practice with read-only Web Speech transcripts', () => {
  it('requires browser speech support and offers no editable answer fallback', async () => {
    app.unmount()
    host.remove()
    vi.stubGlobal('SpeechRecognition', undefined)
    await mount()
    expect(host.textContent).toContain('当前浏览器不支持 Web Speech 语音识别')
    expect(host.textContent).not.toContain('改用文字输入')
    expect(host.querySelector('.record-btn').disabled).toBe(true)
    expect(host.querySelector('textarea, input, [contenteditable="true"]')).toBeNull()
    expect(host.querySelector('.transcript-section').textContent).toContain('识别文字')
    expect(button('AI 评测')).toBeUndefined()
    host.querySelector('.record-btn').click()
    expect(instances).toHaveLength(0)
    expect(mocks.evaluate).not.toHaveBeenCalled()
  })

  it('displays the recognized words without an editor and submits the original recognition result', async () => {
    mocks.evaluate.mockResolvedValue({ fluency: 75, grammar: 78, vocabulary: 76, overallScore: 76, recordSaved: true, suggestion: '补充例子' })
    await record()
    expect(host.querySelector('.transcript-final').textContent).toBe(transcript)
    expect(host.querySelector('textarea, input, [contenteditable="true"]')).toBeNull()
    host.querySelector('.transcript-box').dispatchEvent(new InputEvent('input', { bubbles: true, data: 'Manually edited answer' }))
    button('AI 评测').click()
    await settle()
    expect(mocks.evaluate).toHaveBeenCalledExactlyOnceWith(expect.objectContaining({ durationSeconds: 12, transcript, practiceId: 'issued-practice' }))
    expect(host.querySelector('.stats-section').textContent).toContain('00:12')
    expect(host.querySelector('.feedback-section').textContent).toContain('不包含发音或声学评测')
    expect([...host.querySelectorAll('.feedback-item .item-label')].map(item => item.textContent)).toEqual(['文本连贯性', '语法', '词汇'])
    expect(host.querySelector('.record-btn').disabled).toBe(true)
    button('完成任务').click()
    expect(mocks.complete).toHaveBeenCalledWith('morning', 's1', true)
  })

  it('keeps the answer and offers retry when evaluation or persistence fails', async () => {
    mocks.evaluate.mockResolvedValue({ degraded: true, recordSaved: false, suggestion: '评价暂不可用' })
    await answer()
    expect(host.querySelector('.overall-value').textContent).toBe('暂无')
    expect(button('完成任务')).toBeUndefined()
    expect(host.querySelector('.transcript-final').textContent).toBe(transcript)
    mocks.evaluate.mockResolvedValue({ overallScore: 76, recordSaved: false, saveMessage: '学习记录未保存', suggestion: '补充例子' })
    button('重新评测').click()
    await settle()
    expect(mocks.evaluate.mock.calls[1][0].transcript).toBe(transcript)
    expect(host.querySelector('.feedback-section').textContent).toContain('学习记录未保存')
    expect(button('完成任务')).toBeUndefined()
    expect(mocks.complete).not.toHaveBeenCalled()
    expect(mocks.push).not.toHaveBeenCalled()
  })

  it('requires a completed recognition session before evaluation', async () => {
    host.querySelector('.record-btn').click()
    await nextTick()
    const recognition = instances[0]
    result(recognition, 'Unconfirmed words', false)
    await nextTick()
    expect(host.querySelector('.transcript-final').textContent).toBe('')
    expect(button('AI 评测')).toBeUndefined()
    result(recognition)
    await nextTick()
    expect(host.querySelector('.transcript-final').textContent).toBe(transcript)
    expect(button('AI 评测')).toBeUndefined()
    host.querySelector('.record-btn').click()
    await settle()
    expect(recognition.stop).toHaveBeenCalledOnce()
    expect(button('AI 评测').disabled).toBe(false)
    expect(mocks.evaluate).not.toHaveBeenCalled()
  })

  it('discards an old transcript on rerecording and keeps evaluation unavailable after speech failure', async () => {
    const previous = await record()
    host.querySelector('.retry-link').click()
    await nextTick()
    result(previous, 'Late result from discarded recording')
    await nextTick()
    expect(host.querySelector('.transcript-final').textContent).toBe('')
    host.querySelector('.record-btn').click()
    await nextTick()
    const recognition = instances[1]
    recognition.onerror({ error: 'network' })
    recognition.onend()
    await settle()
    expect(host.querySelector('[role="alert"]').textContent).toContain('重新录音')
    expect(host.textContent).not.toContain('输入或修改文字')
    expect(host.querySelector('.transcript-final').textContent).toBe('')
    expect(button('AI 评测')).toBeUndefined()
    expect(mocks.evaluate).not.toHaveBeenCalled()
  })

  it('accepts the final transcript returned after the user stops recording', async () => {
    host.querySelector('.record-btn').click()
    await nextTick()
    const recognition = instances[0]
    vi.advanceTimersByTime(12000)
    host.querySelector('.record-btn').click()
    await settle()
    expect(button('AI 评测')).toBeUndefined()
    result(recognition)
    recognition.onend()
    await settle()
    expect(host.querySelector('.transcript-final').textContent).toBe(transcript)
    expect(button('AI 评测').disabled).toBe(false)
    mocks.evaluate.mockResolvedValue({ overallScore: 76, recordSaved: true })
    button('AI 评测').click()
    await settle()
    expect(mocks.evaluate).toHaveBeenCalledExactlyOnceWith(expect.objectContaining({
      transcript, durationSeconds: 12, practiceId: 'issued-practice'
    }))
  })

  it('blocks rerecording and duplicate evaluation while a result is being saved', async () => {
    let finish
    mocks.evaluate.mockReturnValue(new Promise(resolve => { finish = resolve }))
    host.querySelector('.record-btn').click()
    await nextTick()
    result(instances[0])
    host.querySelector('.record-btn').click()
    await settle()
    const evaluate = button('AI 评测')
    evaluate.click()
    evaluate.click()
    await settle()
    expect(mocks.evaluate).toHaveBeenCalledOnce()
    expect(host.querySelector('.record-btn').disabled).toBe(true)
    result(instances[0], 'Late recognition must not replace the answer being evaluated.')
    await nextTick()
    expect(host.querySelector('.transcript-final').textContent).toBe(transcript)
    finish({ overallScore: 76, recordSaved: true })
    await settle()
    expect(button('完成任务')).toBeDefined()
  })

  it('does not record or evaluate without a server-issued practice', async () => {
    app.unmount()
    host.remove()
    mocks.topic.mockResolvedValue({ topic: 'Describe your hobby.' })
    await mount()
    expect(host.querySelector('.record-btn').disabled).toBe(true)
    host.querySelector('.record-btn').click()
    expect(instances).toHaveLength(0)
    expect(mocks.evaluate).not.toHaveBeenCalled()
  })
})
