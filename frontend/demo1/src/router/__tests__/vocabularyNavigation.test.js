// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '@/App.vue'
import router from '@/router'

const requests = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() }))
vi.mock('@/api/request', () => ({ default: requests }))
vi.mock('@/components/WordFlowBackground.vue', () => ({ default: { render: () => null } }))
vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal()
  return { ...actual, createWebHistory: () => actual.createMemoryHistory() }
})

let app, host, pinia
const taskName = '核心词汇背诵'
const plan = {
  id: 19, planName: '合成学习计划', progress: 0,
  planJson: JSON.stringify({ tasks: [{ id: 'v1', type: 'VOCABULARY', detail: taskName, duration: 20 }] })
}
const words = [{ id: 201, word: 'resilient', phonetic: '/rɪˈzɪliənt/', translation: '有适应力的', examples: '[]' }]

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  localStorage.setItem('study_helper_token', 'synthetic-token')
  localStorage.setItem('study_helper_user', JSON.stringify({ id: 'synthetic', nickname: '测试学员' }))
  pinia = createPinia()
  setActivePinia(pinia)
  requests.get.mockImplementation(async (url) => {
    if (url === '/api/plan/today/synthetic') return plan
    if (url === '/api/learning/tasks/today') return { tasks: [{ id: 91, taskType: 'VOCABULARY', taskTitle: taskName, estimatedMinutes: 20, status: 'PENDING', taskData: JSON.stringify({ time: '08:00' }) }] }
    if (url === '/api/learning/vocabulary/review-queue') return words
    if (url.includes('due-summary')) return { dueWords: 2, dueWrongQuestions: 0 }
    return []
  })
  requests.post.mockResolvedValue({ taskId: 91, taskType: 'VOCABULARY', material: words })
  vi.stubGlobal('scrollTo', vi.fn())
  vi.stubGlobal('matchMedia', vi.fn(() => ({
    matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn()
  })))
  vi.stubGlobal('ResizeObserver', class {
    observe() {}
    unobserve() {}
    disconnect() {}
  })
})

afterEach(() => {
  app?.unmount()
  host?.remove()
  localStorage.clear()
  vi.unstubAllGlobals()
})

const mountAt = async (path) => {
  await router.replace(path)
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(App)
  app.use(pinia)
  app.use(router)
  app.directive('reveal', () => {})
  app.mount(host)
  await nextTick()
}

describe('vocabulary navigation with the real router and page', () => {
  it.each([
    ['首页背单词模块', '/', '.module-card', false],
    ['首页今日词汇任务', '/', '.dashboard-task .task-link', true],
    ['首页到期单词提醒', '/', '.review-counts button', false],
    ['学习中心背单词模块', '/learning/tasks', '.module-row', false],
    ['学习中心今日词汇任务', '/learning/tasks', '.today-item', true]
  ])('%s opens the vocabulary page and loads its words', async (_label, start, selector, hasTask) => {
    await mountAt(start)
    await vi.waitFor(() => expect(host.querySelector(selector)).not.toBeNull())
    host.querySelector(selector).click()
    await vi.waitFor(() => {
      expect(router.currentRoute.value.name).toBe('Vocabulary')
      expect(host.querySelector('.word')?.textContent).toBe('resilient')
      expect(host.querySelectorAll('.guess-actions button')).toHaveLength(2)
      expect(host.querySelector('select')).toBeNull()
    })
    if (hasTask) expect(requests.post).toHaveBeenCalledWith('/api/learning/start', expect.objectContaining({ taskId: 91 }), undefined)
    else expect(requests.get).toHaveBeenCalledWith('/api/learning/vocabulary/review-queue', { params: { category: 'CET4', size: 50 } })
    expect(router.currentRoute.value.query).toEqual(hasTask
      ? { taskId: '91', slot: 'slot-1', moduleId: 'task-91', taskName, duration: '20' }
      : {})
    if (!hasTask) expect(requests.post).not.toHaveBeenCalled()
  })
})
