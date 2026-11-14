// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Vocabulary from '../Vocabulary.vue'

const mocks = vi.hoisted(() => ({
  query: {}, queue: vi.fn(), start: vi.fn(), submit: vi.fn(), refreshPlan: vi.fn(), push: vi.fn(),
  generate: vi.fn(), submitTask: vi.fn(), success: vi.fn(), error: vi.fn()
}))
vi.mock('vue-router', () => ({ useRoute: () => ({ query: mocks.query }), useRouter: () => ({ push: mocks.push }) }))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ getUserId: 'synthetic' }) }))
vi.mock('@/stores/modules/plan', () => ({ usePlanStore: () => ({ loadTodayPlan: mocks.refreshPlan }) }))
vi.mock('@/api/modules/learning', () => ({ learningAPI: {
  getReviewQueue: mocks.queue, startTask: mocks.start, submitReviewResult: mocks.submit,
  generateVocabularyQuestions: mocks.generate, submitTask: mocks.submitTask
} }))
vi.mock('element-plus', async (importOriginal) => ({
  ...await importOriginal(), ElMessage: { success: mocks.success, error: mocks.error }
}))

const word = (id = 1) => ({
  id, word: `word${id}`, phonetic: '/wɜːd/', translation: `释义${id}`,
  examples: JSON.stringify([{ sentence: `Example ${id}.`, translation: `例句${id}。` }])
})
let app, host
const settle = async () => {
  for (let i = 0; i < 10; i++) await Promise.resolve()
  await nextTick()
}
const mount = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Vocabulary)
  app.directive('loading', () => {})
  app.mount(host)
  await settle()
}
const answer = async (known = true) => {
  host.querySelectorAll('.guess-actions button')[known ? 1 : 0].click()
  await settle()
}
const next = async () => {
  host.querySelector('.next-word-btn').click()
  await settle()
}

beforeEach(() => {
  vi.resetAllMocks()
  Object.keys(mocks.query).forEach(key => delete mocks.query[key])
  mocks.queue.mockResolvedValue([word(1), word(2)])
  mocks.start.mockResolvedValue({ material: [word(1)] })
  mocks.submit.mockResolvedValue({ processed: 1, points: 0 })
  vi.spyOn(console, 'error').mockImplementation(() => {})
})
afterEach(() => { app?.unmount(); host?.remove(); vi.restoreAllMocks() })

describe('vocabulary flashcard review', () => {
  it('reveals the meaning and example only after self assessment and resets for the next word', async () => {
    await mount()
    expect(host.querySelector('.word').textContent).toBe('word1')
    expect(host.querySelector('.meaning')).toBeNull()
    await answer(false)
    expect(host.querySelector('.meaning-text').textContent).toBe('释义1')
    expect(host.querySelector('.example').textContent).toBe('Example 1.')
    expect(host.querySelector('.example-trans').textContent).toBe('例句1。')
    expect(host.querySelector('.confirm-tag').textContent).toContain('不认识')
    await next()
    expect(host.querySelector('.word').textContent).toBe('word2')
    expect(host.querySelector('.meaning')).toBeNull()
    expect(mocks.submit).not.toHaveBeenCalled()
  })

  it('keeps vocabulary tasks and named free practice in the flashcard flow', async () => {
    mocks.query.taskName = '词根词缀与语境词汇练习'
    await mount()
    expect(mocks.queue).toHaveBeenCalledWith('CET4', 50)
    expect(mocks.generate).not.toHaveBeenCalled()
    expect(host.querySelector('select')).toBeNull()
  })

  it('saves the issued plan words through the review endpoint and refreshes task completion', async () => {
    mocks.query.taskId = '91'
    await mount()
    expect(mocks.start).toHaveBeenCalledWith({ studentId: 'synthetic', taskId: 91 })
    expect(mocks.queue).not.toHaveBeenCalled()
    await answer()
    await next()
    expect(mocks.submit).toHaveBeenCalledWith(expect.objectContaining({
      taskId: 91, requestId: expect.any(String), completed: true,
      results: [{ wordId: 1, quality: 5 }], duration: expect.any(Number)
    }))
    expect(mocks.submitTask).not.toHaveBeenCalled()
    expect(mocks.refreshPlan).toHaveBeenCalledWith('synthetic')
    expect(mocks.push).toHaveBeenCalledWith('/learning/tasks')
  })

  it('counts each batch from one and submits all batches once', async () => {
    mocks.queue.mockResolvedValue(Array.from({ length: 12 }, (_, i) => word(i + 1)))
    await mount()
    for (let i = 0; i < 10; i++) { await answer(); await next() }
    expect(host.querySelector('.batch-text').textContent).toContain('第 2 / 2 组')
    expect(host.querySelector('.progress-text').textContent).toContain('1 / 2')
    expect(mocks.submit).not.toHaveBeenCalled()
    await answer(false)
    await next()
    await answer()
    await next()
    expect(mocks.submit).toHaveBeenCalledOnce()
    expect(mocks.submit.mock.calls[0][0].results).toHaveLength(12)
    expect(mocks.submit.mock.calls[0][0].results[10]).toEqual({ wordId: 11, quality: 1 })
    expect(mocks.success).toHaveBeenLastCalledWith('全部完成！共 12 词，认识 11 词')
  })

  it('retains the full answers and request identity after failure and prevents overlapping retries', async () => {
    mocks.queue.mockResolvedValue([word(1)])
    mocks.submit.mockRejectedValueOnce(new Error('save failed'))
    await mount()
    await answer(false)
    await next()
    expect(mocks.push).not.toHaveBeenCalled()
    expect(mocks.error).toHaveBeenCalledWith(expect.stringContaining('作答已保留'))
    const first = mocks.submit.mock.calls[0][0]
    let finishSave
    mocks.submit.mockImplementationOnce(() => new Promise(resolve => { finishSave = resolve }))
    await next()
    expect(host.querySelector('.next-word-btn').disabled).toBe(true)
    expect(host.querySelector('.next-word-btn').textContent).toContain('保存中')
    host.querySelector('.next-word-btn').click()
    expect(mocks.submit).toHaveBeenCalledTimes(2)
    expect(mocks.submit.mock.calls[1][0]).toMatchObject({ requestId: first.requestId, results: first.results })
    finishSave({ processed: 1 })
    await settle()
    expect(mocks.push).toHaveBeenCalledOnce()
  })

  it('shows load failure and retries without fabricating vocabulary', async () => {
    mocks.queue.mockRejectedValueOnce(new Error('network failure'))
    await mount()
    expect(host.querySelector('[role="alert"]').textContent).toContain('network failure')
    expect(host.querySelector('.word-card')).toBeNull()
    host.querySelector('[role="alert"] button').click()
    await settle()
    expect(host.querySelector('[role="alert"]')).toBeNull()
    expect(host.querySelector('.word').textContent).toBe('word1')
  })
})
