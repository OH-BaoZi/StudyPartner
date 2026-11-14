// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import request from '@/api/request'
import { subscribeLearningUpdates } from '@/utils/learningUpdates'

vi.mock('@/router', () => ({ default: { push: vi.fn() } }))
vi.mock('element-plus', () => ({ ElMessage: { error: vi.fn() } }))
let listener, unsubscribe
const adapter = (code) => async (config) => ({
  config,
  status: 200,
  statusText: 'OK',
  headers: {},
  data: { code, message: 'synthetic', data: { saved: true } }
})
beforeEach(() => {
  listener = vi.fn()
  unsubscribe = subscribeLearningUpdates(listener)
  request.defaults.adapter = adapter(200)
})
afterEach(() => unsubscribe())

describe('successful learning result synchronization', () => {
  it.each([
    '/api/learning/submit',
    '/api/learning/listening/restart',
    '/api/learning/speaking/submit',
    '/api/learning/speaking/evaluate',
    '/api/learning/vocabulary/submit-free',
    '/api/learning/vocabulary/review-result',
    '/api/learning/grammar/submit-free',
    '/api/learning/reading/submit-free',
    '/api/learning/listening/submit-free',
    '/api/diagonsis/submit',
    '/api/diagonsis/uploadfile',
    '/api/diagonsis/chat/answer',
    '/api/plan/reflect',
    '/api/plan/generate',
    '/api/plan/verify-submission',
    '/api/wrong-questions/1/repractice'
  ])('notifies profile consumers only after %s has succeeded', async (url) => {
    const data = await request.post(url, {})
    expect(data).toEqual({ saved: true })
    expect(listener).toHaveBeenCalledTimes(1)
  })
  it('does not publish success for failed submissions or read-only/generation requests', async () => {
    request.defaults.adapter = adapter(500)
    await expect(
      request.post('/api/learning/submit', {}, { skipErrorMessage: true })
    ).rejects.toThrow()
    request.defaults.adapter = adapter(200)
    await request.get('/api/diagonsis/profile/synthetic')
    await request.post('/api/learning/grammar/generate-questions', {})
    expect(listener).not.toHaveBeenCalled()
  })
})
