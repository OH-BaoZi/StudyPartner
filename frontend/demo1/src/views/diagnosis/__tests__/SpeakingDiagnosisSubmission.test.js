// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Diagnosis from '../Index.vue'

const mocks = vi.hoisted(() => ({ getExam: vi.fn(), generateListening: vi.fn(), generateSpeaking: vi.fn(), evaluateSpeaking: vi.fn(), submitTest: vi.fn(), push: vi.fn() }))
vi.mock('@/api/modules/diagnosis', () => ({ diagnosisAPI: mocks }))
vi.mock('@/stores/modules/student', () => ({
  useStudentStore: () => ({ isLoggedIn: true, getUserId: 'synthetic' })
}))
vi.mock('@/composables/useAuth', () => ({ useAuth: () => ({ openLogin: vi.fn() }) }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: mocks.push }) }))
vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn(), error: vi.fn() } }))

let app, host, instances
class Recognition {
  constructor() { instances.push(this) }
  start = vi.fn()
  stop = vi.fn()
  abort = vi.fn()
}
const transcript = 'I usually study at the campus library.'
const secondTranscript = 'I enjoy reading about different cultures.'
const settle = async () => {
  for (let i = 0; i < 8; i++) await Promise.resolve()
  await nextTick()
}
const mountExam = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Diagnosis)
  app.mount(host)
  host.querySelectorAll('.choice-card')[1].click()
  await nextTick()
}
const openSpeaking = async (includeListening = false) => {
  const select = host.querySelector('select')
  select.value = 'CET4'
  select.dispatchEvent(new Event('change', { bubbles: true }))
  if (includeListening) host.querySelectorAll('input[type="checkbox"]')[0].click()
  host.querySelectorAll('input[type="checkbox"]')[1].click()
  await nextTick()
  host.querySelector('.form-actions .meeko-btn').click()
  await settle()
  host.querySelector('input[type="radio"]').click()
  await nextTick()
  host.querySelector('.form-actions .meeko-btn').click()
  await nextTick()
  if (includeListening) {
    expect(host.querySelector('.exam-head h3').textContent).toBe('听力测试')
    expect(host.querySelector('.speaking-score')).toBeNull()
    host.querySelector('input[type="radio"]').click()
    await nextTick()
    host.querySelector('.form-actions .meeko-btn').click()
    await nextTick()
  }
}
const item = (index = 0) => host.querySelectorAll('.speaking-item')[index]
const submit = () => host.querySelector('.exam-card .form-actions .meeko-btn')
const result = (recognition, text = transcript) => {
  const alternative = [{ transcript: text }]
  alternative.isFinal = true
  recognition.onresult({ resultIndex: 0, results: [alternative] })
}
const record = async (index = 0, text = transcript) => {
  item(index).querySelector('.record-btn').click()
  await nextTick()
  const recognition = instances.at(-1)
  result(recognition, text)
  recognition.onend()
  await settle()
}
const recordAll = async () => { await record(); await record(1, secondTranscript) }

beforeEach(async () => {
  vi.clearAllMocks()
  instances = []
  vi.stubGlobal('SpeechRecognition', Recognition)
  vi.stubGlobal('webkitSpeechRecognition', undefined)
  mocks.getExam.mockResolvedValue([{ questionId: 1, testId: 'issued-test', stem: 'Choose a word.', options: ['A', 'B'] }])
  mocks.generateListening.mockResolvedValue({ questions: [{ questionId: 11, stem: 'What did you hear?', options: ['A', 'B'] }] })
  mocks.generateSpeaking.mockResolvedValue({ prompts: [{ promptId: 1, text: 'Describe your campus.' }, { promptId: 2, text: 'Describe your hobby.' }] })
  await mountExam()
})

afterEach(() => { app.unmount(); host.remove(); vi.restoreAllMocks(); vi.unstubAllGlobals() })

describe('speaking diagnosis submitted once with the whole test', () => {
  it('does not offer speaking without browser recognition support', async () => {
    app.unmount()
    host.remove()
    vi.stubGlobal('SpeechRecognition', undefined)
    await mountExam()
    expect(host.querySelectorAll('input[type="checkbox"]')[1].disabled).toBe(true)
    expect(host.textContent).toContain('当前浏览器不支持 Web Speech 语音识别')
    expect(mocks.generateSpeaking).not.toHaveBeenCalled()
  })

  it('shows read-only recognition without per-prompt scoring and submits all transcripts together', async () => {
    await openSpeaking()
    expect(host.querySelector('.speaking-section input, .speaking-section textarea, .speaking-section [contenteditable="true"]')).toBeNull()
    expect(item().textContent).toContain('识别文字')
    expect(host.textContent).not.toContain('评测识别结果')
    expect(submit().disabled).toBe(true)
    await record()
    expect(item().querySelector('.recognized-text').textContent).toBe(transcript)
    expect(host.querySelector('.exam-progress').textContent.trim()).toBe('1 / 2')
    expect(submit().disabled).toBe(true)
    expect(mocks.evaluateSpeaking).not.toHaveBeenCalled()
    expect(mocks.submitTest).not.toHaveBeenCalled()
    await record(1, secondTranscript)
    expect(host.querySelector('.speaking-score')).toBeNull()
    expect(submit().disabled).toBe(false)
    mocks.submitTest.mockResolvedValue({ speakingScore: 80 })
    submit().click()
    await settle()
    expect(mocks.submitTest).toHaveBeenCalledExactlyOnceWith({
      studentId: 'synthetic', testId: 'issued-test', examType: 'CET4', answers: [{ questionId: 1, studentAnswer: 'A' }],
      speakingAnswers: [{ promptId: 1, recognizedText: transcript }, { promptId: 2, recognizedText: secondTranscript }]
    })
    expect(mocks.evaluateSpeaking).not.toHaveBeenCalled()
    expect(host.querySelector('.result-card')).not.toBeNull()
  })

  it('keeps submission disabled while a recording is active and permits rerecording before submission', async () => {
    await openSpeaking()
    await recordAll()
    expect(submit().disabled).toBe(false)
    item().querySelector('.record-btn').click()
    await nextTick()
    expect(item().querySelector('.recognized-text')).toBeNull()
    result(instances.at(-1), 'My revised spoken answer.')
    await nextTick()
    expect(submit().disabled).toBe(true)
    expect(item(1).querySelector('.record-btn').disabled).toBe(true)
    instances.at(-1).onend()
    await settle()
    expect(submit().disabled).toBe(false)
    expect(item().querySelector('.recognized-text').textContent).toBe('My revised spoken answer.')
    expect(mocks.evaluateSpeaking).not.toHaveBeenCalled()
  })

  it('does not reuse the old transcript if rerecording fails', async () => {
    await openSpeaking()
    await recordAll()
    item().querySelector('.record-btn').click()
    await nextTick()
    instances.at(-1).onerror({ error: 'not-allowed' })
    instances.at(-1).onend()
    await settle()
    expect(host.querySelector('[role="alert"]').textContent).toContain('重新录音')
    expect(host.textContent).not.toContain('输入或修改文字')
    expect(item().querySelector('.recognized-text')).toBeNull()
    expect(submit().disabled).toBe(true)
    expect(mocks.submitTest).not.toHaveBeenCalled()
  })

  it('retains all answers if the final AI assessment fails and allows an explicit resubmission', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    await openSpeaking()
    await recordAll()
    mocks.submitTest.mockRejectedValueOnce(new Error('口语综合测评暂不可用'))
    submit().click()
    await settle()
    expect(item().querySelector('.recognized-text').textContent).toBe(transcript)
    expect(item(1).querySelector('.recognized-text').textContent).toBe(secondTranscript)
    expect(submit().disabled).toBe(false)
    expect(host.querySelector('.result-card')).toBeNull()
    mocks.submitTest.mockResolvedValue({ speakingScore: 80 })
    submit().click()
    await settle()
    expect(mocks.submitTest.mock.calls[1][0]).toEqual(mocks.submitTest.mock.calls[0][0])
    expect(mocks.evaluateSpeaking).not.toHaveBeenCalled()
    expect(host.querySelector('.result-card')).not.toBeNull()
  })

  it('freezes the submitted transcripts and prevents duplicate submits or rerecording while evaluating', async () => {
    await openSpeaking()
    await record(1, secondTranscript)
    item().querySelector('.record-btn').click()
    await nextTick()
    result(instances.at(-1))
    item().querySelector('.record-btn').click()
    await settle()
    let finish
    mocks.submitTest.mockReturnValue(new Promise(resolve => { finish = resolve }))
    submit().click()
    submit().click()
    await nextTick()
    expect(mocks.submitTest).toHaveBeenCalledOnce()
    expect([...host.querySelectorAll('.speaking-item .record-btn')].every(button => button.disabled)).toBe(true)
    expect(host.querySelector('.form-actions .meeko-link').disabled).toBe(true)
    result(instances.at(-1), 'Late recognition must not replace the submitted answer.')
    await nextTick()
    expect(item().querySelector('.recognized-text').textContent).toBe(transcript)
    finish({ speakingScore: 80 })
    await settle()
    expect(mocks.submitTest.mock.calls[0][0].speakingAnswers[0].recognizedText).toBe(transcript)
  })

  it('includes listening answers in the same final submission without submitting answer keys or scores', async () => {
    await openSpeaking(true)
    await recordAll()
    mocks.submitTest.mockResolvedValue({ listeningScore: 75, speakingScore: 80 })
    submit().click()
    await settle()
    expect(mocks.submitTest).toHaveBeenCalledExactlyOnceWith(expect.objectContaining({
      listeningAnswers: [{ questionId: 11, studentAnswer: 'A' }],
      speakingAnswers: [{ promptId: 1, recognizedText: transcript }, { promptId: 2, recognizedText: secondTranscript }]
    }))
    expect(mocks.evaluateSpeaking).not.toHaveBeenCalled()
  })
})
