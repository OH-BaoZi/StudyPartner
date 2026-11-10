// @vitest-environment jsdom
import { createApp, h, nextTick } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Overview from '../Overview.vue'
import { usePlanStore } from '@/stores/modules/plan'

const mocks = vi.hoisted(() => ({
  confirm: vi.fn(), generate: vi.fn(), today: vi.fn(), profile: vi.fn(), history: vi.fn(),
  success: vi.fn(), error: vi.fn(), warning: vi.fn()
}))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ isLoggedIn: true, getUserId: 'synthetic' }) }))
vi.mock('@/composables/useAuth', () => ({ useAuth: () => ({ openLogin: vi.fn() }) }))
vi.mock('@/api/modules/plan', () => ({ planAPI: { generate: mocks.generate, getTodayPlan: mocks.today } }))
vi.mock('@/api/modules/diagnosis', () => ({ diagnosisAPI: { getProfile: mocks.profile, getHistory: mocks.history } }))
vi.mock('element-plus', () => ({ ElMessageBox: { confirm: mocks.confirm }, ElMessage: { success: mocks.success, error: mocks.error, warning: mocks.warning } }))

const snapshot = { status: 'AVAILABLE', summary: '真实语法练习', facts: [{ type: 'PRACTICE', recordId: 11, description: '学习记录 #11：0/1 题正确' }] }
const plan = () => ({ id: 3, planName: 'synthetic', progress: 0, planJson: JSON.stringify({
  tasks: [{ type: 'GRAMMAR', detail: '虚拟语气练习', duration: 20, recommendationEvidence: snapshot }],
  recommendationEvidence: snapshot
}) })
let app, host, store
const settle = async () => { for (let i = 0; i < 5; i++) await Promise.resolve(); await nextTick() }

beforeEach(async () => {
  vi.clearAllMocks()
  const pinia = createPinia()
  setActivePinia(pinia)
  store = usePlanStore()
  mocks.today.mockResolvedValue(plan())
  mocks.profile.mockResolvedValue(null)
  mocks.history.mockResolvedValue([])
  host = document.createElement('div'); document.body.appendChild(host)
  app = createApp(Overview)
  app.use(pinia)
  app.component('RouterLink', { render: () => h('a') })
  app.mount(host)
  await settle()
})
afterEach(() => { app.unmount(); host.remove() })

describe('saved plan evidence and confirmation', () => {
  it('loads record evidence and leaves saved plan intact when confirmation is cancelled', async () => {
    expect(host.querySelector('.recommendation-evidence').textContent).toContain('学习记录 #11')
    expect(host.querySelector('.profile-empty').textContent).toContain('尚未进行学情诊断')
    mocks.confirm.mockRejectedValue('cancel')
    host.querySelector('.ai-generate-btn').click()
    await settle()
    expect(mocks.generate).not.toHaveBeenCalled()
    expect(store.currentPlan.id).toBe(3)
  })

  it('opens one confirmation and reports generation failure without replacing the saved plan', async () => {
    let approve
    mocks.confirm.mockImplementation(() => new Promise(resolve => { approve = resolve }))
    mocks.generate.mockRejectedValue(new Error('模型暂不可用'))
    host.querySelector('.ai-generate-btn').click()
    host.querySelector('.ai-generate-btn').click()
    await nextTick()
    expect(mocks.confirm).toHaveBeenCalledTimes(1)
    expect(mocks.generate).not.toHaveBeenCalled()
    approve()
    await settle()
    expect(mocks.generate).toHaveBeenCalledTimes(1)
    expect(store.currentPlan.id).toBe(3)
    expect(mocks.success).not.toHaveBeenCalled()
    expect(mocks.error).toHaveBeenCalledWith('模型暂不可用')
  })

  it('refreshes per-task evidence immediately after a confirmed manual save', async () => {
    const manual = { status: 'MANUAL', summary: '由你编排的任务', facts: [] }
    mocks.confirm.mockResolvedValue(true)
    mocks.generate.mockResolvedValue({ ...plan(), id: 4, planJson: JSON.stringify({
      schedule: [{ category: 'grammar', moduleId: 'grammar-0', name: '虚拟语气练习', time: '08:00', duration: 20, recommendationEvidence: manual }],
      recommendationEvidence: { ...snapshot, previousPlanId: 3, changeReason: '你确认保存了新的编排' }
    }) })
    host.querySelector('.timeline-footer .meeko-btn').click()
    await settle()
    expect(store.currentPlan.id).toBe(4)
    expect(store.timeSlots[0].items[0].recommendationEvidence).toEqual(manual)
    expect(host.querySelector('.recommendation-evidence').textContent).toContain('上一份计划 #3')
    expect(mocks.success).toHaveBeenCalledWith('学习计划保存成功!')
  })
})
