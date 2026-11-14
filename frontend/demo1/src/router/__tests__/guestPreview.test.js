// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '@/App.vue'
import router from '@/router'
import { useAuth } from '@/composables/useAuth'
import { useStudentStore } from '@/stores/modules/student'

const requests = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() }))
vi.mock('@/api/request', () => ({ default: requests }))
vi.mock('@/components/WordFlowBackground.vue', () => ({ default: { render: () => null } }))
vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal()
  return { ...actual, createWebHistory: () => actual.createMemoryHistory() }
})

let app, host, pinia
const settle = async () => {
  for (let i = 0; i < 8; i++) await Promise.resolve()
  await nextTick()
}

const mountAt = async (path) => {
  await router.replace(path)
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(App)
  app.use(pinia)
  app.use(router)
  app.directive('reveal', () => {})
  app.mount(host)
  await settle()
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  sessionStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  useAuth().closeAuth()
  requests.get.mockResolvedValue(null)
  requests.post.mockResolvedValue(null)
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
  useAuth().closeAuth()
  app?.unmount()
  app = null
  host?.remove()
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

describe('guest pages with a login prompt', () => {
  it.each([
    ['/diagnosis', '登录后开始诊断'],
    ['/chat', '登录后即可开始对话'],
    ['/plan/overview', '登录后使用计划构建器'],
    ['/learning/tasks', '登录后查看您的学习任务'],
    ['/learning/wrong-questions', '登录后查看您的错题本'],
    ['/knowledge-graph', '登录后查看您的知识图谱'],
    ['/learning/report', '登录后查看您的学习报告'],
    ['/points', '登录后查看您的积分'],
    ['/group', '登录后加入学习小组']
  ])('keeps guests on %s and opens login only after their click', async (path, prompt) => {
    const fullPath = `${path}?from=guest#preview`
    await mountAt(fullPath)

    expect(router.currentRoute.value.fullPath).toBe(fullPath)
    expect(host.textContent).toContain(prompt)
    expect(useAuth().isVisible.value).toBe(false)
    expect(requests.get).not.toHaveBeenCalled()
    expect(requests.post).not.toHaveBeenCalled()

    const login = [...host.querySelectorAll('a, button')].find(item => item.textContent.includes('登录 / 注册'))
    login.click()
    await settle()
    expect(useAuth().isVisible.value).toBe(true)
    expect(router.currentRoute.value.fullPath).toBe(fullPath)
    expect(document.body.textContent).toContain('欢迎回来')
    useAuth().closeAuth()
    await settle()
    expect(host.textContent).toContain(prompt)
    expect(router.currentRoute.value.fullPath).toBe(fullPath)
  })

  it('loads the current page after popup login without another navigation', async () => {
    await mountAt('/group')
    expect(requests.get).not.toHaveBeenCalled()
    requests.post.mockResolvedValue({ id: 'synthetic', nickname: '合成同学', token: 'synthetic-token' })
    requests.get.mockResolvedValue([{ id: 7, name: '合成学习小组', currentMembers: 1, maxMembers: 10 }])

    host.querySelector('.empty-state .meeko-btn').click()
    await useStudentStore().login({ username: 'synthetic', password: 'synthetic-only' })
    useAuth().onAuthSuccess()
    await settle()

    expect(router.currentRoute.value.path).toBe('/group')
    expect(requests.get).toHaveBeenCalledWith('/api/incentive/group/my/synthetic')
    expect(host.querySelector('.group-list').textContent).toContain('合成学习小组')
    expect(host.querySelector('.empty-state')).toBeNull()
    expect(useAuth().isVisible.value).toBe(false)
  })

  it.each([
    {
      path: '/learning/wrong-questions',
      endpoint: '/api/wrong-questions',
      selector: '.wq-list',
      content: '合成错题记录',
      response: [{ id: 7, stem: '合成错题记录', status: 'UNRESOLVED', wrongCount: 1 }]
    },
    {
      path: '/knowledge-graph',
      endpoint: '/api/diagonsis/profile/synthetic',
      selector: '.stats-row',
      content: '已评估维度',
      response: { id: 1, studentId: 'synthetic', vocabularyScore: 60 }
    },
    {
      path: '/learning/report',
      endpoint: '/api/learning/report',
      selector: '.narrative-summary',
      content: '合成学习结论',
      response: {
        title: '总体学习报告', summary: '合成学习结论', mode: 'DATA',
        statistics: { recordCount: 0, scoredCount: 0, studyDays: 0, types: [] },
        diagnosisHistory: [], activity: [], sections: [], evidence: []
      }
    }
  ])('loads $path after popup login and clears its content after logout', async ({ path, endpoint, selector, content, response }) => {
    const fullPath = `${path}?from=guest#preview`
    await mountAt(fullPath)
    expect(requests.get).not.toHaveBeenCalled()
    expect(host.querySelector('.toolbar')).toBeNull()
    expect(host.querySelector(selector)).toBeNull()

    requests.post.mockResolvedValue({ id: 'synthetic', nickname: '合成同学', token: 'synthetic-token' })
    requests.get.mockImplementation(async url => {
      if (url === endpoint) return response
      if (url.startsWith('/api/learning/plan/')) return null
      if (url.startsWith('/api/diagonsis/history/')) return []
      if (url.startsWith('/api/learning/records/')) return []
      return { count: 1 }
    })
    host.querySelector('.empty-state .meeko-btn').click()
    await useStudentStore().login({ username: 'synthetic', password: 'synthetic-only' })
    useAuth().onAuthSuccess()
    await settle()

    expect(router.currentRoute.value.fullPath).toBe(fullPath)
    expect(requests.get.mock.calls.filter(([url]) => url === endpoint)).toHaveLength(1)
    expect(host.querySelector(selector).textContent).toContain(content)
    expect(host.querySelector('.learning-guest-page')).toBeNull()
    expect(useAuth().isVisible.value).toBe(false)
    expect(requests.post).toHaveBeenCalledTimes(1)

    requests.get.mockClear()
    useStudentStore().logout()
    await settle()
    expect(router.currentRoute.value.fullPath).toBe(fullPath)
    expect(host.querySelector('.learning-guest-page')).not.toBeNull()
    expect(host.querySelector(selector)).toBeNull()
    expect(requests.get).not.toHaveBeenCalled()
  })

  it.each([
    ['.hero-link', '/diagnosis', '登录后开始诊断'],
    ['.module-card', '/learning/tasks', '登录后查看您的学习任务']
  ])('opens a guest preview from the homepage entry %s', async (selector, path, prompt) => {
    await mountAt('/')
    host.querySelector(selector).click()
    await vi.waitFor(() => expect(router.currentRoute.value.path).toBe(path))
    await settle()
    expect(host.textContent).toContain(prompt)
    expect(useAuth().isVisible.value).toBe(false)
    expect(requests.get).not.toHaveBeenCalled()
  })
})

describe('pages that still require login', () => {
  it.each([
    '/plan/detail/42', '/plan/adjust/42', '/profile', '/learning/vocabulary'
  ])('keeps %s protected and preserves the return address', async (path) => {
    const fullPath = `${path}?taskId=42#detail`
    await router.replace(fullPath)
    expect(router.currentRoute.value.path).toBe('/auth/login')
    expect(router.currentRoute.value.query.redirect).toBe(fullPath)
  })
})
