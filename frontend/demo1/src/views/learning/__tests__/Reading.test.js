// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Reading from '../Reading.vue'

const mocks = vi.hoisted(() => ({
  start: vi.fn(), generate: vi.fn(), submit: vi.fn(), submitFree: vi.fn(), complete: vi.fn(),
  query: {}
}))
vi.mock('vue-router', () => ({ useRoute: () => ({ query: mocks.query }) }))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ getUserId: 'synthetic' }) }))
vi.mock('@/stores/modules/plan', () => ({ usePlanStore: () => ({ setItemComplete: mocks.complete }) }))
vi.mock('@/api/modules/learning', () => ({ learningAPI: {
  startTask: mocks.start, generateReadingQuestions: mocks.generate,
  submitTask: mocks.submit, submitFreeReading: mocks.submitFree
} }))
vi.mock('@/components/learning/PracticeFeedback.vue', () => ({ default: { template: '<div />' } }))
vi.mock('@/components/learning/TaskGenerating.vue', () => ({ default: { template: '<div role="status">正在准备阅读材料与题目</div>' } }))
vi.mock('element-plus', () => ({ ElMessage: { error: vi.fn(), success: vi.fn() } }))

const questions = [{ questionId: 1, stem: 'When does the library open?', options: ['A. At nine.', 'B. At ten.'] }]
const taskData = () => ({
  practiceId: 'trusted-practice', material: { title: 'Campus library', content: 'The library opens at nine.' }, questions
})
const unavailable = () => ({
  message: 'Request failed with status code 503',
  response: { status: 503, data: { message: '题目生成暂未通过校验，请重新生成' } }
})
let app, host
const settle = async () => {
  for (let i = 0; i < 10; i++) await Promise.resolve()
  await nextTick()
}
const mount = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Reading)
  app.mount(host)
  await settle()
}

beforeEach(() => {
  vi.resetAllMocks()
  Object.keys(mocks.query).forEach(key => delete mocks.query[key])
  mocks.query.taskId = '91'
  mocks.start.mockResolvedValue(taskData())
  vi.spyOn(console, 'error').mockImplementation(() => {})
})
afterEach(() => { app?.unmount(); host?.remove(); vi.restoreAllMocks() })

describe('reading task loading and recovery', () => {
  it('keeps the server reason visible and retries the same task without entering free practice', async () => {
    mocks.start.mockRejectedValueOnce(unavailable())
    await mount()
    expect(host.querySelector('[role="alert"]').textContent).toContain('题目生成暂未通过校验')
    expect(host.textContent).not.toContain('Request failed with status code')
    expect(host.querySelector('.reading-content')).toBeNull()
    expect(mocks.complete).not.toHaveBeenCalled()

    host.querySelector('[role="alert"] button').click()
    await settle()
    expect(mocks.start).toHaveBeenLastCalledWith(
      { studentId: 'synthetic', taskId: 91 }, { skipErrorMessage: true, timeout: 270000 }
    )
    expect(mocks.start).toHaveBeenCalledTimes(2)
    expect(mocks.generate).not.toHaveBeenCalled()
    expect(host.querySelector('[role="alert"]')).toBeNull()
    expect(host.querySelector('.article-text').textContent).toBe('The library opens at nine.')
  })

  it.each([
    { ...taskData(), questions: [] },
    { ...taskData(), material: null },
    { ...taskData(), practiceId: null }
  ])('allows retry when a successful response has incomplete exercise data', async data => {
    mocks.start.mockResolvedValueOnce(data)
    await mount()
    expect(host.querySelector('[role="alert"]').textContent).toContain('阅读材料或题目不完整')
    expect(host.querySelector('.reading-content')).toBeNull()
    expect(host.querySelector('.action-row')).toBeNull()
  })

  it('hides the error during retry and prevents duplicate requests while waiting', async () => {
    mocks.start.mockRejectedValueOnce(unavailable())
    await mount()
    let resolve
    mocks.start.mockImplementationOnce(() => new Promise(done => { resolve = done }))
    const button = host.querySelector('[role="alert"] button')
    button.click()
    button.click()
    await settle()
    expect(mocks.start).toHaveBeenCalledTimes(2)
    expect(host.querySelector('[role="alert"]')).toBeNull()
    expect(host.querySelector('[role="status"]')).not.toBeNull()
    resolve(taskData())
    await settle()
    expect(host.querySelector('.reading-content')).not.toBeNull()
  })

  it('recovers free practice using the generation endpoint', async () => {
    delete mocks.query.taskId
    mocks.generate.mockRejectedValueOnce(unavailable()).mockResolvedValueOnce({
      practiceId: 'free-practice', passage: 'The library opens at nine.', questions
    })
    await mount()
    expect(host.querySelector('[role="alert"]').textContent).toContain('题目生成暂未通过校验')
    host.querySelector('[role="alert"] button').click()
    await settle()
    expect(mocks.generate).toHaveBeenCalledTimes(2)
    expect(mocks.start).not.toHaveBeenCalled()
    expect(host.querySelector('.question-item').textContent).toContain('When does the library open?')
  })

  it('submits the recovered task with its issued practice identifier', async () => {
    await mount()
    mocks.submit.mockResolvedValue({ record: { score: 100, correctCount: 1, totalCount: 1 }, evaluation: { details: [] } })
    host.querySelector('.option-item').click()
    await settle()
    host.querySelector('.action-row button').click()
    await settle()
    expect(mocks.submit).toHaveBeenCalledWith(expect.objectContaining({
      taskId: 91, practiceId: 'trusted-practice', answers: [{ questionId: 1, answer: 'A' }]
    }))
    expect(host.querySelector('.result-score').textContent).toContain('100')
  })
})
