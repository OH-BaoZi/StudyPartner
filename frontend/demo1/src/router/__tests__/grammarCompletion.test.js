// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { createPinia, disposePinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessage } from 'element-plus'
import App from '@/App.vue'
import router from '@/router'

const requests = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
vi.mock('@/api/request', () => ({ default: requests }))
vi.mock('@/components/WordFlowBackground.vue', () => ({ default: { render: () => null } }))
vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal()
  return { ...actual, createWebHistory: () => actual.createMemoryHistory() }
})

const path = '/learning/grammar?taskId=91&slot=slot-1&moduleId=task-91&taskName=冠词练习'
const questions = [{ questionId: 1, stem: 'I saw ___ elephant.', options: ['A. a', 'B. an'] }]
const saved = {
  record: { taskId: 91, score: 0, correctCount: 0, totalCount: 1, aiFeedback: '请复习冠词' },
  evaluation: { details: [{ questionId: 1, correct: false, userAnswer: 'A', correctAnswer: 'B', analysis: '元音音素前用 an' }] },
  questions,
  points: 0
}
let app, host, pinia, completed

const mount = async (target = path) => {
  await router.replace(target)
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(App)
  app.use(pinia)
  app.use(router)
  app.directive('reveal', () => {})
  app.mount(host)
  await nextTick()
}
const unmount = () => {
  app?.unmount()
  app = null
  host?.remove()
}
const submit = async () => {
  await vi.waitFor(() => expect(host.querySelector('.option-item')).not.toBeNull())
  host.querySelector('.option-item').click()
  await nextTick()
  host.querySelector('.action-row button').click()
  await vi.waitFor(() => expect(host.querySelector('.result-section')).not.toBeNull())
}

beforeEach(() => {
  vi.resetAllMocks()
  completed = false
  localStorage.clear()
  localStorage.setItem('study_helper_token', 'synthetic-token')
  localStorage.setItem('study_helper_user', JSON.stringify({ id: 'synthetic', nickname: '测试学员' }))
  pinia = createPinia()
  setActivePinia(pinia)
  requests.get.mockImplementation(async url => {
    if (url === '/api/learning/task/91/result') return completed ? saved : null
    if (url === '/api/plan/today/synthetic') return { id: 19, studentId: 'synthetic' }
    if (url === '/api/learning/tasks/today') return { tasks: [], recordedMinutes: 1 }
    return []
  })
  requests.post.mockImplementation(async url => {
    if (url === '/api/learning/start' || url === '/api/learning/grammar/generate-questions')
      return { practiceId: 'issued-practice', questions }
    completed = true
    return saved
  })
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() })))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
})

afterEach(() => {
  unmount()
  disposePinia(pinia)
  ElMessage.closeAll()
  localStorage.clear()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('grammar completion with the real router and page', () => {
  it('keeps the submitted score and feedback on screen while refreshing the plan once', async () => {
    await mount()
    await submit()
    await vi.waitFor(() => expect(requests.get).toHaveBeenCalledWith('/api/learning/tasks/today'))
    expect(router.currentRoute.value.name).toBe('Grammar')
    expect(host.querySelector('.score-num').textContent).toBe('0')
    expect(host.querySelector('.practice-feedback').textContent).toContain('I saw ___ elephant.')
    expect(host.querySelector('.practice-feedback').textContent).toContain('回答错误')
    expect(requests.get.mock.calls.filter(([url]) => url === '/api/learning/tasks/today')).toHaveLength(1)
    expect(requests.post.mock.calls.filter(([url]) => url === '/api/learning/start')).toHaveLength(1)
    expect(requests.post).toHaveBeenCalledWith('/api/learning/submit', expect.objectContaining({
      taskId: 91, practiceId: 'issued-practice', answers: [{ questionId: 1, answer: 'A' }]
    }))
  })

  it('restores the result after remount without starting, grading or rewarding the task again', async () => {
    await mount()
    await submit()
    unmount()
    requests.post.mockClear()
    await mount()
    await vi.waitFor(() => expect(host.querySelector('.result-section')).not.toBeNull())
    expect(host.querySelector('.result-feedback').textContent).toContain('请复习冠词')
    expect(host.querySelector('.practice-feedback').textContent).toContain('I saw ___ elephant.')
    expect(requests.post).not.toHaveBeenCalled()
    expect(router.currentRoute.value.name).toBe('Grammar')
    host.querySelector('.result-actions button').click()
    await vi.waitFor(() => expect(router.currentRoute.value.name).toBe('LearningTasks'))
  })

  it('opens a completed task directly as feedback without requesting a new start', async () => {
    completed = true
    await mount()
    await vi.waitFor(() => expect(host.querySelector('.result-section')).not.toBeNull())
    expect(host.querySelector('.grammar-content')).toBeNull()
    expect(requests.post).not.toHaveBeenCalled()
    expect(host.querySelector('.practice-feedback').textContent).toContain('B')
  })

  it('recovers the saved result if another tab completes the task between reading and starting', async () => {
    requests.post.mockImplementationOnce(async () => {
      completed = true
      throw Object.assign(new Error('任务已完成，请查看学习记录'), { status: 409 })
    })
    await mount()
    await vi.waitFor(() => expect(host.querySelector('.result-section')).not.toBeNull())
    expect(host.querySelector('[role="alert"]')).toBeNull()
    expect(router.currentRoute.value.name).toBe('Grammar')
    expect(requests.post).toHaveBeenCalledTimes(1)
  })

  it('shows an actionable error for a different conflict and allows a reload', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    requests.post.mockRejectedValueOnce(Object.assign(new Error('计划已调整，请刷新学习中心'), { status: 409 }))
    await mount()
    await vi.waitFor(() => expect(host.querySelector('[role="alert"]')).not.toBeNull())
    expect(host.querySelector('[role="alert"]').textContent).toContain('计划已调整')
    expect(host.querySelector('.result-section')).toBeNull()
    expect(router.currentRoute.value.name).toBe('Grammar')
    host.querySelector('.load-error button').click()
    await vi.waitFor(() => expect(host.querySelector('.option-item')).not.toBeNull())
    expect(host.querySelector('[role="alert"]')).toBeNull()
  })

  it('does not start a task if reading its saved result fails', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    requests.get.mockRejectedValueOnce(new Error('暂时无法读取学习记录'))
    await mount()
    await vi.waitFor(() => expect(host.querySelector('[role="alert"]')).not.toBeNull())
    expect(host.querySelector('[role="alert"]').textContent).toContain('暂时无法读取学习记录')
    expect(requests.post).not.toHaveBeenCalled()
  })

  it('keeps free practice available without reading or starting a plan task', async () => {
    await mount('/learning/grammar')
    await submit()
    expect(requests.get).not.toHaveBeenCalled()
    expect(requests.post).toHaveBeenCalledWith('/api/learning/grammar/submit-free', expect.objectContaining({
      practiceId: 'issued-practice', answers: ['A']
    }))
    expect(router.currentRoute.value.name).toBe('Grammar')
    expect(host.querySelector('.result-actions button').textContent).toContain('再做一次')
  })
})
