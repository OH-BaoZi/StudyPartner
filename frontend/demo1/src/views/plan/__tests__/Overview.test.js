// @vitest-environment jsdom
import { createApp, h, nextTick } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Overview from '../Overview.vue'
import { usePlanStore } from '@/stores/modules/plan'

const mocks = vi.hoisted(() => ({
  confirm: vi.fn(), generate: vi.fn(), today: vi.fn(), profile: vi.fn(), history: vi.fn(),
  success: vi.fn(), error: vi.fn(), warning: vi.fn(), progress: vi.fn(), records: vi.fn(), tasks: vi.fn()
}))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ isLoggedIn: true, getUserId: 'synthetic' }) }))
vi.mock('@/composables/useAuth', () => ({ useAuth: () => ({ openLogin: vi.fn() }) }))
vi.mock('@/api/modules/plan', () => ({ planAPI: { generate: mocks.generate, getTodayPlan: mocks.today } }))
vi.mock('@/api/modules/diagnosis', () => ({ diagnosisAPI: { getProfile: mocks.profile, getHistory: mocks.history } }))
vi.mock('@/api/modules/learning', () => ({ learningAPI: { getActivePlanOverview: mocks.progress, getRecords: mocks.records, getTodayTasks: mocks.tasks } }))
vi.mock('element-plus', () => ({ ElMessageBox: { confirm: mocks.confirm }, ElMessage: { success: mocks.success, error: mocks.error, warning: mocks.warning } }))

const snapshot = { status: 'AVAILABLE', summary: '真实语法练习', facts: [{ type: 'PRACTICE', recordId: 11, description: '学习记录 #11：0/1 题正确' }] }
const plan = () => ({ id: 3, planName: 'synthetic', progress: 0, planJson: JSON.stringify({
  tasks: [{ type: 'GRAMMAR', detail: '虚拟语气练习', duration: 20, recommendationEvidence: snapshot }],
  recommendationEvidence: snapshot
}) })
let app, host, store
const settle = async () => { await new Promise(resolve => setTimeout(resolve, 0)); await nextTick() }

beforeEach(async () => {
  vi.clearAllMocks()
  const pinia = createPinia()
  setActivePinia(pinia)
  store = usePlanStore()
  mocks.today.mockResolvedValue(plan())
  mocks.tasks.mockResolvedValue({ tasks: [{ id: 31, taskType: 'GRAMMAR', taskTitle: '虚拟语气练习', estimatedMinutes: 20, status: 'PENDING', taskData: JSON.stringify({ time: '08:00', recommendationEvidence: snapshot }) }] })
  mocks.profile.mockResolvedValue(null)
  mocks.history.mockResolvedValue([])
  mocks.progress.mockResolvedValue(null)
  mocks.records.mockResolvedValue([])
  host = document.createElement('div'); document.body.appendChild(host)
  app = createApp(Overview)
  app.use(pinia)
  app.component('RouterLink', { render: () => h('a') })
  app.mount(host)
  await settle()
})
afterEach(() => { app.unmount(); host.remove(); store.$dispose() })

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
    mocks.tasks.mockResolvedValue({ tasks: [{ id: 32, taskType: 'GRAMMAR', taskTitle: '虚拟语气练习', estimatedMinutes: 20, taskData: JSON.stringify({ time: '08:00', recommendationEvidence: manual }) }] })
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

  it('refreshes all six scores after reassessment and displays different counts and durations', async () => {
    mocks.profile.mockResolvedValue({ examType: 'CET6', vocabularyScore: 92, grammarScore: 35,
      readingScore: 70, listeningScore: 64, writingScore: 83, speakingScore: 0 })
    host.querySelector('.refresh-link').click()
    await settle()
    expect([...host.querySelectorAll('.score-value')].map(node => node.textContent.trim()))
      .toEqual(['92', '35', '70', '64', '83', '0'])
    expect(mocks.history).not.toHaveBeenCalled()
    expect(host.querySelector('.score-delta')).toBeNull()

    mocks.confirm.mockResolvedValue(true)
    mocks.profile.mockResolvedValue({ examType: 'CET4', vocabularyScore: 92, grammarScore: 35,
      readingScore: 70, listeningScore: 64, writingScore: 83, speakingScore: 0 })
    const tasks = [
      { type: 'VOCABULARY', detail: '词汇保持', duration: 5 },
      { type: 'GRAMMAR', detail: '语法巩固', duration: 15 },
      { type: 'GRAMMAR', detail: '语法加练', duration: 10 },
      { type: 'READING', detail: '阅读巩固', duration: 15 },
      { type: 'LISTENING', detail: '听力训练', duration: 15 },
      { type: 'TRANSLATION', detail: '翻译表达', duration: 5 },
      { type: 'SPEAKING', detail: '口语训练', duration: 15 }
    ]
    mocks.generate.mockResolvedValue({ ...plan(), id: 4, planJson: JSON.stringify({ tasks }) })
    mocks.tasks.mockResolvedValue({ tasks: tasks.map((t, i) => ({ id: 40+i, taskType: t.type, taskTitle: t.detail, estimatedMinutes: t.duration, status: 'PENDING', taskData: JSON.stringify({ time: '08:00' }) })) })
    host.querySelector('.ai-generate-btn').click()
    await settle()
    expect(mocks.generate).toHaveBeenCalledWith(expect.objectContaining({ targetExam: 'CET4' }))
    expect(store.totalTasks).toBe(7)
    const coverage = host.querySelector('.today-coverage').textContent
    expect(coverage).toContain('语法 2项 · 25分钟')
    expect(coverage).toContain('词汇 1项 · 5分钟')
    expect(coverage).toContain('写作 1项 · 5分钟')
    expect(host.querySelectorAll('.score-value')[5].textContent.trim()).toBe('0')
  })

  it('blocks duplicate generation while refreshing and keeps the plan if latest profile cannot be read', async () => {
    let rejectRefresh
    mocks.confirm.mockResolvedValue(true)
    mocks.profile.mockImplementation(() => new Promise((resolve, reject) => { rejectRefresh = reject }))
    host.querySelector('.ai-generate-btn').click()
    await settle()
    host.querySelector('.ai-generate-btn').click()
    await settle()
    expect(mocks.confirm).toHaveBeenCalledTimes(1)
    expect(mocks.generate).not.toHaveBeenCalled()
    rejectRefresh(new Error('offline'))
    await settle()
    expect(mocks.generate).not.toHaveBeenCalled()
    expect(store.currentPlan.id).toBe(3)
    expect(mocks.error).toHaveBeenCalledWith('最新学情同步失败，请刷新后再生成计划')
  })
})
