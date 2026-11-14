// @vitest-environment jsdom
import { createApp, h, nextTick } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Tasks from '../Tasks.vue'
import { usePlanStore } from '@/stores/modules/plan'

const mocks = vi.hoisted(() => ({ today: vi.fn(), dueSummary: vi.fn(), unresolvedCount: vi.fn(), tasks: vi.fn(), push: vi.fn() }))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ isLoggedIn: true, getUserId: 'synthetic' }) }))
vi.mock('@/api/modules/learning', () => ({ learningAPI: { getTodayTasks: mocks.tasks } }))
vi.mock('@/api/modules/plan', () => ({ planAPI: { getTodayPlan: mocks.today } }))
vi.mock('@/api/modules/wrongQuestions', () => ({ wrongQuestionsAPI: { dueSummary: mocks.dueSummary, unresolvedCount: mocks.unresolvedCount } }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: mocks.push }) }))

const snapshot = {
  status: 'AVAILABLE',
  summary: '本任务对应的真实学情（生成时快照）',
  facts: [{ type: 'PROFILE', category: 'VOCABULARY', description: '词汇能力画像 45/100', profileId: 11 }]
}
const formats = [
  ['weeklyPlans', task => ({ weeklyPlans: [{ week: 1, tasks: [task] }] })],
  ['tasks', task => ({ tasks: [task] })],
  ['schedule', task => ({ schedule: [{ ...task, name: task.detail, category: 'vocab', moduleId: 'vocab-0', time: '08:00' }] })]
]

let app, host, pinia, store
const settle = async () => {
  for (let i = 0; i < 8; i++) await Promise.resolve()
  await nextTick()
}
const mount = async data => {
  mocks.today.mockResolvedValue({ id: 3, planName: 'synthetic', planJson: JSON.stringify(data) })
  const entries = data.schedule || data.tasks || data.weeklyPlans?.[0]?.tasks || []
  mocks.tasks.mockResolvedValue({ tasks: entries.map((t, i) => ({ id: 31+i, taskType: 'VOCABULARY', taskTitle: t.detail || t.name, estimatedMinutes: t.duration, status: 'PENDING', taskData: JSON.stringify({ time: '08:00', recommendationEvidence: t.recommendationEvidence }) })) })
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Tasks)
  app.use(pinia)
  app.component('RouterLink', { render: () => h('a') })
  app.mount(host)
  await settle()
}
const task = evidence => ({
  type: 'VOCABULARY', detail: '完成词汇训练（核心词汇）', duration: 10,
  ...(evidence ? { recommendationEvidence: evidence } : {})
})

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  store = usePlanStore()
  mocks.dueSummary.mockResolvedValue({ dueWords: 0, dueWrongQuestions: 0 })
  mocks.unresolvedCount.mockResolvedValue({ count: 0 })
})

afterEach(() => {
  app?.unmount()
  host?.remove()
  localStorage.clear()
})

describe('learning task presentation', () => {
  it.each(formats)('keeps %s task navigation and completion while hiding recommendation details', async (_format, wrap) => {
    await mount(wrap(task(snapshot)))
    expect(store.timeSlots[0].items[0].recommendationEvidence).toEqual(snapshot)
    const pendingTask = host.querySelector('.today-item:not(.today-item-done)')
    expect(pendingTask.querySelector('.today-name').textContent).toBe('完成词汇训练（核心词汇）')
    expect(host.querySelector('.recommendation-evidence')).toBeNull()
    expect(host.textContent).not.toContain('为什么推荐')

    pendingTask.click()
    await nextTick()
    expect(mocks.push).toHaveBeenLastCalledWith(expect.objectContaining({
      path: '/learning/vocabulary', query: expect.objectContaining({ taskId: 31 })
    }))

    expect(host.querySelector('.today-item .check').disabled).toBe(true)
    expect(store.completedCount).toBe(0)
    mocks.tasks.mockResolvedValueOnce({ tasks: [{ id: 31, taskType: 'VOCABULARY', taskTitle: '完成词汇训练', estimatedMinutes: 10, status: 'COMPLETED', taskData: JSON.stringify({ time: '08:00', recommendationEvidence: snapshot }) }] })
    await store.loadTodayPlan('synthetic')
    await nextTick()
    expect(store.completedCount).toBe(1)
    const completedTask = host.querySelector('.today-item-done')
    expect(completedTask.querySelector('.check').disabled).toBe(true)
    expect(completedTask.querySelector('.recommendation-evidence')).toBeNull()
    expect(store.timeSlots[0].items[0].recommendationEvidence).toEqual(snapshot)
    completedTask.click()
    expect(mocks.push).toHaveBeenLastCalledWith(expect.objectContaining({
      path: '/learning/vocabulary', query: expect.objectContaining({ taskId: 31 })
    }))
    expect(mocks.today).toHaveBeenCalledTimes(2)
  })

  it('shows task names without recommendation notices when snapshots are present or missing', async () => {
    await mount({ tasks: [task(snapshot), task()] })
    expect(host.querySelectorAll('.today-item .today-name')).toHaveLength(2)
    expect(host.querySelector('.recommendation-evidence')).toBeNull()
    expect(host.textContent).not.toContain('暂无已保存的推荐依据快照')
  })
})
